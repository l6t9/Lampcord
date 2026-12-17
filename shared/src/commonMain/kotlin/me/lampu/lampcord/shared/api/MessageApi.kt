package me.lampu.lampcord.shared.api

import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.append
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.client.plugins.onUpload
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLQueryComponent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.lampu.lampcord.shared.model.AllowedMentions
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.model.MessageReference
import me.lampu.lampcord.shared.model.Poll
import me.lampu.lampcord.shared.model.SearchResponse
import me.lampu.lampcord.shared.model.customEmojiCdnUrl
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.Snowflake
import kotlin.random.Random

private val RETRY_AFTER_REGEX = Regex("\"retry_after\"\\s*:\\s*([0-9.]+)")

class MessageApi(private val rest: RestClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    private fun newNonce(): String = Snowflake.nextId()

    private suspend fun <T> retryTransient(
        attempts: Int = 3,
        block: suspend () -> T?
    ): T? {
        var last: T? = null
        repeat(attempts) { attempt ->
            last = block()
            if (last != null) return last
            if (attempt < attempts - 1) delay((250L * (attempt + 1)).coerceAtMost(1500L))
        }
        return last
    }

    private fun buildAllowedMentions(
        replyTo: String?,
        allowedMentions: AllowedMentions?
    ): AllowedMentions? {
        return allowedMentions
    }

    private fun messageBody(
        content: String,
        messageReference: MessageReference?,
        tts: Boolean,
        nonce: String?,
        stickerIds: List<String>?,
        allowedMentions: AllowedMentions?,
        poll: Poll?,
        attachments: List<AttachmentRequest>? = null
    ): JsonObject = buildJsonObject {
        put("mobile_network_type", "unknown")
        put("content", content)
        put("nonce", nonce ?: newNonce())
        put("tts", tts)
        put("flags", 0)
        messageReference?.let { ref ->
            put("message_reference", buildJsonObject {
                ref.guild_id?.let { put("guild_id", it) }
                ref.channel_id?.let { put("channel_id", it) }
                ref.message_id?.let { put("message_id", it) }
                ref.type?.let { put("type", it) }
                ref.fail_if_not_exists?.let { put("fail_if_not_exists", it) }
            })
        }
        allowedMentions?.let { am ->
            put("allowed_mentions", buildJsonObject {
                putJsonArray("parse") { am.parse.forEach { add(JsonPrimitive(it)) } }
                if (am.roles.isNotEmpty()) putJsonArray("roles") { am.roles.forEach { add(JsonPrimitive(it)) } }
                if (am.users.isNotEmpty()) putJsonArray("users") { am.users.forEach { add(JsonPrimitive(it)) } }
                put("replied_user", am.replied_user)
            })
        }
        attachments?.let { list ->
            put("attachments", rest.json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(AttachmentRequest.serializer()), list))
        }
        stickerIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            putJsonArray("sticker_ids") { ids.forEach { add(JsonPrimitive(it)) } }
        }
        poll?.let { put("poll", rest.json.encodeToJsonElement(Poll.serializer(), it)) }
    }

    suspend fun sendMessage(
        channelId: String,
        content: String,
        replyTo: String? = null,
        forwardFrom: Message? = null,
        files: List<Pair<String, ByteArray>> = emptyList(),
        nonce: String? = null,
        stickerIds: List<String>? = null,
        allowedMentions: AllowedMentions? = null,
        poll: Poll? = null,
        tts: Boolean = false,
        onUploadProgress: ((Float) -> Unit)? = null,
    ): Message? {
        val settings = Settings.shared
        val bypass = settings.bypassUploadLimit

        var finalContent = transformContent(content)
        if (finalContent != content) {
            Logging.i("Message", "Transformed nitro emojis: $content -> $finalContent")
        }

        val remainingFiles = mutableListOf<Pair<String, ByteArray>>()
        if (bypass) {
            files.forEach { (name, bytes) ->
                if (bytes.size > 10 * 1024 * 1024) {
                    val url = uploadFile(name, bytes)
                    if (url != null) {
                        finalContent += (if (finalContent.isNotEmpty()) "\n" else "") + url
                    } else {
                        remainingFiles.add(name to bytes)
                    }
                } else {
                    remainingFiles.add(name to bytes)
                }
            }
        } else {
            remainingFiles.addAll(files)
        }

        val messageReference = when {
            replyTo != null -> MessageReference(
                type = 0,
                message_id = replyTo,
                channel_id = channelId,
            )
            forwardFrom != null -> MessageReference(
                type = 1,
                message_id = forwardFrom.id,
                channel_id = forwardFrom.channel_id,
                guild_id = forwardFrom.guild_id
            )
            else -> null
        }
        val effectiveMentions = buildAllowedMentions(replyTo, allowedMentions)

        return try {
            if (remainingFiles.isNotEmpty()) {
                sendMessageWithNativeUploads(
                    channelId, finalContent, messageReference, tts, nonce,
                    stickerIds, effectiveMentions, poll, remainingFiles, onUploadProgress
                ) ?: sendMessageMultipart(
                    channelId, finalContent, messageReference, tts, nonce,
                    stickerIds, effectiveMentions, poll, remainingFiles
                )
            } else {
                retryTransient(attempts = 3) {
                    val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/messages") {
                        standardHeaders(rest)
                        contentType(ContentType.Application.Json)
                        setBody(messageBody(finalContent, messageReference, tts, nonce, stickerIds, effectiveMentions, poll))
                    }
                    if (response.status.isSuccess()) response.body<Message>() else {
                        Logging.e("Messages", "Send failed ${response.status}: ${runCatching { response.bodyAsText() }.getOrDefault("")}")
                        null
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Messages", "Error sending message: ${e.message}")
            null
        }
    }

    private suspend fun sendMessageWithNativeUploads(
        channelId: String,
        content: String,
        messageReference: MessageReference?,
        tts: Boolean,
        nonce: String?,
        stickerIds: List<String>?,
        allowedMentions: AllowedMentions?,
        poll: Poll?,
        files: List<Pair<String, ByteArray>>,
        onUploadProgress: ((Float) -> Unit)?,
    ): Message? {
        val uploadedFilenames = mutableListOf<String>()
        return try {
            val uploadRequests = files.mapIndexed { index, (name, bytes) ->
                UploadFileRequest(
                    id = index.toString(),
                    filename = name,
                    file_size = bytes.size.toLong(),
                    original_content_type = getContentTypeForFile(name).toString(),
                )
            }
            val createResp = rest.httpClient.post("${rest.apiBase}/channels/$channelId/attachments") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(CreateAttachmentsPayload(uploadRequests))
            }
            if (!createResp.status.isSuccess()) return null
            val cloudAttachments = createResp.body<CreateAttachmentsResponse>().attachments
            if (cloudAttachments.size != files.size) return null

            val totalBytes = files.sumOf { it.second.size.toLong() }.coerceAtLeast(1L)
            var uploadedBytes = 0L
            val uploadedRefs = mutableListOf<AttachmentRequest>()
            for (i in files.indices) {
                val (name, bytes) = files[i]
                val cloud = cloudAttachments[i]
                if (cloud.upload_url.isBlank() || cloud.upload_filename.isBlank()) {
                    uploadedFilenames.forEach { deleteUpload(it) }
                    return null
                }
                val putResp = rest.httpClient.put(cloud.upload_url) {
                    setBody(bytes)
                    onUpload { sent, _ ->
                        val progress = ((uploadedBytes + sent).toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        onUploadProgress?.invoke(progress)
                    }
                }
                if (!putResp.status.isSuccess()) {
                    uploadedFilenames.forEach { deleteUpload(it) }
                    return null
                }
                uploadedBytes += bytes.size.toLong()
                uploadedFilenames += cloud.upload_filename
                onUploadProgress?.invoke((uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                uploadedRefs += AttachmentRequest(
                    id = cloud.id ?: i.toString(),
                    filename = name,
                    uploaded_filename = cloud.upload_filename,
                    original_content_type = getContentTypeForFile(name).toString(),
                )
            }

            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/messages") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(messageBody(content, messageReference, tts, nonce, stickerIds, allowedMentions, poll, uploadedRefs))
            }
            if (response.status.isSuccess()) response.body<Message>() else {
                Logging.e("Messages", "Send native upload failed ${response.status}: ${runCatching { response.bodyAsText() }.getOrDefault("")}")
                uploadedFilenames.forEach { deleteUpload(it) }
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) {
                uploadedFilenames.forEach { runCatching { deleteUpload(it) } }
                throw e
            }
            Logging.w("Messages", "Native upload flow failed, falling back to multipart: ${e.message}")
            uploadedFilenames.forEach { runCatching { deleteUpload(it) } }
            null
        }
    }

    private suspend fun deleteUpload(uploadFilename: String) {
        runCatching {
            val segment = uploadFilename.encodeURLPathComponent()
            rest.httpClient.delete("${rest.apiBase}/attachments/$segment") {
                standardHeaders(rest)
            }
        }
    }

    private fun String.encodeURLPathComponent(): String = buildString {
        for (b in this@encodeURLPathComponent.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            if ((ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9') || ch == '-' || ch == '_' || ch == '.' || ch == '~') {
                append(ch)
            } else {
                append('%')
                append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }

    private suspend fun sendMessageMultipart(
        channelId: String,
        content: String,
        messageReference: MessageReference?,
        tts: Boolean,
        nonce: String?,
        stickerIds: List<String>?,
        allowedMentions: AllowedMentions?,
        poll: Poll?,
        files: List<Pair<String, ByteArray>>,
    ): Message? {
        return retryTransient(attempts = 3) {
            val attachmentMetadata = files.mapIndexed { index, (name, _) ->
                AttachmentRequest(id = index.toString(), filename = name)
            }
            val payload = messageBody(content, messageReference, tts, nonce, stickerIds, allowedMentions, poll, attachmentMetadata)
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/messages") {
                standardHeaders(rest)
                setBody(MultiPartFormDataContent(
                    formData {
                        append("payload_json", payload.toString(), Headers.build {
                            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                        })
                        files.forEachIndexed { index, (name, bytes) ->
                            append("files[$index]", name, getContentTypeForFile(name), bytes.size.toLong()) {
                                write(bytes, 0, bytes.size)
                            }
                        }
                    }
                ))
            }
            if (response.status.isSuccess()) response.body<Message>() else {
                Logging.e("Messages", "Send multipart failed ${response.status}: ${runCatching { response.bodyAsText() }.getOrDefault("")}")
                null
            }
        }
    }

    suspend fun uploadFile(name: String, bytes: ByteArray): String? {
        val catboxEnabled = Settings.shared.catboxUploadEnabled
        val litterboxEnabled = Settings.shared.litterboxUploadEnabled
        if (catboxEnabled) uploadToCatbox(name, bytes)?.let { return it }
        if (litterboxEnabled) uploadToLitterbox(name, bytes)?.let { return it }
        if (!catboxEnabled && !litterboxEnabled) Logging.w("Upload", "No upload providers enabled")
        return null
    }

    private suspend fun uploadToCatbox(name: String, bytes: ByteArray): String? {
        return try {
            val response = rest.httpClient.post("https://catbox.moe/user/api.php") {
                setBody(MultiPartFormDataContent(
                    formData {
                        append("reqtype", "fileupload")
                        append("fileToUpload", name, getContentTypeForFile(name), bytes.size.toLong()) {
                            write(bytes, 0, bytes.size)
                        }
                    }
                ))
            }
            val text = response.bodyAsText()
            if (text.startsWith("https://")) text.trim() else null
        } catch (e: Exception) {
            Logging.e("Upload", "Catbox upload failed: ${e.message}")
            null
        }
    }

    private suspend fun uploadToLitterbox(name: String, bytes: ByteArray): String? {
        return try {
            val response = rest.httpClient.post("https://litterbox.catbox.moe/resources/internals/api.php") {
                setBody(MultiPartFormDataContent(
                    formData {
                        append("reqtype", "fileupload")
                        append("time", "72h")
                        append("fileToUpload", name, getContentTypeForFile(name), bytes.size.toLong()) {
                            write(bytes, 0, bytes.size)
                        }
                    }
                ))
            }
            val text = response.bodyAsText()
            if (text.startsWith("https://")) text.trim() else null
        } catch (e: Exception) {
            Logging.e("Upload", "Litterbox upload failed: ${e.message}")
            null
        }
    }

    private fun getContentTypeForFile(name: String): ContentType {
        return when {
            name.endsWith(".png", true) -> ContentType.Image.PNG
            name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) -> ContentType.Image.JPEG
            name.endsWith(".gif", true) -> ContentType.Image.GIF
            name.endsWith(".webp", true) -> ContentType.parse("image/webp")
            name.endsWith(".mp4", true) -> ContentType.Video.MP4
            name.endsWith(".mov", true) -> ContentType.Video.QuickTime
            name.endsWith(".webm", true) -> ContentType.parse("video/webm")
            name.endsWith(".m4a", true) -> ContentType.parse("audio/mp4")
            name.endsWith(".aac", true) -> ContentType.parse("audio/aac")
            name.endsWith(".mp3", true) -> ContentType.parse("audio/mpeg")
            name.endsWith(".ogg", true) || name.endsWith(".opus", true) -> ContentType.parse("audio/ogg")
            name.endsWith(".wav", true) -> ContentType.parse("audio/wav")
            name.endsWith(".3gp", true) -> ContentType.parse("audio/3gpp")
            else -> ContentType.Application.OctetStream
        }
    }

    suspend fun getChannelMessages(channelId: String, limit: Int = 50, before: String? = null): List<Message> {
        return getChannelMessagesPage(channelId, limit, before) ?: emptyList()
    }

    suspend fun getChannelMessagesPage(channelId: String, limit: Int = 50, before: String? = null): List<Message>? {
        return try {
            retryTransient(attempts = 2) {
                val response = rest.httpClient.get("${rest.apiBase}/channels/$channelId/messages") {
                    standardHeaders(rest)
                    parameter("limit", limit.coerceIn(1, 100))
                    if (before != null) parameter("before", before)
                }
                if (!response.status.isSuccess()) return@retryTransient null
                decodeMessagesPage(response.bodyAsText())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Messages", "Error fetching messages: ${e.message}")
            null
        }
    }

    private fun decodeMessagesPage(body: String): List<Message> {
        val arr = runCatching { json.parseToJsonElement(body).jsonArray }.getOrElse {
            Logging.e("Messages", "Messages response was not an array: ${it.message}")
            return emptyList()
        }
        val out = ArrayList<Message>(arr.size)
        arr.forEachIndexed { index, element ->
            runCatching { json.decodeFromJsonElement<Message>(element) }
                .onSuccess { out.add(it) }
                .onFailure { Logging.w("Messages", "Skipping unparseable message at index $index: ${it.message}") }
        }
        return out
    }

    suspend fun getMessagesAround(channelId: String, messageId: String, limit: Int = 50): List<Message> {
        return try {
            retryTransient(attempts = 2) {
                val response = rest.httpClient.get("${rest.apiBase}/channels/$channelId/messages") {
                    standardHeaders(rest)
                    parameter("around", messageId)
                    parameter("limit", limit.coerceIn(1, 100))
                }
                if (!response.status.isSuccess()) return@retryTransient null
                decodeMessagesPage(response.bodyAsText())
            } ?: emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Messages", "Error fetching messages around $messageId: ${e.message}")
            emptyList()
        }
    }

    suspend fun editMessage(channelId: String, messageId: String, content: String): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/channels/$channelId/messages/$messageId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("content", transformContent(content)) })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Message", "Error editing message: ${e.message}")
            false
        }
    }

    suspend fun editMessageAttachments(
        channelId: String,
        messageId: String,
        keptAttachmentIds: List<String>,
    ): Boolean {
        return try {
            val response = rest.httpClient.patch("${rest.apiBase}/channels/$channelId/messages/$messageId") {
                standardHeaders(rest)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("attachments", buildJsonArray {
                        keptAttachmentIds.forEach { id -> add(buildJsonObject { put("id", id) }) }
                    })
                })
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Message", "Error editing message attachments: ${e.message}")
            false
        }
    }

    private fun transformContent(content: String): String {
        val settings = Settings.shared
        if (!settings.freeNitroEmojis) return content

        val emojiRegex = Regex("""<(a?):F_([a-zA-Z0-9_]+):(\d+)>""")
        return content.replace(emojiRegex) { match ->
            val animated = match.groupValues[1] == "a"
            val name = match.groupValues[2]
            val id = match.groupValues[3]
            val url = customEmojiCdnUrl(id, animated, size = 48) + "&name=$name"
            if (settings.realmojis) "[$name]($url)" else url
        }
    }

    suspend fun deleteMessage(channelId: String, messageId: String): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/channels/$channelId/messages/$messageId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Message", "Error deleting message: ${e.message}")
            false
        }
    }

    suspend fun addReaction(channelId: String, messageId: String, emoji: String): Boolean {
        return try {
            val encodedEmoji = emoji.encodeURLQueryComponent()
            val response = rest.httpClient.put("${rest.apiBase}/channels/$channelId/messages/$messageId/reactions/$encodedEmoji/@me") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Reaction", "Error adding reaction: ${e.message}")
            false
        }
    }

    suspend fun removeReaction(channelId: String, messageId: String, emoji: String): Boolean {
        return try {
            val encodedEmoji = emoji.encodeURLQueryComponent()
            val response = rest.httpClient.delete("${rest.apiBase}/channels/$channelId/messages/$messageId/reactions/$encodedEmoji/@me") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            Logging.e("Reaction", "Error removing reaction: ${e.message}")
            false
        }
    }

    suspend fun getReactionUsers(channelId: String, messageId: String, emoji: String): List<me.lampu.lampcord.shared.model.User> {
        return try {
            val encodedEmoji = emoji.encodeURLQueryComponent()
            val response = rest.httpClient.get("${rest.apiBase}/channels/$channelId/messages/$messageId/reactions/$encodedEmoji") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body() else emptyList()
        } catch (e: Exception) {
            Logging.e("Reaction", "Error fetching reaction users: ${e.message}")
            emptyList()
        }
    }

    private fun HttpRequestBuilder.applySearchParams(
        content: String?,
        authorIds: List<String>,
        mentions: List<String>,
        has: List<String>,
        minId: String?,
        maxId: String?,
        sortOrder: String?,
        authorTypes: List<String>,
        offset: Int,
        channelIds: List<String>
    ) {
        parameter("limit", 25)
        if (offset > 0) parameter("offset", offset)
        content?.let { parameter("content", it) }
        authorIds.forEach { parameter("author_id", it) }
        mentions.forEach { parameter("mentions", it) }
        has.forEach { parameter("has", it) }
        authorTypes.forEach { parameter("author_type", it) }
        channelIds.forEach { parameter("channel_id", it) }
        minId?.let { parameter("min_id", it) }
        maxId?.let { parameter("max_id", it) }
        parameter("sort_by", "timestamp")
        parameter("sort_order", sortOrder ?: "desc")
    }

    private suspend fun requestSearch(url: String, configure: HttpRequestBuilder.() -> Unit): SearchResponse? {
        for (attempt in 0 until 8) {
            val response = rest.httpClient.get(url) {
                standardHeaders(rest)
                configure()
            }
            if (response.status.value == 202) {
                if (attempt == 7) return null
                val body = response.bodyAsText()
                val retryAfter = RETRY_AFTER_REGEX.find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
                delay((retryAfter * 1000).toLong().coerceIn(500L, 3000L))
                continue
            }
            if (!response.status.isSuccess()) return null
            return response.body()
        }
        return null
    }

    suspend fun searchChannelMessages(
        channelId: String,
        content: String? = null,
        authorIds: List<String> = emptyList(),
        mentions: List<String> = emptyList(),
        has: List<String> = emptyList(),
        minId: String? = null,
        maxId: String? = null,
        sortOrder: String? = null,
        authorTypes: List<String> = emptyList(),
        offset: Int = 0
    ): SearchResponse? {
        return try {
            requestSearch("${rest.apiBase}/channels/$channelId/messages/search") {
                applySearchParams(content, authorIds, mentions, has, minId, maxId, sortOrder, authorTypes, offset, emptyList())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Messages", "Error searching channel messages: ${e.message}")
            null
        }
    }

    suspend fun searchGuildMessages(
        guildId: String,
        content: String? = null,
        authorIds: List<String> = emptyList(),
        mentions: List<String> = emptyList(),
        has: List<String> = emptyList(),
        channelIds: List<String> = emptyList(),
        minId: String? = null,
        maxId: String? = null,
        sortOrder: String? = null,
        authorTypes: List<String> = emptyList(),
        offset: Int = 0
    ): SearchResponse? {
        return try {
            requestSearch("${rest.apiBase}/guilds/$guildId/messages/search") {
                applySearchParams(content, authorIds, mentions, has, minId, maxId, sortOrder, authorTypes, offset, channelIds)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Messages", "Error searching guild messages: ${e.message}")
            null
        }
    }

    suspend fun getMentions(limit: Int = 20, before: String? = null): List<Message> {
        return try {
            val response = rest.httpClient.get("${rest.apiBase}/users/@me/mentions") {
                standardHeaders(rest)
                parameter("limit", limit)
                if (before != null) parameter("before", before)
            }
            if (response.status.isSuccess()) response.body() else emptyList()
        } catch (e: Exception) {
            Logging.e("Messages", "Error fetching mentions: ${e.message}")
            emptyList()
        }
    }

    suspend fun votePollAnswer(channelId: String, messageId: String, answerId: Int): Boolean {
        return try {
            val response = rest.httpClient.put("${rest.apiBase}/channels/$channelId/polls/$messageId/answers/$answerId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Poll", "Error voting on poll answer $answerId: ${e.message}")
            false
        }
    }

    suspend fun unvotePollAnswer(channelId: String, messageId: String, answerId: Int): Boolean {
        return try {
            val response = rest.httpClient.delete("${rest.apiBase}/channels/$channelId/polls/$messageId/answers/$answerId") {
                standardHeaders(rest)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Poll", "Error removing vote on poll answer $answerId: ${e.message}")
            false
        }
    }

    suspend fun expirePoll(channelId: String, messageId: String): Message? {
        return try {
            val response = rest.httpClient.post("${rest.apiBase}/channels/$channelId/polls/$messageId/expire") {
                standardHeaders(rest)
            }
            if (response.status.isSuccess()) response.body() else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logging.e("Poll", "Error expiring poll: ${e.message}")
            null
        }
    }
}

@kotlinx.serialization.Serializable
data class AttachmentRequest(
    val id: String,
    val filename: String,
    val description: String? = null,
    val uploaded_filename: String? = null,
    val is_spoiler: Boolean? = null,
    val original_content_type: String? = null,
)

@kotlinx.serialization.Serializable
private data class UploadFileRequest(
    val id: String,
    val filename: String,
    val file_size: Long,
    val is_clip: Boolean = false,
    val original_content_type: String? = null,
)

@kotlinx.serialization.Serializable
private data class CreateAttachmentsPayload(val files: List<UploadFileRequest>)

@kotlinx.serialization.Serializable
data class CloudAttachment(
    val id: String? = null,
    val upload_url: String = "",
    val upload_filename: String = "",
)

@kotlinx.serialization.Serializable
private data class CreateAttachmentsResponse(val attachments: List<CloudAttachment> = emptyList())
