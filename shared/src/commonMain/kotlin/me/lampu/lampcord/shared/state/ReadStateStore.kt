package me.lampu.lampcord.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import me.lampu.lampcord.shared.api.ChannelApi
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.MessageAcknowledge
import me.lampu.lampcord.shared.model.ReadyPayload
import me.lampu.lampcord.shared.model.ReadState
import me.lampu.lampcord.shared.utils.getCurrentTimeMillis

data class ChannelBadge(
    val unread: Boolean = false,
    val important: Boolean = false,
    val mentions: Int = 0
)

data class GuildBadge(
    val unread: Boolean = false,
    val mentions: Int = 0
)

data class NewMarker(
    val firstUnread: String?,
    val count: Int,
    val estimated: Boolean,
    val ackedAtOpen: String?
)

class ReadStateStore(
    private val channelApi: ChannelApi,
    private val userStore: UserStore,
    private val userGuildSettingsStore: UserGuildSettingsStore,
    private val messageStore: MessageStore,
    private val relationshipStore: RelationshipStore,
    private val scope: CoroutineScope,
) {
    private class Entry {
        var lastMessageId: String? = null
        var ackMessageId: String? = null
        var mentionCount: Int = 0
        var unreadCount: Int = 0
        var estimated: Boolean = false
        var oldestUnread: String? = null
        var ackAtSelect: String? = null
        var isManualAck: Boolean = false
        var loaded: Boolean = false
        var serverFlags: Int = 0
        var outgoingAck: String? = null
    }

    private data class Meta(
        val guildId: String?,
        val type: Int,
        val parentId: String?,
    )

    private val entries = mutableMapOf<String, Entry>()
    private val meta = mutableMapOf<String, Meta>()
    private val joinedAt = mutableMapOf<String, Long>()
    private val ackTokens = mutableMapOf<String, String>()
    private val timers = mutableMapOf<String, Job>()
    private val stateLock = me.lampu.lampcord.shared.utils.PlatformLock()

    private var viewing: String? = null
    private var atBottom: Boolean = true
    private var voiceChannelId: String? = null
    private var liveMentions: MutableList<Message> = mutableListOf()

    private val _readStates = MutableStateFlow<Map<String, ReadState>>(emptyMap())
    val readStates: StateFlow<Map<String, ReadState>> = _readStates.asStateFlow()

    private val _recentIds = MutableStateFlow<Map<String, String>>(emptyMap())
    val recentIds: StateFlow<Map<String, String>> = _recentIds.asStateFlow()

    private val _badges = MutableStateFlow<Map<String, ChannelBadge>>(emptyMap())
    val badges: StateFlow<Map<String, ChannelBadge>> = _badges.asStateFlow()

    private val _guildBadges = MutableStateFlow<Map<String, GuildBadge>>(emptyMap())
    val guildBadges: StateFlow<Map<String, GuildBadge>> = _guildBadges.asStateFlow()

    private val _dmUnread = MutableStateFlow(false)
    val dmUnread: StateFlow<Boolean> = _dmUnread.asStateFlow()

    private val _dmMentions = MutableStateFlow(0)
    val dmMentions: StateFlow<Int> = _dmMentions.asStateFlow()

    private val _totalMentions = MutableStateFlow(0)
    val totalMentions: StateFlow<Int> = _totalMentions.asStateFlow()

    private val _anyUnread = MutableStateFlow(false)
    val anyUnread: StateFlow<Boolean> = _anyUnread.asStateFlow()

    private val settings get() = me.lampu.lampcord.shared.settings.Settings.shared
    private val json = Json

    private var localAcks: MutableMap<String, String> = loadLocalAcks()

    init {
        scope.launch {
            AppVisibilityStore.isVisible.collect { visible ->
                if (visible) viewing?.let { tryAutoAck(it) }
            }
        }
    }

    private fun loadLocalAcks(): MutableMap<String, String> {
        val saved = settings.readStateAcks
        if (saved.isBlank()) return mutableMapOf()
        return try {
            json.decodeFromString<Map<String, String>>(saved).toMutableMap()
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    private fun persistLocalAcks() {
        settings.readStateAcks = json.encodeToString(localAcks)
    }

    private fun entry(channelId: String): Entry = me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) { entries.getOrPut(channelId) { Entry() } }

    private fun longOf(id: String?): Long = id?.toLongOrNull() ?: 0L

    fun rememberChannel(channel: Channel, guildId: String? = null) {
        me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) {
            meta[channel.id] = Meta(
                guildId = guildId ?: channel.guild_id,
                type = channel.type ?: 0,
                parentId = channel.parent_id
            )
        }
        channel.lastMessageId()?.let { raiseLastMessage(channel.id, it) }
    }

    fun setVoiceChannel(channelId: String?) {
        voiceChannelId = channelId
        publish()
    }

    fun handleReady(ready: ReadyPayload) {
        me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) {
            val partial = ready.read_state?.partial == true
            if (!partial) {
                entries.clear()
                meta.clear()
                joinedAt.clear()
            }

            ready.guilds.forEach { guild ->
                joinedAt[guild.id] = joinedAt[guild.id] ?: snowflakeOfTimestamp(userStore.getCurrentMember(guild.id)?.joined_at)
            }
        }
        ready.guilds.forEach { guild ->
            guild.channels?.forEach { channel -> rememberChannel(channel, guild.id) }
        }
        ready.private_channels.forEach { dm ->
            rememberChannel(dm, dm.guild_id)
        }

        me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) {
            ready.read_state?.entries?.forEach { state ->
                val id = state.id
                val ack = state.lastMessageId()?.takeIf { longOf(it) != 0L }
                val e = entries.getOrPut(id) { Entry() }
                e.ackMessageId = ack
                e.mentionCount = state.mention_count
            }

            localAcks.forEach { (channelId, ackedId) ->
                val e = entries.getOrPut(channelId) { Entry() }
                if (longOf(ackedId) > longOf(e.ackMessageId)) {
                    e.ackMessageId = ackedId
                }
            }
        }

        publish()
    }

    fun clear() {
        me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) {
            entries.clear()
            meta.clear()
            joinedAt.clear()
            timers.values.forEach { it.cancel() }
            timers.clear()
            ackTokens.clear()
            localAcks = mutableMapOf()
            liveMentions.clear()
        }
        viewing = null
        atBottom = true
        publish()
    }

    fun selectChannel(channelId: String?) {
        if (viewing == channelId) {
            channelId?.let { tryAutoAck(it) }
            return
        }
        val previous = viewing
        viewing = channelId
        me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) {
            if (previous != null) {
                entries[previous]?.apply {
                    isManualAck = false
                    oldestUnread = null
                    ackAtSelect = null
                }
            }
            if (channelId != null) {
                val e = entries.getOrPut(channelId) { Entry() }
                e.ackAtSelect = e.ackMessageId ?: fallbackAck(channelId)
            }
        }
        publish()
        channelId?.let { tryAutoAck(it) }
    }

    fun setAtBottom(channelId: String, atBottom: Boolean) {
        if (viewing != channelId) return
        val was = this.atBottom
        this.atBottom = atBottom
        if (!was && atBottom) tryAutoAck(channelId)
    }

    fun onHistory(channelId: String) {
        val ids = messageStore.cachedMessages(channelId).map { it.id }.filter { it.isNotBlank() }
        val fallback = fallbackAck(channelId)
        val e = entry(channelId)
        e.loaded = true

        ids.maxByOrNull { longOf(it) }?.let { newest ->
            if (longOf(newest) > longOf(e.lastMessageId)) {
                e.lastMessageId = newest
            }
        }
        val ack = e.ackMessageId ?: fallback
        val unread = ids.filter { longOf(it) > longOf(ack) }
        e.oldestUnread = e.oldestUnread
            ?.takeIf { longOf(it) > longOf(ack) }
            ?: unread.minByOrNull { longOf(it) }
        if (hasUnread(e, fallback)) {
            e.unreadCount = unread.size
            e.estimated = ids.isNotEmpty() && ids.all { longOf(it) > longOf(ack) }
        } else {
            e.unreadCount = 0
            e.estimated = false
        }
        publish()
        tryAutoAck(channelId)
    }

    fun newMarker(channelId: String): NewMarker? {
        val e = entries[channelId] ?: return null
        val ackAtOpen = e.ackAtSelect ?: e.ackMessageId
        val unreadAtOpen = ackAtOpen != null && e.lastMessageId != null &&
            longOf(e.lastMessageId) > longOf(ackAtOpen)
        if (e.oldestUnread == null && e.unreadCount == 0 && !unreadAtOpen) return null
        return NewMarker(
            firstUnread = e.oldestUnread,
            count = e.unreadCount,
            estimated = e.estimated,
            ackedAtOpen = ackAtOpen
        )
    }

    fun ackedThrough(channelId: String): String =
        entries[channelId]?.ackMessageId ?: fallbackAck(channelId)

    fun tryAutoAck(channelId: String): Boolean {
        if (viewing != channelId || !atBottom || !AppVisibilityStore.isVisibleNow) return false
        val fallback = fallbackAck(channelId)
        val e = entries[channelId] ?: return false
        val canAck = e.loaded && !e.isManualAck && (hasUnread(e, fallback) || e.mentionCount > 0)
        return canAck && canTrack(channelId) && ack(channelId, null, explicit = false)
    }

    fun markChannelRead(channelId: String) {
        ack(channelId, null, explicit = true)
    }

    fun markGuildRead(guildId: String) {
        val ids = meta.entries
            .filter { (_, m) -> m.guildId == guildId && isReadableKind(m.type) }
            .map { it.key }
        ackMany(ids)
    }

    fun markAllRead() {
        ackMany(unreadChannels())
    }

    private fun ackMany(ids: List<String>) {
        val sent = mutableListOf<Pair<String, String>>()
        ids.forEach { id ->
            val fallback = fallbackAck(id)
            val e = entries[id] ?: return@forEach
            if (!(hasUnread(e, fallback) || e.mentionCount > 0)) return@forEach
            val last = e.lastMessageId ?: return@forEach
            ackLocal(e, last)
            e.oldestUnread = null
            e.outgoingAck = null
            timers.remove(id)?.cancel()
            sent.add(id to last)
        }
        if (sent.isEmpty()) return
        publish()
        scope.launch { sendBulkAcks(sent) }
    }

    private suspend fun sendBulkAcks(states: List<Pair<String, String>>) {
        states.chunked(100).forEachIndexed { index, chunk ->
            if (index > 0) delay(1000)
            channelApi.ackBulk(chunk.toMap())
        }
    }

    private fun ack(channelId: String, messageId: String?, explicit: Boolean): Boolean {
        val e = entries[channelId] ?: return false
        if (e.isManualAck && !explicit) return false
        val target = messageId ?: e.lastMessageId ?: return false
        val hadMentions = e.mentionCount > 0
        ackLocal(e, target)
        if (explicit) e.oldestUnread = null
        e.outgoingAck = target
        publish()
        scheduleAck(channelId, if (hadMentions || explicit) 0L else ACK_DELAY_MS)
        return true
    }

    private fun ackLocal(e: Entry, messageId: String) {
        e.ackMessageId = messageId
        e.mentionCount = 0
        e.unreadCount = 0
        e.estimated = false
        e.isManualAck = false
    }

    private fun scheduleAck(channelId: String, delayMs: Long) {
        val existing = timers[channelId]
        if (existing != null) {
            if (delayMs >= ACK_DELAY_MS) return
            existing.cancel()
        }
        timers[channelId] = scope.launch {
            delay(delayMs)
            flushAck(channelId)
        }
    }

    private suspend fun flushAck(channelId: String) {
        timers.remove(channelId)
        val e = entries[channelId] ?: return
        val message = e.outgoingAck ?: return
        e.outgoingAck = null

        val wanted = if (meta[channelId]?.guildId != null) 1 else 0
        val flags = if (e.serverFlags != wanted) {
            e.serverFlags = wanted
            wanted
        } else null

        val token = ackTokens[channelId]
        val newToken = channelApi.ackMessage(
            channelId = channelId,
            messageId = message,
            token = token,
            lastViewed = lastViewedDays(),
            flags = flags
        )
        if (newToken != null) ackTokens[channelId] = newToken
    }

    private fun lastViewedDays(): Int =
        ((getCurrentTimeMillis() - DISCORD_EPOCH_MS) / 86_400_000L).coerceAtLeast(0L).toInt()

    private fun hasUnread(e: Entry, fallbackAck: String): Boolean =
        e.lastMessageId != null && longOf(e.lastMessageId) > longOf(e.ackMessageId ?: fallbackAck)

    private fun fallbackAck(channelId: String): String {
        val joined = meta[channelId]?.guildId?.let { joinedAt[it] }
        return joined?.toString() ?: channelId
    }

    private fun canTrack(channelId: String): Boolean = true

    fun handleMessageCreate(message: Message, currentUserId: String?, myRoles: List<String> = emptyList()) {
        val channelId = message.channel_id
        val messageId = message.id
        val guildId = message.guild_id ?: meta[channelId]?.guildId
        val isDm = guildId == null

        val previousLast = entries[channelId]?.lastMessageId
        raiseLastMessage(channelId, messageId)

        if (previousLast != null && longOf(previousLast) >= longOf(messageId)) {
            publish()
            return
        }

        if (currentUserId != null && message.author?.id == currentUserId) {
            entries[channelId]?.let { e ->
                e.outgoingAck = null
                ackLocal(e, messageId)
            }
            publish()
            return
        }

        if (!isBlocked(message.author?.id) && pingsMe(message, guildId, currentUserId, myRoles)) {
            if (liveMentions.none { it.id == message.id }) {
                liveMentions.add(message)
                while (liveMentions.size > LIVE_MENTIONS_KEPT) liveMentions.removeAt(0)
            }
        }

        val reading = viewing == channelId && atBottom && AppVisibilityStore.isVisibleNow
        val loaded = entries[channelId]?.loaded == true
        if (reading && loaded && canTrack(channelId)) {
            if (entries[channelId]?.isManualAck != true && ack(channelId, messageId, explicit = false)) {
                return
            }
        }

        val silent = isBlocked(message.author?.id)
        val pings = !silent && (
            pingsMe(message, guildId, currentUserId, myRoles) ||
                (isDm && !userGuildSettingsStore.isChannelMuted(null, channelId))
            )
        val e = entry(channelId)
        if (e.oldestUnread == null) e.oldestUnread = messageId
        e.unreadCount += 1
        if (pings) e.mentionCount += 1
        publish()
    }

    fun handleMessageDelete(channelId: String, messageId: String) {
        val e = entries[channelId] ?: return
        val newestRemaining = messageStore.cachedMessages(channelId)
            .map { it.id }
            .filter { it != messageId }
            .maxByOrNull { longOf(it) }
        if (e.lastMessageId == messageId) {
            e.lastMessageId = newestRemaining ?: e.ackMessageId
        }
        if (e.oldestUnread == messageId) {
            e.oldestUnread = null
        }
        onHistory(channelId)
    }

    fun handleMessageAck(ack: MessageAcknowledge) {
        val channelId = ack.channel_id
        val messageId = ack.message_id
        val loaded = messageStore.cachedMessages(channelId).map { it.id }
        val e = entry(channelId)
        if (ack.manual) {
            e.ackMessageId = messageId
            e.isManualAck = true
            e.oldestUnread = loaded.filter { longOf(it) > longOf(messageId) }.minByOrNull { longOf(it) }
            e.unreadCount = loaded.count { longOf(it) > longOf(messageId) }
            e.estimated = false
            e.mentionCount = ack.mention_count ?: 0
        } else if (e.ackMessageId != messageId) {
            ackLocal(e, messageId)
            e.oldestUnread = null
        }
        e.outgoingAck = null
        timers.remove(channelId)?.cancel()
        publish()
    }

    fun handleChannelUnreadUpdate(channelId: String, lastMessageId: String) {
        raiseLastMessage(channelId, lastMessageId)
        publish()
    }

    private fun raiseLastMessage(channelId: String, last: String) {
        val e = entry(channelId)
        if (longOf(last) > longOf(e.lastMessageId)) {
            e.lastMessageId = last
        }
    }

    fun isUnread(channel: Channel): Boolean {
        rememberChannel(channel)
        return badgeFor(channel.id).unread
    }

    fun getMentionCount(channelId: String): Int = badgeFor(channelId).mentions

    fun mostRecentMessageId(channel: Channel): String? {
        val entryLast = entries[channel.id]?.lastMessageId
        val channelLast = channel.lastMessageId()
        return listOfNotNull(entryLast, channelLast).maxByOrNull { longOf(it) }
    }

    fun ackToken(channelId: String): String? = ackTokens[channelId]

    suspend fun ackMessage(channelId: String, messageId: String) {
        val e = entry(channelId)
        ackLocal(e, messageId)
        e.outgoingAck = null
        timers.remove(channelId)?.cancel()
        if (!hasUnread(e, fallbackAck(channelId))) e.oldestUnread = null
        publish()
        val wanted = if (meta[channelId]?.guildId != null) 1 else 0
        val flags = if (e.serverFlags != wanted) {
            e.serverFlags = wanted
            wanted
        } else null
        val newToken = channelApi.ackMessage(
            channelId = channelId,
            messageId = messageId,
            token = ackTokens[channelId],
            lastViewed = lastViewedDays(),
            flags = flags
        )
        if (newToken != null) ackTokens[channelId] = newToken
    }

    suspend fun ackBulk(readStates: Map<String, String>): Boolean {
        val valid = readStates.filterValues { longOf(it) > 0L }
        if (valid.isEmpty()) return true
        if (!channelApi.ackBulk(valid)) return false
        applyAcknowledgements(valid)
        return true
    }

    fun applyAcknowledgements(readStates: Map<String, String>) {
        val valid = readStates.filterValues { longOf(it) > 0L }
        if (valid.isEmpty()) return
        valid.forEach { (channelId, messageId) ->
            rememberAck(channelId, messageId, persist = false)
            ackLocal(entry(channelId), messageId)
        }
        persistLocalAcks()
        publish()
    }

    private fun rememberAck(channelId: String, messageId: String, persist: Boolean = true): Boolean {
        if (longOf(messageId) <= longOf(localAcks[channelId])) return false
        localAcks[channelId] = messageId
        if (persist) persistLocalAcks()
        return true
    }

    fun liveMentions(): List<Message> = liveMentions.asReversed()

    private fun unreadChannels(): List<String> {
        val out = mutableListOf<Pair<String, String>>()
        entries.keys.forEach { id ->
            val badge = badgeFor(id)
            if (badge.unread || badge.mentions > 0) {
                entries[id]?.lastMessageId?.let { out.add(it to id) }
            }
        }
        out.sortByDescending { longOf(it.first) }
        return out.map { it.second }
    }

    private fun isBlocked(userId: String?): Boolean =
        userId != null && relationshipStore.relationshipTypes.value[userId] == 2

    private fun pingsMe(message: Message, guildId: String?, currentUserId: String?, myRoles: List<String>): Boolean {
        if (currentUserId == null) return false
        if (message.mentions.any { it.id == currentUserId }) return true
        val guildSettings = guildId?.let { userGuildSettingsStore.userGuildSettings.value[it] }
        if (message.mention_everyone && guildSettings?.suppress_everyone != true) return true
        if (message.mention_roles.isNotEmpty() && guildSettings?.suppress_roles != true) {
            return message.mention_roles.any { myRoles.contains(it) }
        }
        return false
    }

    private fun badgeFor(channelId: String): ChannelBadge {
        val e = entries[channelId] ?: return ChannelBadge()
        val m = meta[channelId]
        if (m != null && !isReadableKind(m.type)) return ChannelBadge()
        val guildId = m?.guildId
        val muted = userGuildSettingsStore.isChannelMuted(guildId, channelId)
        val unreadByState = hasUnread(e, fallbackAck(channelId))
        val voiceOnly = m != null && m.type in VOICE_CHANNEL_TYPES &&
            voiceChannelId != channelId
        val unread = !muted && unreadByState && !voiceOnly
        val importantUnreads = guildId != null &&
            userGuildSettingsStore.userGuildSettings.value[guildId]?.let { !it.muted } != false
        return ChannelBadge(
            unread = unread,
            important = unread && (importantUnreads || e.mentionCount > 0),
            mentions = e.mentionCount
        )
    }

    private fun computeGuildBadge(guildId: String): GuildBadge {
        val guildMuted = userGuildSettingsStore.isGuildMuted(guildId)
        var unread = false
        var mentions = 0
        meta.forEach { (channelId, m) ->
            if (m.guildId != guildId) return@forEach
            val badge = badgeFor(channelId)
            if (!guildMuted && badge.unread) unread = true
            mentions += badge.mentions
        }
        return GuildBadge(unread, mentions)
    }

    private fun publish() {
        me.lampu.lampcord.shared.utils.platformSynchronized(stateLock) {
            val badgeMap = meta.keys.associateWith { badgeFor(it) }
            _badges.value = badgeMap

            val guildIds = meta.values.mapNotNull { it.guildId }.toSet()
            val guildMap = guildIds.associateWith { computeGuildBadge(it) }
            _guildBadges.value = guildMap

            var dmUnread = false
            var dmMentions = 0
            meta.forEach { (channelId, m) ->
                if (m.guildId == null && m.type in listOf(1, 3)) {
                    val badge = badgeFor(channelId)
                    if (badge.unread) dmUnread = true
                    dmMentions += badge.mentions
                }
            }
            _dmUnread.value = dmUnread
            _dmMentions.value = dmMentions
            _totalMentions.value = guildMap.values.sumOf { it.mentions } + dmMentions
            _anyUnread.value = dmUnread || guildMap.values.any { it.unread }

            _readStates.value = entries.mapValues { (channelId, e) ->
                ReadState(
                    id = channelId,
                    last_message_id = e.ackMessageId?.let { JsonPrimitive(it) },
                    mention_count = e.mentionCount
                )
            }
            _recentIds.value = entries.mapNotNull { (channelId, e) -> e.lastMessageId?.let { channelId to it } }.toMap()
        }
    }

    private fun snowflakeOfTimestamp(isoTimestamp: String?): Long {
        if (isoTimestamp.isNullOrBlank()) return 0L
        return joinAckCache.getOrPut(isoTimestamp) {
            try {
                val millis = kotlin.time.Instant.parse(isoTimestamp).toEpochMilliseconds()
                ((millis - DISCORD_EPOCH_MS).coerceAtLeast(0L)) shl 22
            } catch (_: Exception) {
                0L
            }
        }
    }

    private val joinAckCache = mutableMapOf<String, Long>()

    private companion object {
        const val DISCORD_EPOCH_MS = 1420070400000L
        const val ACK_DELAY_MS = 3000L
        const val LIVE_MENTIONS_KEPT = 100
        val VOICE_CHANNEL_TYPES = setOf(2, 13)
        val READABLE_TYPES = setOf(0, 1, 2, 3, 5, 10, 11, 12, 13, 15, 16)

        fun isReadableKind(kind: Int): Boolean = kind in READABLE_TYPES
    }
}
