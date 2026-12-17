package me.lampu.lampcord.shared.state.handlers

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import me.lampu.lampcord.shared.model.MergedPresences
import me.lampu.lampcord.shared.model.PresenceUpdate
import me.lampu.lampcord.shared.model.Session
import me.lampu.lampcord.shared.state.GatewayEventHandler
import me.lampu.lampcord.shared.state.PresenceStore
import me.lampu.lampcord.shared.state.UserStore

class PresenceEventHandler(
    private val json: Json,
    private val presenceStore: PresenceStore,
    private val userStore: UserStore
) : GatewayEventHandler {
    override val supportedEvents = setOf("PRESENCE_UPDATE", "SESSIONS_REPLACE", "READY_SUPPLEMENTAL")

    override fun handleEvent(type: String, data: JsonElement?) {
        if (data == null) return
        when (type) {
            "PRESENCE_UPDATE" -> handlePresenceUpdate(data)
            "SESSIONS_REPLACE" -> handleSessionsReplace(data)
            "READY_SUPPLEMENTAL" -> handleReadySupplemental(data)
        }
    }

    private fun handlePresenceUpdate(data: JsonElement) {
        try {
            val presence = json.decodeFromJsonElement<PresenceUpdate>(data)
            presenceStore.handlePresenceUpdate(presence)
            
            presence.user?.let { userStore.handleUserUpdate(it) }
        } catch (e: Exception) {
            me.lampu.lampcord.shared.utils.Logging.w("PresenceHandler", "Failed to parse PRESENCE_UPDATE: ${e.message}")
        }
    }

    private fun handleSessionsReplace(data: JsonElement) {
        try {
            val sessions = json.decodeFromJsonElement<List<Session>>(data)
            val userId = userStore.currentUser.value?.id ?: return
            presenceStore.handleSessions(userId, sessions)
        } catch (e: Exception) { }
    }

    private fun handleReadySupplemental(data: JsonElement) {
        try {
            val merged = data.jsonObject["merged_presences"]?.let {
                runCatching { json.decodeFromJsonElement<MergedPresences>(it) }.getOrNull()
            } ?: return

            val updates = mutableListOf<PresenceUpdate>()

            merged.friends.orEmpty().forEach { p ->
                p.user?.let { userStore.handleUserUpdate(it) }
                updates.add(if (p.guild_id == null) p.copy(guild_id = "global") else p)
            }

            merged.guilds.orEmpty().forEach { guildPresences ->
                guildPresences.forEach { p ->
                    p.user?.let { userStore.handleUserUpdate(it) }
                    updates.add(p)
                }
            }

            if (updates.isNotEmpty()) presenceStore.applyPresences(updates)
        } catch (e: Exception) {
            me.lampu.lampcord.shared.utils.Logging.w("PresenceHandler", "Failed to parse READY_SUPPLEMENTAL: ${e.message}")
        }
    }
}
