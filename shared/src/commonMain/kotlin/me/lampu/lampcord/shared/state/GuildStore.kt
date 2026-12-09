package me.lampu.lampcord.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.lampu.lampcord.shared.api.GuildApi
import me.lampu.lampcord.shared.model.*
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.PermissionHelper
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.time.Clock
import kotlin.time.Duration

class GuildStore(
    private val guildApi: GuildApi,
    private val errorStore: AppErrorStore,
    private val selectionStore: SelectionStore,
    private val entityStore: EntityStore,
    private val userGuildSettingsStore: UserGuildSettingsStore,
    private val readStateStore: ReadStateStore,
    private val userStore: UserStore,
    private val scope: CoroutineScope
) {
    private companion object {
        const val CHANNEL_OPT_IN_FLAG = 1 shl 12
        const val GUILD_OPT_IN_CHANNELS_OFF = 1 shl 13
        const val GUILD_OPT_IN_CHANNELS_ON = 1 shl 14
        val NON_UNREAD_CHANNEL_TYPES = setOf(2, 4, 10, 11, 12, 13, 14)
    }

    private data class GuildActivity(
        val unreadGuildIds: Set<String> = emptySet(),
        val mentionCounts: Map<String, Int> = emptyMap()
    )

    private val guildActivitySnapshot = mutableStateOf(GuildActivity())
    private val guildUnreadStates = mutableMapOf<String, State<Boolean>>()
    private val guildMentionStates = mutableMapOf<String, State<Int>>()

    private val _guildIds = MutableStateFlow<List<String>>(emptyList())
    val guilds: StateFlow<List<Guild>> = combine(_guildIds, entityStore.guilds) { ids, allGuilds ->
        ids.mapNotNull { allGuilds[it] }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _privateChannelIds = MutableStateFlow<Set<String>>(emptySet())
    val privateChannels: StateFlow<List<Channel>> = combine(_privateChannelIds, entityStore.channels) { ids, allChannels ->
        ids.mapNotNull { allChannels[it] }
            .sortedByDescending { it.lastMessageId()?.toLongOrNull() ?: 0L }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val allGuildChannels = entityStore.channels

    private val _joinedThreadIds = MutableStateFlow<Set<String>>(emptySet())
    val joinedThreadIds: StateFlow<Set<String>> = _joinedThreadIds.asStateFlow()

    fun channelsForGuild(guildId: String): StateFlow<List<Channel>> = entityStore.channelsForGuild(guildId)

    fun setJoinedThreads(threadIds: Collection<String>) {
        if (threadIds.isEmpty()) return
        _joinedThreadIds.update { it + threadIds }
    }

    fun removeJoinedThreads(threadIds: Collection<String>) {
        if (threadIds.isEmpty()) return
        _joinedThreadIds.update { it - threadIds.toSet() }
    }

    fun replaceJoinedThreadsForChannels(channelIds: Collection<String>?, joinedThreadIds: Collection<String>) {
        val channels = entityStore.channels.value
        val newJoined = joinedThreadIds.toSet()
        _joinedThreadIds.update { current ->
            val scoped = if (channelIds.isNullOrEmpty()) {
                // full guild sync scope passed by caller context is hard to know here; keep additive fallback minimal
                current
            } else {
                val channelIdSet = channelIds.toSet()
                current.filterNot { id ->
                    val t = channels[id]
                    t?.parent_id in channelIdSet
                }.toSet()
            }
            scoped + newJoined
        }
    }

    private val guildActivity = readStateStore.guildBadges.map { badges ->
        GuildActivity(
            unreadGuildIds = badges.filterValues { it.unread }.keys.toSet(),
            mentionCounts = badges.mapValues { it.value.mentions }
        )
    }.stateIn(scope, SharingStarted.Eagerly, GuildActivity())

    init {
        scope.launch {
            guildActivity.collect { guildActivitySnapshot.value = it }
        }
    }

    fun setGuilds(newGuilds: List<Guild>, order: List<String>) {
        Logging.i("GuildStore", "Setting ${newGuilds.size} guilds")
        newGuilds.forEach { entityStore.updateGuild(it) }
        val sortedIds = if (order.isNotEmpty()) {
            val orderIndex = order.withIndex().associate { it.value to it.index }
            newGuilds.map { it.id }.sortedWith(compareBy { orderIndex[it] ?: Int.MAX_VALUE })
        } else {
            newGuilds.sortedWith(Comparator { a, b ->
                val mutedA = userGuildSettingsStore.isGuildMuted(a.id)
                val mutedB = userGuildSettingsStore.isGuildMuted(b.id)
                if (mutedA != mutedB) return@Comparator if (mutedA) 1 else -1

                val j1 = userStore.getCurrentMember(a.id)?.joined_at ?: ""
                val j2 = userStore.getCurrentMember(b.id)?.joined_at ?: ""

                if (j1.isBlank() && j2.isNotBlank()) return@Comparator -1
                if (j1.isNotBlank() && j2.isBlank()) return@Comparator 1
                val joinedCompare = j1.compareTo(j2)
                if (joinedCompare != 0) return@Comparator joinedCompare

                val n1 = a.name ?: ""
                val n2 = b.name ?: ""
                n1.compareTo(n2, ignoreCase = true)
            }).map { it.id }
        }
        _guildIds.value = sortedIds
    }

    fun handleGuildCreate(guild: Guild, order: List<String>) {
        Logging.i("GuildStore", "Handling GUILD_CREATE: ${guild.name} (${guild.id})")
        entityStore.updateGuild(guild)
        if (guild.id !in _guildIds.value) {
            val newList = _guildIds.value + guild.id
            _guildIds.value = if (order.isNotEmpty()) {
                val orderIndex = order.withIndex().associate { it.value to it.index }
                newList.sortedWith(compareBy { orderIndex[it] ?: Int.MAX_VALUE })
            } else {
                val allGuilds = newList.mapNotNull { id -> entityStore.guilds.value[id] }
                allGuilds.sortedWith(Comparator { a, b ->
                    val mutedA = userGuildSettingsStore.isGuildMuted(a.id)
                    val mutedB = userGuildSettingsStore.isGuildMuted(b.id)
                    if (mutedA != mutedB) return@Comparator if (mutedA) 1 else -1

                    val j1 = userStore.getCurrentMember(a.id)?.joined_at ?: ""
                    val j2 = userStore.getCurrentMember(b.id)?.joined_at ?: ""

                    if (j1.isBlank() && j2.isNotBlank()) return@Comparator -1
                    if (j1.isNotBlank() && j2.isBlank()) return@Comparator 1
                    val joinedCompare = j1.compareTo(j2)
                    if (joinedCompare != 0) return@Comparator joinedCompare

                    val n1 = a.name ?: ""
                    val n2 = b.name ?: ""
                    n1.compareTo(n2, ignoreCase = true)
                }).map { it.id }
            }
        }
    }

    fun joinCompleted(guild: Guild) {
        entityStore.updateGuild(guild)
        _guildIds.update { if (guild.id in it) it else it + guild.id }
        scope.launch { hydrateJoinedGuild(guild) }
    }

    private suspend fun hydrateJoinedGuild(joined: Guild) {
        val full = guildApi.getGuild(joined.id)
        val roles = full?.roles?.takeIf { it.isNotEmpty() }
            ?: entityStore.guilds.value[joined.id]?.roles?.takeIf { it.isNotEmpty() }
            ?: guildApi.getGuildRoles(joined.id)
        if (roles.isEmpty() && full == null) return
        entityStore.updateGuild((full ?: joined).copy(roles = roles))
    }

    fun handleGuildDelete(guildId: String) {
        Logging.i("GuildStore", "Handling GUILD_DELETE: $guildId")
        _guildIds.value -= guildId
        guildUnreadStates.remove(guildId)
        guildMentionStates.remove(guildId)
        entityStore.removeGuild(guildId)
    }

    fun reorderGuilds(order: List<String>) {
        if (order.isEmpty()) return
        val currentIds = _guildIds.value
        val orderIndex = order.withIndex().associate { it.value to it.index }
        val sortedIds = currentIds.sortedWith(compareBy { orderIndex[it] ?: Int.MAX_VALUE })
        if (sortedIds != currentIds) {
            _guildIds.value = sortedIds
        }
    }

    fun setPrivateChannels(channels: List<Channel>) {
        channels.forEach { entityStore.updateChannel(it) }
        _privateChannelIds.value = channels.map { it.id }.toSet()
    }

    fun handleChannelCreateOrUpdate(channel: Channel) {
        entityStore.updateChannel(channel)
        val updated = entityStore.channels.value[channel.id] ?: channel
        if (updated.guild_id == null && (updated.type == 1 || updated.type == 3)) {
            _privateChannelIds.update { it + updated.id }
        }
    }

    fun handleChannelDelete(channel: Channel) {
        _privateChannelIds.update { it - channel.id }
        entityStore.removeChannel(channel.id)
    }

    fun updateGuild(guildId: String, partial: Guild.Partial) {
        scope.launch {
            if (guildApi.updateGuild(guildId, partial)) {
                entityStore.guilds.value[guildId]?.let { g ->
                    entityStore.updateGuild(g.merge(partial))
                }
            }
        }
    }

    fun markGuildAsRead(guildId: String) {
        markGuildsAsRead(listOf(guildId), "guild")
    }

    fun markFolderAsRead(folder: GuildFolder) {
        val guildIds = folder.guild_ids.mapNotNull { it.jsonPrimitive.contentOrNull }.distinct()
        markGuildsAsRead(guildIds, "folder")
    }

    private fun markGuildsAsRead(guildIds: Collection<String>, target: String) {
        if (guildIds.isEmpty()) return
        guildIds.forEach { readStateStore.markGuildRead(it) }
    }

    fun leaveGuild(guildId: String, onLeave: () -> Unit) {
        scope.launch {
            try {
                if (guildApi.leaveGuild(guildId)) {
                    handleGuildDelete(guildId)
                    onLeave()
                } else {
                    errorStore.pushError("Failed to leave guild.")
                }
            } catch (e: Exception) {
                errorStore.pushError("Error leaving guild: ${e.message}")
            }
        }
    }

    fun toggleMuteGuild(guildId: String) {
        if (userGuildSettingsStore.isGuildMuted(guildId)) unmuteGuild(guildId)
        else muteGuild(guildId, null)
    }

    fun unmuteGuild(guildId: String) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val partial = UserGuildSettings.Partial(guild_id = effectiveGuildId, muted = false, mute_config = null)
        userGuildSettingsStore.handlePartialUpdate(partial)
        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    fun muteGuild(guildId: String, duration: Duration?) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val muteConfig = if (duration != null) {
            val endTime = (Clock.System.now() + duration).toString()
            MuteConfig(end_time = endTime)
        } else MuteConfig(end_time = null)

        val partial = UserGuildSettings.Partial(guild_id = effectiveGuildId, muted = true, mute_config = muteConfig)
        userGuildSettingsStore.handlePartialUpdate(partial)
        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }
    fun isOptInChannelsEnabled(guildId: String): Boolean {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val flags = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId]?.flags ?: 0
        return (flags and GUILD_OPT_IN_CHANNELS_ON) != 0
    }

    fun isChannelOptedIn(guildId: String, channelId: String, parentId: String? = null): Boolean {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val settings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId]
        if (!isOptInChannelsEnabled(guildId)) return true

        val override = settings?.channel_overrides?.find { it.channel_id == channelId }
        if (override != null && (override.flags and CHANNEL_OPT_IN_FLAG) != 0) return true

        if (parentId != null) {
            val parentOverride = settings?.channel_overrides?.find { it.channel_id == parentId }
            if (parentOverride != null && (parentOverride.flags and CHANNEL_OPT_IN_FLAG) != 0) return true
        }

        if (override != null) return false
        if (parentId != null) {
            val parentOverride = settings?.channel_overrides?.find { it.channel_id == parentId }
            if (parentOverride != null) return false
        }
        return false
    }

    private fun materializeOptInOverrides(
        guildId: String,
        settings: UserGuildSettings,
        channels: Collection<Channel>
    ): MutableList<ChannelOverride> {
        val overrides = settings.channel_overrides.toMutableList()
        val indexByChannel = overrides.mapIndexed { index, override -> override.channel_id to index }.toMap().toMutableMap()
        val guild = entityStore.guilds.value[guildId]
        val member = userStore.getCurrentMember(guildId)
        val userId = userStore.currentUser.value?.id

        fun ensureOptIn(channelId: String) {
            val idx = indexByChannel[channelId]
            if (idx != null) {
                val existing = overrides[idx]
                if ((existing.flags and CHANNEL_OPT_IN_FLAG) == 0) {
                    overrides[idx] = existing.copy(flags = existing.flags or CHANNEL_OPT_IN_FLAG)
                }
            } else {
                indexByChannel[channelId] = overrides.size
                overrides.add(ChannelOverride(channel_id = channelId, flags = CHANNEL_OPT_IN_FLAG))
            }
        }

        channels.forEach { channel ->
            if (channel.type == 1 || channel.type == 3) return@forEach
            val canView = if (guild == null || member == null) true
            else PermissionHelper.canViewChannel(member, guild, channel, userId)
            if (!canView) return@forEach

            val optedIn = isChannelOptedIn(guildId, channel.id, channel.parent_id)
            if (optedIn) ensureOptIn(channel.id)

            // Preserve visibility for channels currently visible through an opted-in category.
            val parentId = channel.parent_id
            if (parentId != null && isChannelOptedIn(guildId, parentId)) {
                ensureOptIn(parentId)
            }
        }
        return overrides
    }

    fun setShowAllChannels(guildId: String, showAll: Boolean) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val settings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId]
            ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentlyShowAll = (settings.flags and GUILD_OPT_IN_CHANNELS_ON) == 0
        val newFlags = if (showAll) {
            (settings.flags or GUILD_OPT_IN_CHANNELS_OFF) and GUILD_OPT_IN_CHANNELS_ON.inv()
        } else {
            (settings.flags or GUILD_OPT_IN_CHANNELS_ON) and GUILD_OPT_IN_CHANNELS_OFF.inv()
        }

        val partial = if (!showAll && currentlyShowAll) {
            val seeded = materializeOptInOverrides(
                guildId = guildId,
                settings = settings,
                channels = entityStore.channels.value.values.filter { it.guild_id == guildId }
            )
            UserGuildSettings.Partial(guild_id = effectiveGuildId, flags = newFlags, channel_overrides = seeded)
        } else {
            UserGuildSettings.Partial(guild_id = effectiveGuildId, flags = newFlags)
        }

        userGuildSettingsStore.handlePartialUpdate(partial)
        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    suspend fun setCategoryFollowed(guildId: String, categoryId: String, followed: Boolean): Boolean {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val settings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId]
            ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentlyShowAll = (settings.flags and GUILD_OPT_IN_CHANNELS_ON) == 0
        val overrides = if (!followed && currentlyShowAll) {
            materializeOptInOverrides(
                guildId = guildId,
                settings = settings,
                channels = entityStore.channels.value.values.filter { it.guild_id == guildId }
            )
        } else {
            settings.channel_overrides.toMutableList()
        }
        val index = overrides.indexOfFirst { it.channel_id == categoryId }
        val existingFlags = if (index != -1) overrides[index].flags else 0
        val channelFlags = if (followed) {
            existingFlags or CHANNEL_OPT_IN_FLAG
        } else {
            existingFlags and CHANNEL_OPT_IN_FLAG.inv()
        }
        val updated = if (index != -1) overrides[index].copy(flags = channelFlags)
        else ChannelOverride(channel_id = categoryId, flags = channelFlags)
        if (index != -1) overrides[index] = updated else overrides.add(updated)

        val guildFlags = if (!followed && currentlyShowAll) {
            (settings.flags or GUILD_OPT_IN_CHANNELS_ON) and GUILD_OPT_IN_CHANNELS_OFF.inv()
        } else {
            settings.flags
        }
        val partial = UserGuildSettings.Partial(
            guild_id = effectiveGuildId,
            flags = guildFlags,
            channel_overrides = overrides
        )
        val ok = guildApi.updateUserGuildSettings(guildId, partial)
        if (ok) userGuildSettingsStore.handlePartialUpdate(partial)
        return ok
    }

    fun setChannelOptIn(guildId: String, channelId: String, enabled: Boolean) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val guildSettings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId]
            ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentlyShowAll = (guildSettings.flags and GUILD_OPT_IN_CHANNELS_ON) == 0
        val currentOverrides = if (!enabled && currentlyShowAll) {
            materializeOptInOverrides(
                guildId = guildId,
                settings = guildSettings,
                channels = entityStore.channels.value.values.filter { it.guild_id == guildId }
            )
        } else {
            guildSettings.channel_overrides.toMutableList()
        }
        val index = currentOverrides.indexOfFirst { it.channel_id == channelId }
        val existingFlags = if (index != -1) currentOverrides[index].flags else 0
        val newFlags = if (enabled) existingFlags or CHANNEL_OPT_IN_FLAG else existingFlags and CHANNEL_OPT_IN_FLAG.inv()

        val newOverride = if (index != -1) {
            currentOverrides[index].copy(flags = newFlags)
        } else {
            ChannelOverride(channel_id = channelId, flags = newFlags)
        }

        if (index != -1) currentOverrides[index] = newOverride else currentOverrides.add(newOverride)

        val guildFlags = if (!enabled && currentlyShowAll) {
            (guildSettings.flags or GUILD_OPT_IN_CHANNELS_ON) and GUILD_OPT_IN_CHANNELS_OFF.inv()
        } else {
            guildSettings.flags
        }
        val partial = UserGuildSettings.Partial(
            guild_id = effectiveGuildId,
            flags = guildFlags,
            channel_overrides = currentOverrides
        )
        userGuildSettingsStore.handlePartialUpdate(partial)
        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    fun toggleMuteChannel(guildId: String, channelId: String) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val guildSettings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId] ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentOverrides = guildSettings.channel_overrides.toMutableList()
        val index = currentOverrides.indexOfFirst { it.channel_id == channelId }
        
        val newOverride = if (index != -1) {
            currentOverrides[index].copy(muted = !currentOverrides[index].muted)
        } else {
            ChannelOverride(channel_id = channelId, muted = true)
        }
        
        if (index != -1) currentOverrides[index] = newOverride else currentOverrides.add(newOverride)

        val partial = UserGuildSettings.Partial(guild_id = effectiveGuildId, channel_overrides = currentOverrides)
        userGuildSettingsStore.handlePartialUpdate(partial)

        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    fun muteChannelForDuration(guildId: String, channelId: String, duration: Duration?) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val guildSettings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId] ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentOverrides = guildSettings.channel_overrides.toMutableList()
        val index = currentOverrides.indexOfFirst { it.channel_id == channelId }
        val muteConfig = if (duration != null) {
            MuteConfig(end_time = (Clock.System.now() + duration).toString())
        } else null

        val newOverride = if (index != -1) {
            currentOverrides[index].copy(muted = true, mute_config = muteConfig)
        } else {
            ChannelOverride(channel_id = channelId, muted = true, mute_config = muteConfig)
        }
        if (index != -1) currentOverrides[index] = newOverride else currentOverrides.add(newOverride)

        val partial = UserGuildSettings.Partial(guild_id = effectiveGuildId, channel_overrides = currentOverrides)
        userGuildSettingsStore.handlePartialUpdate(partial)

        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    fun unmuteChannel(guildId: String, channelId: String) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val guildSettings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId] ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentOverrides = guildSettings.channel_overrides.toMutableList()
        val index = currentOverrides.indexOfFirst { it.channel_id == channelId }
        if (index != -1) {
            currentOverrides[index] = currentOverrides[index].copy(muted = false, mute_config = null)
        } else {
            currentOverrides.add(ChannelOverride(channel_id = channelId, muted = false, mute_config = null))
        }

        val partial = UserGuildSettings.Partial(guild_id = effectiveGuildId, channel_overrides = currentOverrides)
        userGuildSettingsStore.handlePartialUpdate(partial)

        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    fun setChannelNotificationMode(guildId: String, channelId: String, mode: Int) {
        val effectiveGuildId = if (guildId == "@me") null else guildId
        val guildSettings = userGuildSettingsStore.userGuildSettings.value[effectiveGuildId] ?: UserGuildSettings(guild_id = effectiveGuildId)
        val currentOverrides = guildSettings.channel_overrides.toMutableList()
        val index = currentOverrides.indexOfFirst { it.channel_id == channelId }

        val newOverride = if (index != -1) {
            currentOverrides[index].copy(message_notifications = mode)
        } else {
            ChannelOverride(channel_id = channelId, message_notifications = mode)
        }
        if (index != -1) currentOverrides[index] = newOverride else currentOverrides.add(newOverride)

        val partial = UserGuildSettings.Partial(guild_id = effectiveGuildId, channel_overrides = currentOverrides)
        userGuildSettingsStore.handlePartialUpdate(partial)

        scope.launch {
            guildApi.updateUserGuildSettings(guildId, partial)
        }
    }

    fun setServerDMsAllowed(guildId: String, allowed: Boolean) {
        scope.launch {
            guildApi.updateUserGuildSettings(guildId, UserGuildSettings.Partial(message_notifications = if (allowed) 0 else 2))
        }
    }

    fun setHideMutedChannels(guildId: String, hide: Boolean) {
        scope.launch {
            guildApi.updateUserGuildSettings(guildId, UserGuildSettings.Partial(hide_muted_channels = hide))
        }
    }

    fun markCategoryAsRead(categoryId: String) {
        val channel = allGuildChannels.value[categoryId] ?: return
        val guildId = channel.guild_id ?: return
        markGuildAsRead(guildId)
    }

    fun isFolderUnread(folder: GuildFolder): Boolean {
        return folder.guild_ids.any { el ->
            val id = el.jsonPrimitive.contentOrNull ?: return@any false
            isGuildUnread(id)
        }
    }

    fun getFolderMentionCount(folder: GuildFolder): Int {
        return folder.guild_ids.sumOf { el ->
            val id = el.jsonPrimitive.contentOrNull ?: return@sumOf 0
            getGuildMentionCount(id)
        }
    }

    fun isGuildUnread(guildId: String): Boolean = guildId in guildActivitySnapshot.value.unreadGuildIds

    private inline fun countsTowardGuildUnread(
        channel: Channel,
        channels: Map<String, Channel>,
        isUnread: () -> Boolean
    ): Boolean {
        val guildId = channel.guild_id ?: return false
        if (channel.type in NON_UNREAD_CHANNEL_TYPES) return false
        if (!isUnread()) return false
        if (userGuildSettingsStore.isChannelMuted(guildId, channel.id)) return false
        val parentId = channel.parent_id
        if (parentId != null && channels[parentId]?.type == 4 &&
            userGuildSettingsStore.isChannelMuted(guildId, parentId)
        ) return false
        val guild = entityStore.guilds.value[guildId] ?: return true
        val member = userStore.getCurrentMember(guildId) ?: return true
        return PermissionHelper.canViewChannel(member, guild, channel, userStore.currentUser.value?.id)
    }

    fun getGuildMentionCount(guildId: String): Int {
        return readStateStore.guildBadges.value[guildId]?.mentions ?: 0
    }

    fun guildUnreadState(guildId: String): State<Boolean> =
        guildUnreadStates.getOrPut(guildId) {
            derivedStateOf { guildId in guildActivitySnapshot.value.unreadGuildIds }
        }

    fun guildMentionCountState(guildId: String): State<Int> =
        guildMentionStates.getOrPut(guildId) {
            derivedStateOf { guildActivitySnapshot.value.mentionCounts[guildId] ?: 0 }
        }

    fun getForumThreads(channelId: String): List<Channel> {
        return allGuildChannels.value.values.filter { it.parent_id == channelId }
    }

    fun clear() {
        _guildIds.value = emptyList()
        _privateChannelIds.value = emptySet()
        guildUnreadStates.clear()
        guildMentionStates.clear()
    }
}
