package me.lampu.lampcord.shared.api

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.Json
import me.lampu.lampcord.shared.utils.Logging
import kotlin.time.Clock

@Serializable
data class OnboardingPromptOption(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    @SerialName("emoji_id") val emojiId: String? = null,
    @SerialName("emoji_name") val emojiName: String? = null,
    @SerialName("emoji_animated") val emojiAnimated: Boolean = false,
    @SerialName("channel_ids") val channelIds: List<String> = emptyList(),
    @SerialName("role_ids") val roleIds: List<String> = emptyList(),
)

@Serializable
data class OnboardingPrompt(
    val id: String = "",
    val title: String = "",
    val type: Int = 0,
    @SerialName("single_select") val singleSelect: Boolean = false,
    val required: Boolean = false,
    @SerialName("in_onboarding") val inOnboarding: Boolean = false,
    val options: List<OnboardingPromptOption> = emptyList(),
)

@Serializable
data class OnboardingConfig(
    @SerialName("guild_id") val guildId: String = "",
    val prompts: List<OnboardingPrompt> = emptyList(),
    @SerialName("default_channel_ids") val defaultChannelIds: List<String> = emptyList(),
    val responses: List<String> = emptyList(),
    val enabled: Boolean = false,
    @SerialName("mode") val mode: Int = 0,
    @SerialName("below_requirements") val belowRequirements: Boolean = false,
)

data class OnboardingChannel(
    val id: String,
    val name: String,
    val type: Int,
    val parentId: String? = null,
    val position: Int = 0,
    val topic: String? = null,
    val lastMessageId: String? = null,
)

