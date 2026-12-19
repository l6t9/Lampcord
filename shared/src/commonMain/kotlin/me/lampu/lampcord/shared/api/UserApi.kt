package me.lampu.lampcord.shared.api

import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import me.lampu.lampcord.shared.model.ActivityMetadata
import me.lampu.lampcord.shared.model.ConnectedAccount
import me.lampu.lampcord.shared.model.OAuth2Authorization
import me.lampu.lampcord.shared.model.Gif
import me.lampu.lampcord.shared.model.GuildFolder
import me.lampu.lampcord.shared.model.RecentAvatar
import me.lampu.lampcord.shared.model.RecentAvatarsResponse
import me.lampu.lampcord.shared.model.Relationship
import me.lampu.lampcord.shared.model.User
import me.lampu.lampcord.shared.model.UserProfile
import me.lampu.lampcord.shared.model.UserSettings
import me.lampu.lampcord.shared.model.ApplicationCommandIndex
import me.lampu.lampcord.shared.model.decodeFavoriteGifs
import me.lampu.lampcord.shared.utils.Logging

private const val RELATIONSHIP_WRITE_TIMEOUT_MS = 180_000L

sealed class FriendRequestResult {
    data object Sent : FriendRequestResult()
    data class Failed(val message: String) : FriendRequestResult()
}

class UserApi(private val rest: RestClient) {

