package me.lampu.lampcord.shared.api

import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.Onboarding
import me.lampu.lampcord.shared.model.OnboardingPrompt
import me.lampu.lampcord.shared.model.ThreadListResponse
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.getCurrentTimeMillis

private const val COMPLETED_ONBOARDING_FLAG = 1 shl 1

class ChannelApi(private val rest: RestClient) {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    suspend fun ringCall(channelId: String): Boolean = callAction(channelId, "ring", all = true)

    suspend fun stopRinging(channelId: String, all: Boolean = false): Boolean = callAction(channelId, "stop-ringing", all)

    private suspend fun callAction(channelId: String, action: String, all: Boolean): Boolean {
        require(channelId.toULongOrNull() != null)
        return try {
            rest.httpClient.post("${rest.apiBase}/channels/$channelId/call/$action") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { if (all) put("recipients", JsonNull) })
            }.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getGuildChannels(guildId: String): List<Channel> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/guilds/$guildId/channels") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) {
                response.body()
            } else {
                if (response.status.value == 429) {
                    Logging.w("RateLimit", "Rate limited while fetching channels for guild $guildId")
                }
                emptyList()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Guild", "Error fetching channels: ${e.message}")
            emptyList()
        }
    }

    suspend fun getChannel(channelId: String): Channel? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/channels/$channelId") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Channel", "Error fetching channel: ${e.message}")
            null
        }
    }

    suspend fun createThread(
        channelId: String,
        name: String,
        content: String,
        appliedTags: List<String> = emptyList()
    ): Channel? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/threads") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("name", name)
                    put("auto_archive_duration", 4320)
                    put("message", buildJsonObject {
                        put("content", content)
                    })
                    put("applied_tags", buildJsonArray {
                        appliedTags.forEach { add(it) }
                    })
                })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Thread", "Error creating thread: ${e.message}")
            null
        }
    }

    suspend fun createThreadFromMessage(
        channelId: String,
        messageId: String,
        name: String
    ): Channel? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/messages/$messageId/threads") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("name", name)
                    put("auto_archive_duration", 4320)
                })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Thread", "Error creating thread from message: ${e.message}")
            null
        }
    }

    suspend fun updateChannel(channelId: String, name: String?, topic: String? = null, nsfw: Boolean? = null): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/channels/$channelId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    if (name != null) put("name", name)
                    if (topic != null) put("topic", topic)
                    if (nsfw != null) put("nsfw", nsfw)
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            false
        }
    }

    suspend fun joinThread(threadId: String): Boolean {
        return try {
            rest.httpClient.put("${rest.apiBase}/channels/$threadId/thread-members/@me") {
                standardHeaders(rest)
            }.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Threads", "Error joining thread: ${e.message}")
            false
        }
    }

    suspend fun leaveThread(threadId: String): Boolean {
        return try {
            rest.httpClient.delete("${rest.apiBase}/channels/$threadId/thread-members/@me") {
                standardHeaders(rest)
            }.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Threads", "Error leaving thread: ${e.message}")
            false
        }
    }

    suspend fun updateThread(
        threadId: String,
        name: String? = null,
        archived: Boolean? = null,
        locked: Boolean? = null,
        appliedTags: List<String>? = null
    ): Channel? {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/channels/$threadId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    if (name != null) put("name", name)
                    if (archived != null) put("archived", archived)
                    if (locked != null) put("locked", locked)
                    if (appliedTags != null) {
                        put("applied_tags", buildJsonArray { appliedTags.forEach { add(it) } })
                    }
                })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Thread", "Error updating thread: ${e.message}")
            null
        }
    }

    suspend fun deleteChannel(channelId: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/channels/$channelId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            false
        }
    }

    suspend fun pinDmChannel(channelId: String): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/users/@me/channels/pins/$channelId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Channel", "Error pinning DM: ${e.message}")
            false
        }
    }

    suspend fun unpinDmChannel(channelId: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/users/@me/channels/pins/$channelId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Channel", "Error unpinning DM: ${e.message}")
            false
        }
    }

    suspend fun getPrivateChannels(): List<Channel> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/channels") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body() else emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("DM", "Error fetching DMs: ${e.message}")
            emptyList()
        }
    }

    suspend fun openDm(userId: String): Channel? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/users/@me/channels") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("recipient_id", userId) })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            Logging.e("DM", "Error opening DM: ${e.message}")
            null
        }
    }

    suspend fun createInvite(
        channelId: String,
        maxAge: Int = 604800,
        maxUses: Int = 0,
        temporary: Boolean = false,
        unique: Boolean = true,
    ): me.lampu.lampcord.shared.model.Invite? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/invites") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("max_age", maxAge)
                    put("max_uses", maxUses)
                    put("temporary", temporary)
                    put("unique", unique)
                })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Invite", "Error creating invite: ${e.message}")
            null
        }
    }

    suspend fun getActiveThreads(channelId: String): ThreadListResponse? {
        return try {
            rest.httpClient.get("${rest.apiBase}/channels/$channelId/threads/active") {
                standardHeaders(rest)
            }.body()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Threads", "Error fetching active threads: ${e.message}")
            null
        }
    }

    suspend fun searchThreads(
        channelId: String,
        limit: Int = 25,
        name: String? = null,
        archived: Boolean? = null,
        offset: Int = 0,
    ): ThreadListResponse? {
        return try {
            rest.httpClient.get("${rest.apiBase}/channels/$channelId/threads/search") {
                standardHeaders(rest)
                parameter("limit", limit)
                parameter("tag_setting", "match_some")
                if (name != null) {
                    parameter("name", name)
                } else if (archived == true) {
                    parameter("archived", true)
                    parameter("sort_by", "last_message_time")
                    parameter("sort_order", "desc")
                    parameter("offset", offset)
                }
            }.body()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Threads", "Error searching threads: ${e.message}")
            null
        }
    }

    suspend fun getArchivedPublicThreads(channelId: String, limit: Int = 100, before: String? = null): ThreadListResponse? {
        return try {
            rest.httpClient.get("${rest.apiBase}/channels/$channelId/threads/archived/public") {
                standardHeaders(rest)
                parameter("limit", limit)
                if (before != null) {
                    parameter("before", before)
                }
            }.body()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Threads", "Error fetching archived threads: ${e.message}")
            null
        }
    }

    suspend fun getGuildOnboarding(guildId: String): Onboarding? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/guilds/$guildId/onboarding") {
                standardHeaders(rest)
            }
            if (!response.status.isSuccess()) return null
            val body = json.decodeFromString<JsonElement>(response.body<String>()).jsonObject
            val onboarding = body["onboarding"]?.jsonObject ?: body
            json.decodeFromJsonElement<Onboarding>(
                buildJsonObject {
                    onboarding.forEach { (key, value) -> put(key, value) }
                    put("guild_id", guildId)
                }
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Guild", "Error fetching guild onboarding: ${e.message}")
            null
        }
    }

    suspend fun hasCompletedOnboarding(guildId: String): Boolean? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/guilds/$guildId/member") {
                standardHeaders(rest)
            }
            if (!response.status.isSuccess()) return null
            val body = json.decodeFromString<JsonElement>(response.body<String>()).jsonObject
            val flags = body["flags"]?.jsonPrimitive?.intOrNull ?: return null
            (flags and COMPLETED_ONBOARDING_FLAG) != 0
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Guild", "Error fetching onboarding status: ${e.message}")
            null
        }
    }
    suspend fun saveOnboardingResponses(
        guildId: String,
        optionIds: Set<String>,
        prompts: List<OnboardingPrompt>,
        initial: Boolean
    ): Boolean {
        val body = buildJsonObject {
            put("onboarding_responses", buildJsonArray { optionIds.forEach { add(it) } })
            if (initial) {
                val now = getCurrentTimeMillis()
                put("onboarding_prompts_seen", buildJsonObject {
                    prompts.filter { it.in_onboarding }.forEach { put(it.id, now) }
                })
                put("onboarding_responses_seen", buildJsonObject {
                    optionIds.forEach { put(it, now) }
                })
            }
        }
        val verbs = if (initial) listOf("POST", "PUT") else listOf("PUT", "POST")
        var lastError: Exception? = null
        verbs.forEach { verb ->
            try {
                val response = rest.httpClient.request("${rest.apiBase}/guilds/$guildId/onboarding-responses") {
                    method = HttpMethod.parse(verb)
                    standardHeaders(rest)
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
                if (response.status.isSuccess()) return true
                if (response.status.value !in 403..409) return false
                lastError = IllegalStateException("HTTP ${response.status.value} for $verb")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastError = e
            }
        }
        Logging.e("Guild", "Error saving onboarding responses: ${lastError?.message}")
        return false
    }

    suspend fun getPinnedMessages(channelId: String): List<Message> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/channels/$channelId/pins") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body() else emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Pinned", "Error fetching pinned messages: ${e.message}")
            emptyList()
        }
    }

    suspend fun getPinnedMessagesPage(channelId: String, limit: Int = 50, before: String? = null): JsonElement? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/channels/$channelId/messages/pins") {
                standardHeaders(rest)
                parameter("limit", limit.coerceIn(1, 50))
                if (before != null) parameter("before", before)
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Pinned", "Error fetching pinned messages page: ${e.message}")
            null
        }
    }

    suspend fun pinMessage(channelId: String, messageId: String): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/channels/$channelId/pins/$messageId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Message", "Error pinning message: ${e.message}")
            false
        }
    }

    suspend fun unpinMessage(channelId: String, messageId: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/channels/$channelId/pins/$messageId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Message", "Error unpinning message: ${e.message}")
            false
        }
    }

    suspend fun triggerTyping(channelId: String): Boolean {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/typing") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            false
        }
    }

    suspend fun ackMessage(
        channelId: String,
        messageId: String,
        token: String? = null,
        lastViewed: Int? = null,
        flags: Int? = null,
    ): String? {
        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            try {
                val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/messages/$messageId/ack") {
                    standardHeaders(rest)
                    contentType(ContentType.Application.Json)
                    setBody(buildJsonObject {
                        put("token", token?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("last_viewed", lastViewed ?: defaultLastViewed())
                        if (flags != null) put("flags", flags)
                    })
                }
                if (!response.status.isSuccess()) {
                    lastError = null
                    Logging.e("Message", "Ack failed ${response.status}: ${runCatching { response.bodyAsText() }.getOrDefault("")}")
                    return null
                }
                return runCatching {
                    response.bodyAsText()
                        .takeIf { it.isNotBlank() }
                        ?.let { json.parseToJsonElement(it).jsonObject["token"] }
                        ?.let { it as? JsonPrimitive }
                        ?.contentOrNull
                }.getOrNull()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastError = e
                if (attempt < 2) delay(((attempt + 1) * 2000).toLong())
            }
        }
        Logging.e("Message", "Error acking message: ${lastError?.message}")
        return null
    }

    private fun defaultLastViewed(): Int =
        ((getCurrentTimeMillis() - 1420070400000L) / 86_400_000L)
            .coerceAtLeast(0L).toInt()

    suspend fun ackBulk(readStates: Map<String, String>): Boolean {
        if (readStates.isEmpty()) return true
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/read-states/ack-bulk") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("read_states", buildJsonArray {
                        readStates.forEach { (channelId, messageId) ->
                            add(buildJsonObject {
                                put("channel_id", channelId)
                                put("message_id", messageId)
                                put("read_state_type", 0)
                            })
                        }
                    })
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Message", "Error bulk-acking read states: ${e.message}")
            false
        }
    }

    suspend fun createGroupDm(recipientIds: List<String>): Channel? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/users/@me/channels") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("recipients", buildJsonArray { recipientIds.forEach { add(it) } })
                })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("DM", "Error creating group DM: ${e.message}")
            null
        }
    }

    suspend fun createGuildChannel(
        guildId: String,
        name: String,
        type: Int,
        parentId: String? = null,
        topic: String? = null,
    ): Channel? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/guilds/$guildId/channels") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("name", name)
                    put("type", type)
                    if (parentId != null) put("parent_id", parentId) else put("parent_id", JsonNull)
                    if (topic != null) put("topic", topic)
                })
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Channel", "Error creating guild channel: ${e.message}")
            null
        }
    }

    suspend fun editPermissionOverwrite(
        channelId: String,
        overwriteId: String,
        type: Int,
        allow: String? = null,
        deny: String? = null,
    ): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/channels/$channelId/permissions/$overwriteId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("type", type)
                    if (allow != null) put("allow", allow)
                    if (deny != null) put("deny", deny)
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Channel", "Error editing permission overwrite: ${e.message}")
            false
        }
    }

    suspend fun deletePermissionOverwrite(channelId: String, overwriteId: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/channels/$channelId/permissions/$overwriteId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Channel", "Error deleting permission overwrite: ${e.message}")
            false
        }
    }

    suspend fun ackPins(channelId: String): Boolean {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/pins/ack") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {})
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Channel", "Error acking pins: ${e.message}")
            false
        }
    }

    suspend fun muteChannelForDuration(channelId: String, guildId: String?, durationSeconds: Long): Boolean {
        return try {
            val settingsGuildId = guildId ?: "@me"
            val endTime = (kotlin.time.Clock.System.now() + durationSeconds.seconds).toString()
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/guilds/$settingsGuildId/settings") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("channel_overrides", buildJsonArray {
                        add(buildJsonObject {
                            put("channel_id", channelId)
                            put("muted", true)
                            put("mute_config", buildJsonObject {
                                put("selected_time_window", durationSeconds)
                                put("duration", durationSeconds)
                                put("end_time", endTime)
                            })
                        })
                    })
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            println("Error muting channel: ${e.message}")
            false
        }
    }
}
