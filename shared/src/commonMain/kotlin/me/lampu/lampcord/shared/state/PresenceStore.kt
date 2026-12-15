package me.lampu.lampcord.shared.state

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.PresenceUpdate
import me.lampu.lampcord.shared.model.ReadyPayload
import me.lampu.lampcord.shared.model.Session

class PresenceStore(private val userApi: UserApi) {
    private val _presences = MutableStateFlow<Map<String, Map<String, PresenceUpdate>>>(emptyMap())

    private val flattenedPresences = MutableStateFlow<Map<String, PresenceUpdate>>(emptyMap())
    val presences: StateFlow<Map<String, PresenceUpdate>> = flattenedPresences.asStateFlow()
    val allPresences: StateFlow<Map<String, PresenceUpdate>> = flattenedPresences.asStateFlow()

    private val userStates = mutableMapOf<String, MutableState<PresenceUpdate?>>()
    private val userStatesLock = me.lampu.lampcord.shared.utils.PlatformLock()

    private companion object {
        const val MAX_OBSERVED_PRESENCE_STATES = 4000
    }

    private fun trimObservedStates() {
        val overflow = userStates.size - MAX_OBSERVED_PRESENCE_STATES
        if (overflow <= 0) return
        val iterator = userStates.keys.iterator()
        var removed = 0
        while (iterator.hasNext() && removed < overflow) {
            val key = iterator.next()
            userStates[key]?.value = null
            iterator.remove()
            removed++
        }
    }

    fun presenceState(userId: String): State<PresenceUpdate?> = me.lampu.lampcord.shared.utils.platformSynchronized(userStatesLock) {
        userStates.getOrPut(userId) { mutableStateOf(flattenedPresences.value[userId]) }
            .also { trimObservedStates() }
    }

    private fun flattenOne(presences: Collection<PresenceUpdate>): PresenceUpdate {
        if (presences.isEmpty()) return PresenceUpdate(status = "offline")
        fun rank(status: String?): Int = when (status) {
            "online" -> 4
            "idle" -> 3
            "dnd" -> 2
            "invisible", "offline", "unknown", null -> 0
            else -> 1
        }
        val best = presences.maxWithOrNull(
            compareBy<PresenceUpdate> { rank(it.status) }
                .thenBy { if (it.client_status != null) 1 else 0 }
                .thenBy { it.activities?.size ?: 0 }
        ) ?: return PresenceUpdate(status = "offline")

        // Merge client_status across sources so desktop online is not lost when another
        // source reports mobile-only/partial status (matches Discord's effective presence).
        var desktop: String? = null
        var mobile: String? = null
        var web: String? = null
        var embedded: String? = null
        var vr: String? = null
        fun merge(platform: String?, current: String?): String? {
            if (platform == null) return current
            return if (rank(platform) >= rank(current)) platform else current
        }
        for (p in presences) {
            val cs = p.client_status ?: continue
            desktop = merge(cs.desktop, desktop)
            mobile = merge(cs.mobile, mobile)
            web = merge(cs.web, web)
            embedded = merge(cs.embedded, embedded)
            vr = merge(cs.vr, vr)
        }
        val mergedClientStatus = if (desktop == null && mobile == null && web == null && embedded == null && vr == null) {
            best.client_status
        } else {
            me.lampu.lampcord.shared.model.ClientStatus(
                desktop = desktop,
                mobile = mobile,
                web = web,
                embedded = embedded,
                vr = vr
            )
        }
        val effectiveStatus = listOf(best.status, desktop, mobile, web, embedded, vr)
            .maxByOrNull { rank(it) } ?: best.status
        return best.copy(status = effectiveStatus, client_status = mergedClientStatus ?: best.client_status)
    }

    private fun rebuildFlattened() {
        val next = _presences.value.mapValues { (_, guildMap) -> flattenOne(guildMap.values) }
        flattenedPresences.value = next
        me.lampu.lampcord.shared.utils.platformSynchronized(userStatesLock) {
            userStates.forEach { (userId, state) -> state.value = next[userId] }
        }
    }

    private fun updateFlattened(changed: Set<String>) {
        if (changed.isEmpty()) return
        val source = _presences.value
        flattenedPresences.update { current ->
            val next = current.toMutableMap()
            me.lampu.lampcord.shared.utils.platformSynchronized(userStatesLock) {
                for (userId in changed) {
                    val guildMap = source[userId]
                    if (guildMap == null) next.remove(userId) else next[userId] = flattenOne(guildMap.values)
                    userStates[userId]?.value = next[userId]
                }
            }
            next
        }
    }

    fun handleReady(ready: ReadyPayload) {
        val newPresences = mutableMapOf<String, MutableMap<String, PresenceUpdate>>()

        ready.merged_presences?.friends?.forEach { update ->
            val userId = update.user?.id ?: update.user_id ?: return@forEach
            newPresences.getOrPut(userId) { mutableMapOf() }["global"] = update
        }

        ready.merged_presences?.guilds?.forEachIndexed { index, guildPresences ->
            val guild = ready.guilds.getOrNull(index) ?: return@forEachIndexed
            guildPresences.forEach { update ->
                val userId = update.user?.id ?: update.user_id ?: return@forEach
                newPresences.getOrPut(userId) { mutableMapOf() }[guild.id] = update
            }
        }

        ready.merged_members?.forEachIndexed { index, members ->
            val guild = ready.guilds.getOrNull(index) ?: return@forEachIndexed
            members.forEach { member ->
                val userId = member.user?.id ?: member.userId() ?: return@forEach
                member.presence?.let { p ->
                    val pWithId = if (p.user?.id == null && p.user_id == null) {
                        p.copy(user_id = userId)
                    } else p
                    newPresences.getOrPut(userId) { mutableMapOf() }[guild.id] = pWithId
                }
            }
        }

        _presences.value = newPresences
        rebuildFlattened()

        ready.sessions?.let { sessions ->
            val userId = ready.user?.id ?: return@let
            handleSessions(userId, sessions)
        }
    }