    suspend fun getUserSettingsProto(type: Int = 2): String? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/settings-proto/$type") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) {
                response.body<SettingsProtoResponse>().settings
            } else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Settings", "Error fetching user settings proto: ${e.message}")
            null
        }
    }

    suspend fun getFavoriteGifs(): List<Gif> {
        return getUserSettingsProto(type = 2)?.let(::decodeFavoriteGifs).orEmpty()
    }

    suspend fun getCommandIndex(): ApplicationCommandIndex? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/application-command-index") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Command", "Error getting user command index: ${e.message}")
            null
        }
    }

    suspend fun getUserProfile(
        userId: String,
        guildId: String? = null,
        withMutualGuilds: Boolean = true,
        withMutualFriends: Boolean = true,
        withMutualFriendsCount: Boolean = true,
    ): UserProfile? {
        return try {
            val params = buildList {
                if (guildId != null) add("guild_id=$guildId")
                if (withMutualGuilds) add("with_mutual_guilds=true")
                if (withMutualFriends) add("with_mutual_friends=true")
                if (withMutualFriendsCount) add("with_mutual_friends_count=true")
            }.joinToString("&")
            val url = "${rest.apiBase}/users/$userId/profile${if (params.isNotEmpty()) "?$params" else ""}"
            val response = rest.httpClient.get(url) {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) {
                response.body<UserProfile>()
            } else {
                val errorBody = response.bodyAsText()
                Logging.e("Profile", "Error fetching user profile: ${response.status}, body: $errorBody")
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Profile", "Error fetching user profile: ${e.message}")
            null
        }
    }

    suspend fun getActivityMetadata(
        userId: String,
        sessionId: String,
        applicationId: String
    ): ActivityMetadata? {
        if (userId.isBlank() || sessionId.isBlank() || applicationId.isBlank()) return null
        return try {
            val response = rest.httpClient.get(
                "${rest.apiBase}/users/$userId/sessions/$sessionId/activities/$applicationId/metadata"
            ) {
                standardHeaders(rest)
            }
            if (response.status.isSuccess() && response.status.value != 204) {
                response.body<ActivityMetadata>()
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logging.e("Activity", "Error fetching activity metadata: ${e.message}")
            null
        }
    }

    suspend fun patchUser(partial: User.Partial): User? {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(partial)
            }
            if (response.status.isSuccess()) response.body<User>() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("User", "Error patching user: ${e.message}")
            null
        }
    }

    suspend fun patchUserProfile(partial: me.lampu.lampcord.shared.model.UserProfileMetadata.Partial): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/profile") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(partial)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("User", "Error patching user profile: ${e.message}")
            false
        }
    }

    suspend fun patchUserProfileRaw(body: kotlinx.serialization.json.JsonObject): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/profile") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("User", "Error patching user profile: ${e.message}")
            false
        }
    }

    suspend fun getCollectiblesPurchases(): JsonElement? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/collectibles-purchases") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<JsonElement>() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Profile", "Error fetching collectibles purchases: ${e.message}")
            null
        }
    }

    suspend fun getCollectibleProduct(skuId: String): JsonObject? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/collectibles-products/$skuId") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<JsonObject>() else null
        } catch (e: Exception) {
            Logging.e("Profile", "Error fetching collectible product $skuId: ${e.message}")
            null
        }
    }

    suspend fun getRecentAvatars(): List<RecentAvatar> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/avatars") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) {
                response.body<me.lampu.lampcord.shared.model.RecentAvatarsResponse>().avatars
            } else emptyList()
        } catch (e: Exception) {
            Logging.e("User", "Error fetching recent avatars: ${e.message}")
            emptyList()
        }
    }

    suspend fun updateAvatarId(avatarId: String): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("avatar_id", avatarId) })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("User", "Error updating avatar id: ${e.message}")
            false
        }
    }

    suspend fun getRelationships(): List<Relationship> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/relationships") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<List<Relationship>>() else emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Relationship", "Error fetching relationships: ${e.message}")
            emptyList()
        }
    }

    suspend fun getMutualFriends(userId: String): List<User> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/$userId/relationships") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) {
                val bodyText = response.bodyAsText()
                Logging.d("Relationship", "Mutual friends response for $userId: $bodyText")
                val json = rest.json
                val list = json.parseToJsonElement(bodyText).jsonArray
                list.mapNotNull { element ->
                    try {
                        val obj = element.jsonObject
                        val userObj = obj["user"] ?: obj["mutual_friend"]
                        userObj?.let { u -> json.decodeFromJsonElement<User>(u) }
                    } catch (e: Exception) {
                        null
                    }
                }
            } else {
                Logging.e("Relationship", "Failed to fetch mutual friends for $userId: ${response.status}")
                emptyList()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Relationship", "Error fetching mutual friends for $userId: ${e.message}")
            emptyList()
        }
    }

    suspend fun addRelationship(userId: String, type: Int? = null): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/users/@me/relationships/$userId") {
                standardHeaders(rest)
                timeout { requestTimeoutMillis = RELATIONSHIP_WRITE_TIMEOUT_MS }
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { type?.let { put("type", it) } })
            }
            if (!response.status.isSuccess()) {
                Logging.e("Relationship", "Create relationship $userId failed: ${response.status} ${response.bodyAsText()}")
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Relationship", "Error adding relationship: ${e.message}")
            false
        }
    }

    suspend fun addRelationshipByUsername(
        username: String,
        discriminator: String? = null,
        note: String? = null
    ): FriendRequestResult {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/users/@me/relationships") {
                standardHeaders(rest)
                timeout { requestTimeoutMillis = RELATIONSHIP_WRITE_TIMEOUT_MS }
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("username", username)
                    // `discriminator` is required but nullable: migrated users must send null.
                    put("discriminator", discriminator?.let(::JsonPrimitive) ?: JsonNull)
                    note?.take(120)?.let { put("note", it) }
                })
            }
            if (response.status.isSuccess()) {
                FriendRequestResult.Sent
            } else {
                val body = response.bodyAsText()
                Logging.e("Relationship", "Friend request to $username failed: ${response.status} $body")
                FriendRequestResult.Failed(friendRequestFailureMessage(response.status.value, body))
            }
        } catch (e: CaptchaCancelledException) {
            FriendRequestResult.Failed("Captcha was cancelled, so the friend request was not sent.")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Relationship", "Error sending friend request by username: ${e.message}")
            FriendRequestResult.Failed("Could not reach Discord. Check your connection and try again.")
        }
    }

    private fun friendRequestFailureMessage(status: Int, body: String): String {
        val discordMessage = rest.discordError(body)?.message?.takeIf { it.isNotBlank() }
        return when {
            status == 429 -> "Discord is rate limiting friend requests. Wait a moment and try again."
            status in 500..599 -> "Discord is having trouble right now (HTTP $status). Try again in a moment."
            discordMessage != null -> discordMessage
            else -> "Couldn't find that user."
        }
    }

    suspend fun deleteRelationship(userId: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/users/@me/relationships/$userId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Relationship", "Error deleting relationship: ${e.message}")
            false
        }
    }

    suspend fun updateRelationship(userId: String, nickname: String?): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/relationships/$userId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    if (nickname != null) put("nickname", nickname)
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Relationship", "Error updating relationship: ${e.message}")
            false
        }
    }

    suspend fun updateStatus(status: String): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/settings") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("status", status) })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Status", "Error updating status: ${e.message}")
            false
        }
    }

    suspend fun updateCustomStatus(text: String?, emojiName: String? = null, emojiId: String? = null): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/settings") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("custom_status", buildJsonObject {
                        put("text", text)
                        put("emoji_name", emojiName)
                        put("emoji_id", emojiId)
                    })
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Status", "Error updating custom status: ${e.message}")
            false
        }
    }

    suspend fun getUserSettings(): UserSettings? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/settings") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<UserSettings>() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Settings", "Error fetching user settings: ${e.message}")
            null
        }
    }

    suspend fun getGuildFolders(): List<GuildFolder> {
        return getUserSettings()?.guild_folders ?: emptyList()
    }

    suspend fun updateUserSettings(partial: UserSettings.Partial): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/settings") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(partial)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Settings", "Error updating user settings: ${e.message}")
            false
        }
    }

    suspend fun updateUserSettingsProto(base64Payload: String, type: Int = 1): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/users/@me/settings-proto/$type") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(mapOf("settings" to base64Payload))
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Settings", "Error updating user settings proto: ${e.message}")
            false
        }
    }

    suspend fun getFrecencySettingsProto(): String? = getUserSettingsProto(type = 2)

    suspend fun updateFrecencySettingsProto(base64Payload: String): Boolean =
        updateUserSettingsProto(base64Payload, type = 2)

    suspend fun getConnections(): List<ConnectedAccount> {
        return try {
            rest.httpClient.get("${rest.apiBase}/users/@me/connections") {
                standardHeaders(rest)
            }.body<List<ConnectedAccount>>()
        } catch (e: Exception) {
            Logging.e("Auth", "Error fetching connections: ${e.message}")
            emptyList()
        }
    }

    suspend fun getAuthorizedApps(): List<OAuth2Authorization> {
        return try {
            rest.httpClient.get("${rest.apiBase}/oauth2/tokens") {
                standardHeaders(rest)
            }.body<List<OAuth2Authorization>>()
        } catch (e: Exception) {
            Logging.e("Auth", "Error fetching authorized apps: ${e.message}")
            emptyList()
        }
    }

    suspend fun deauthorizeApp(id: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/oauth2/tokens/$id") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Auth", "Error deauthorizing app $id: ${e.message}")
            false
        }
    }

    suspend fun registerPushToken(token: String, authToken: String? = null): Boolean {
        val effectiveAuth = authToken?.takeIf { it.isNotBlank() } ?: rest.token
        if (effectiveAuth.isNullOrBlank() || token.isBlank()) return false
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/users/@me/devices") {
                standardHeaders(rest, authTokenOverride = effectiveAuth)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("provider", "gcm")
                    put("token", token)
                })
            }
            response.status.isSuccess().also { success ->
                if (success) Logging.i("FCM", "Push token registered")
                else Logging.e("FCM", "Discord rejected push registration: ${response.status}")
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("FCM", "Error registering push token: ${e.message}")
            false
        }
    }

    suspend fun getPushSyncToken(authToken: String): String? {
        if (authToken.isBlank()) return null
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/devices/sync-token") {
                standardHeaders(rest, authTokenOverride = authToken)
            }
            if (!response.status.isSuccess()) {
                Logging.e("FCM", "Discord rejected push sync-token request: ${response.status}")
                return null
            }
            val body = response.bodyAsText()
            val obj = rest.json.parseToJsonElement(body).jsonObject
            obj["token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("FCM", "Error fetching push sync token: ${e.message}")
            null
        }
    }

    suspend fun syncPushTokens(
        fcmToken: String,
        activeAuthToken: String,
        pushSyncTokens: List<String>
    ): Boolean {
        val cleanSyncTokens = pushSyncTokens.map(String::trim).filter(String::isNotEmpty).distinct()
        if (fcmToken.isBlank() || activeAuthToken.isBlank() || cleanSyncTokens.isEmpty()) return false
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/users/@me/devices/sync") {
                standardHeaders(rest, authTokenOverride = activeAuthToken)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("provider", "gcm")
                    put("token", fcmToken)
                    putJsonArray("push_sync_tokens") {
                        cleanSyncTokens.forEach { add(it) }
                    }
                })
            }
            response.status.isSuccess().also { success ->
                if (success) Logging.i("FCM", "Synced push token across ${cleanSyncTokens.size} accounts")
                else Logging.e("FCM", "Discord rejected push sync (${response.status}): ${response.bodyAsText()}")
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("FCM", "Error syncing push tokens: ${e.message}")
            false
        }
    }

    suspend fun unregisterPushToken(token: String, authToken: String): Boolean {
        if (authToken.isBlank() || token.isBlank()) return false
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/users/@me/devices") {
                standardHeaders(rest, authTokenOverride = authToken)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("provider", "gcm")
                    put("token", token)
                })
            }
            response.status.isSuccess().also { success ->
                if (success) Logging.i("FCM", "Push token unregistered")
                else Logging.e("FCM", "Discord rejected push unregistration: ${response.status}")
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("FCM", "Error unregistering push token: ${e.message}")
            false
        }
    }

    suspend fun getDevices(): List<DiscordDevice> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/devices") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<List<DiscordDevice>>() else emptyList()
        } catch (e: Exception) {
            Logging.e("Devices", "Error fetching devices: ${e.message}")
            emptyList()
        }
    }

    suspend fun getNote(userId: String): String? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/notes/$userId") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<JsonObject>()["note"]?.jsonPrimitive?.contentOrNull else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("User", "Error fetching note: ${e.message}")
            null
        }
    }

    suspend fun setNote(userId: String, note: String?): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/users/@me/notes/$userId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("note", note ?: "") })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("User", "Error setting note: ${e.message}")
            false
        }
    }

    suspend fun ignoreRelationship(userId: String): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/users/@me/relationships/$userId/ignore") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {})
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Relationship", "Error ignoring relationship: ${e.message}")
            false
        }
    }

    suspend fun getCollectiblesCatalog(): JsonElement? {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/collectibles-categories") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body<JsonElement>() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Profile", "Error fetching collectibles catalog: ${e.message}")
            null
        }
    }
}

@kotlinx.serialization.Serializable
private data class SettingsProtoResponse(
    val settings: String = ""
)

@kotlinx.serialization.Serializable
data class DiscordDevice(
    val id: String,
    val model: String? = null,
    val os: String? = null,
    val browser: String? = null,
    val client_version: String? = null,
    val last_used: String? = null,
    val ip_address: String? = null,
    val location: String? = null
)