class OnboardingApi(
    private val rest: RestClient,
) {
    suspend fun getOnboarding(guildId: String): OnboardingConfig? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/guilds/$guildId/onboarding") {
                standardHeaders(rest)
            }
            if (!response.status.isSuccess()) return null
            val text = response.bodyAsText()
            parseConfig(guildId, text)
        } catch (e: Exception) {
            Logging.e("Onboarding", "Failed to load onboarding for $guildId", e)
            null
        }
    }

    suspend fun hasCompletedOnboarding(guildId: String): Boolean? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/guilds/$guildId/member") {
                standardHeaders(rest)
            }
            if (!response.status.isSuccess()) return null
            val json = response.body<JsonObject>()
            val flags = json["flags"]?.jsonPrimitive?.intOrNull ?: return null
            (flags and COMPLETED_ONBOARDING_FLAG) != 0
        } catch (e: Exception) {
            Logging.e("Onboarding", "Failed to load onboarding status for $guildId", e)
            null
        }
    }

    suspend fun saveResponses(
        guildId: String,
        config: OnboardingConfig,
        selected: Set<String>,
        initial: Boolean,
    ): Boolean {
        val validOptions = config.prompts.flatMap { p -> p.options.map { it.id } }.toSet()
        require(selected.all { it in validOptions }) { "Invalid onboarding option" }
        require(selected.size <= 750) { "Too many onboarding choices" }

        val now = Clock.System.now().toEpochMilliseconds()
        val body = buildJsonObject {
            putJsonArray("onboarding_responses") { selected.forEach { add(JsonPrimitive(it)) } }
            if (initial) {
                val missing = config.prompts.firstOrNull { prompt ->
                    prompt.inOnboarding && prompt.required && prompt.options.none { it.id in selected }
                }
                require(missing == null) { "Complete the required onboarding question: ${missing?.title}" }
                putJsonObject("onboarding_prompts_seen") {
                    config.prompts.filter { it.inOnboarding }.forEach { put(it.id, now) }
                }
                putJsonObject("onboarding_responses_seen") {
                    selected.forEach { put(it, now) }
                }
            }
        }

        return try {
            val route = "${rest.apiBase}/guilds/$guildId/onboarding-responses"
            val first = if (initial) {
                postJson(route, body)
            } else {
                putJson(route, body)
            }
            if (first.status.isSuccess()) return true

            val status = first.status.value
            val text = runCatching { first.bodyAsText() }.getOrDefault("")
            val code = runCatching { Json.parseToJsonElement(text).jsonObject["code"]?.jsonPrimitive?.intOrNull }.getOrNull()

            if (!initial && status == 403 && code == 350002) {
                val missing = config.prompts.firstOrNull { prompt ->
                    prompt.inOnboarding && prompt.required && prompt.options.none { it.id in selected }
                }
                require(missing == null) { "Complete the required onboarding question: ${missing?.title}" }
                val retryBody = buildJsonObject {
                    putJsonArray("onboarding_responses") { selected.forEach { add(JsonPrimitive(it)) } }
                    putJsonObject("onboarding_prompts_seen") {
                        config.prompts.filter { it.inOnboarding }.forEach { put(it.id, now) }
                    }
                    putJsonObject("onboarding_responses_seen") {
                        selected.forEach { put(it, now) }
                    }
                }
                return postJson(route, retryBody).status.isSuccess()
            }

            if (status == 404 || status == 409 || (initial && status == 403)) {
                val alt = if (initial) putJson(route, body) else postJson(route, body)
                return alt.status.isSuccess()
            }

            Logging.e("Onboarding", "Failed to save onboarding responses: $status $text")
            false
        } catch (e: Exception) {
            Logging.e("Onboarding", "Failed to save onboarding responses for $guildId", e)
            false
        }
    }

    suspend fun getBrowsableChannels(guildId: String): List<OnboardingChannel> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/guilds/$guildId/channels?permissions=true") {
                standardHeaders(rest)
            }
            if (!response.status.isSuccess()) return emptyList()
            val arr = response.body<JsonArray>()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val type = obj["type"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                if (type != CATEGORY_TYPE && type !in BROWSABLE_TYPES) return@mapNotNull null
                val permissions = obj["permissions"]?.jsonPrimitive?.contentOrNull
                val canView = permissions?.let { permStr ->
                    permStr.toULongOrNull()?.let { (it and (1uL shl 10)) != 0uL } ?: true
                } ?: true
                if (!canView) return@mapNotNull null
                OnboardingChannel(
                    id = id,
                    name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "",
                    type = type,
                    parentId = obj["parent_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" },
                    position = obj["position"]?.jsonPrimitive?.intOrNull ?: 0,
                    topic = obj["topic"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" },
                    lastMessageId = obj["last_message_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" },
                )
            }.sortedWith(compareBy(OnboardingChannel::position, OnboardingChannel::name))
        } catch (e: Exception) {
            Logging.e("Onboarding", "Failed to load channels for $guildId", e)
            emptyList()
        }
    }

    suspend fun setChannelOptIns(guildId: String, overrides: Map<String, Int>): Boolean {
        return try {
            val body = buildJsonObject {
                putJsonObject("channel_overrides") {
                    overrides.forEach { (channelId, flags) ->
                        putJsonObject(channelId) {
                            put("flags", flags)
                        }
                    }
                }
            }
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/guilds/$guildId/settings") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Onboarding", "Failed to update channel opt-ins for $guildId", e)
            false
        }
    }

    private suspend fun postJson(url: String, body: JsonObject) = rest.httpClient.post(url) {
        standardHeaders(rest)
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private suspend fun putJson(url: String, body: JsonObject) = rest.httpClient.put(url) {
        standardHeaders(rest)
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private fun parseConfig(guildId: String, text: String): OnboardingConfig? {
        val root = Json.parseToJsonElement(text).jsonObject
        val obj = (root["onboarding"] as? JsonObject) ?: root
        val prompts = (obj["prompts"] as? JsonArray)?.mapNotNull { el ->
            val p = el as? JsonObject ?: return@mapNotNull null
            val id = p["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val options = (p["options"] as? JsonArray)?.mapNotNull { oel ->
                val o = oel as? JsonObject ?: return@mapNotNull null
                val oid = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val emoji = o["emoji"] as? JsonObject
                OnboardingPromptOption(
                    id = oid,
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: "",
                    description = o["description"]?.jsonPrimitive?.contentOrNull,
                    emojiId = emoji?.get("id")?.jsonPrimitive?.contentOrNull,
                    emojiName = emoji?.get("name")?.jsonPrimitive?.contentOrNull,
                    emojiAnimated = emoji?.get("animated")?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                    channelIds = (o["channel_ids"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                    roleIds = (o["role_ids"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                )
            } ?: emptyList()
            OnboardingPrompt(
                id = id,
                title = p["title"]?.jsonPrimitive?.contentOrNull ?: "",
                type = p["type"]?.jsonPrimitive?.intOrNull ?: 0,
                singleSelect = p["single_select"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                required = p["required"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                inOnboarding = p["in_onboarding"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                options = options,
            )
        } ?: emptyList()

        val defaults = (obj["default_channel_ids"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val responses = (obj["responses"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val enabled = obj["enabled"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
        val belowRequirements = obj["below_requirements"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false
        val mode = obj["mode"]?.jsonPrimitive?.intOrNull ?: 0
        val gId = obj["guild_id"]?.jsonPrimitive?.contentOrNull ?: guildId

        if (!enabled && prompts.isEmpty() && defaults.isEmpty()) return null
        return OnboardingConfig(
            guildId = gId,
            prompts = prompts,
            defaultChannelIds = defaults,
            responses = responses,
            enabled = enabled,
            mode = mode,
            belowRequirements = belowRequirements,
        )
    }

    companion object {
        const val OPTED_IN_FLAG = 1 shl 12
        private const val COMPLETED_ONBOARDING_FLAG = 1 shl 1
        private const val VIEW_CHANNEL_PERMISSION = 1L shl 10
        private const val CATEGORY_TYPE = 4
        private val BROWSABLE_TYPES = setOf(0, 2, 5, 13, 15, 16)
    }
}