    fun handlePresenceUpdate(update: PresenceUpdate) {
        applyPresences(listOf(update))
    }

    fun applyPresences(updates: List<PresenceUpdate>) {
        if (updates.isEmpty()) return
        val changed = HashSet<String>(updates.size * 2)
        _presences.update { current ->
            val next = current.toMutableMap()
            for (update in updates) {
                val userId = update.user?.id ?: update.user_id ?: continue
                val guildId = update.guild_id ?: "global"
                val userMap = next[userId]?.toMutableMap() ?: HashMap(4)
                if (update.status == "offline") userMap.remove(guildId) else userMap[guildId] = update
                if (userMap.isEmpty()) next.remove(userId) else next[userId] = userMap
                changed.add(userId)
            }
            next
        }
        updateFlattened(changed)
    }

    fun handleSessions(userId: String, sessions: List<Session>) {
        val activeSession = sessions.find { it.active } ?: sessions.firstOrNull() ?: return
        val existing = _presences.value[userId]?.get("global")
        // Discord's "all" session carries the aggregate activity set across devices;
        // prefer it over a single active session when it is present.
        val activitySession = sessions.find { it.session_id == "all" } ?: activeSession

        fun pickStatus(client: String): String? =
            sessions.filter { it.client_info?.client == client }
                .maxByOrNull { statusRank(it.status) }?.status

        val clientStatus = me.lampu.lampcord.shared.model.ClientStatus(
            desktop = pickStatus("desktop"),
            mobile = pickStatus("mobile"),
            web = pickStatus("web"),
            embedded = pickStatus("embedded"),
            vr = pickStatus("vr")
        )

        val aggregateStatus = listOf(
            activeSession.status,
            clientStatus.desktop,
            clientStatus.web,
            clientStatus.mobile,
            clientStatus.embedded,
            clientStatus.vr,
            existing?.status
        ).maxByOrNull { statusRank(it) } ?: "online"

        val newPresence = (existing ?: PresenceUpdate(user_id = userId)).copy(
            status = aggregateStatus,
            activities = activitySession.activities,
            hidden_activities = activitySession.hidden_activities,
            client_status = clientStatus
        )
        _presences.update { current ->
            val userMap = current[userId]?.toMutableMap() ?: mutableMapOf()
            userMap["global"] = newPresence
            current + (userId to userMap)
        }
        updateFlattened(setOf(userId))
    }

    private fun statusRank(status: String?): Int = when (status) {
        "online" -> 4
        "idle" -> 3
        "dnd" -> 2
        "invisible", "offline", "unknown", null -> 0
        else -> 1
    }

    fun removeGuild(guildId: String) {
        val changed = HashSet<String>()
        _presences.update { current ->
            val next = current.toMutableMap()
            for ((userId, guildMap) in current) {
                if (!guildMap.containsKey(guildId)) continue
                val trimmed = guildMap.toMutableMap()
                trimmed.remove(guildId)
                if (trimmed.isEmpty()) next.remove(userId) else next[userId] = trimmed
                changed.add(userId)
            }
            next
        }
        if (changed.isNotEmpty()) updateFlattened(changed)
    }

    fun clear() {
        _presences.value = emptyMap()
        flattenedPresences.value = emptyMap()
        me.lampu.lampcord.shared.utils.platformSynchronized(userStatesLock) {
            userStates.values.forEach { it.value = null }
            userStates.clear()
        }
    }

    fun getUserStatus(userId: String, currentUserId: String?, currentUserStatus: String?): String {
        return getUserStatus(userId, null, currentUserId, currentUserStatus)
    }

    fun getUserStatus(userId: String, presence: PresenceUpdate?, currentUserId: String?, currentUserStatus: String?): String {
        val p = presence ?: flattenedPresences.value[userId] ?: return if (userId == currentUserId) (currentUserStatus ?: "offline") else "offline"

        val isStreaming = p.activities?.any { it.type == 1 } == true
        if (isStreaming) return "streaming"

        val status = p.status
        if (status == "offline" || status == "invisible") return status

        val cs = p.client_status
        val desktopActive = isActiveClient(cs?.desktop)
        val webActive = isActiveClient(cs?.web) || isActiveClient(cs?.embedded)
        val mobileActive = isActiveClient(cs?.mobile)
        if (mobileActive && !desktopActive && !webActive) return "mobile"

        return status
    }

    private fun isActiveClient(status: String?): Boolean =
        status == "online" || status == "idle" || status == "dnd"

    suspend fun updateStatus(status: String): Boolean {
        return userApi.updateStatus(status)
    }

    suspend fun updateCustomStatus(text: String?): Boolean {
        return userApi.updateCustomStatus(text)
    }

    fun isStatusVisible(user: me.lampu.lampcord.shared.model.User, presence: PresenceUpdate?): Boolean {
        val flags = (user.public_flags ?: 0) or (user.flags ?: 0)
        val status = presence?.status ?: "offline"
        val isStreaming = presence?.activities?.any { it.type == 1 } == true
        val isOnline = status != "offline" && status != "invisible"

        return if ((flags and 524288) != 0) {
            isOnline
        } else {
            isOnline || isStreaming
        }
    }
}
