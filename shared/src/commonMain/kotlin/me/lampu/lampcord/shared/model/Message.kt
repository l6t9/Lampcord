package me.lampu.lampcord.shared.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.decodeFromJsonElement

object NonceSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("nonce", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String? {
        return when (val input = (decoder as? JsonDecoder)?.decodeJsonElement()) {
            is JsonPrimitive -> input.contentOrNull
            else -> null
        }
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) {
            encoder.encodeNull()
        } else {
            encoder.encodeString(value)
        }
    }
}

@Serializable
data class Message(
    val id: String,
    val channel_id: String,
    val author: User? = null,
    val content: String = "",
    val timestamp: String = "",
    val edited_timestamp: String? = null,
    val tts: Boolean = false,
    val mention_everyone: Boolean = false,
    val mentions: List<User> = emptyList(),
    val mention_roles: List<String> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val embeds: List<Embed> = emptyList(),
    val reactions: List<MessageReaction>? = null,
    @Serializable(with = NonceSerializer::class)
    val nonce: String? = null,
    val pinned: Boolean = false,
    val webhook_id: String? = null,
    val type: Int? = null,
    val member: Member? = null,
    val guild_id: String? = null,
    val application_id: String? = null,
    val referenced_message: Message? = null,
    val message_reference: MessageReference? = null,
    val sticker_items: List<StickerItem>? = null,
    val stickers: List<Sticker>? = null,
    val message_snapshots: List<MessageSnapshot>? = null,
    val poll: Poll? = null,
    val components: List<MessageComponent>? = null,
    val flags: Int? = null,
    val interaction: MessageInteraction? = null,
    val interaction_metadata: MessageInteractionMetadata? = null,
    val thread: Channel? = null,
    val isPending: Boolean = false,
    val sendError: String? = null,
    val hit: Boolean = false,
    val isDeleted: Boolean = false,
    val oldContent: String? = null,
    @kotlinx.serialization.Transient val pendingAttachments: List<PendingFile> = emptyList()
) {

    val isComponentsV2: Boolean get() = ((flags ?: 0) and COMPONENTS_V2_FLAG) != 0
    val isEphemeral: Boolean get() = ((flags ?: 0) and EPHEMERAL_FLAG) != 0
    val suppressNotifications: Boolean get() = ((flags ?: 0) and SUPPRESS_NOTIFICATIONS_FLAG) != 0

    val previewText: String
        get() = if (content.isNotBlank()) {
            content
        } else {
            val collected = components.orEmpty().flatMap { it.collectText() }.joinToString("\n").trim()
            if (collected.isNotBlank()) collected
            else components.orEmpty().flatMap { it.collectFallbackText() }.joinToString("\n").trim()
        }

    fun merge(data: JsonObject, json: Json = Json { ignoreUnknownKeys = true }): Message {
        return this.copy(
            content = data.stringField("content") ?: content,
            tts = data.boolField("tts") ?: tts,
            mention_everyone = data.boolField("mention_everyone") ?: mention_everyone,
            mentions = data.decodeField<List<User>>("mentions", json) ?: mentions,
            mention_roles = data.decodeField<List<String>>("mention_roles", json) ?: mention_roles,
            edited_timestamp = data.stringField("edited_timestamp") ?: edited_timestamp,
            embeds = data.decodeField<List<Embed>>("embeds", json) ?: embeds,
            attachments = data.decodeField<List<Attachment>>("attachments", json) ?: attachments,
            reactions = if ("reactions" in data) data.decodeField<List<MessageReaction>>("reactions", json) else reactions,
            components = if ("components" in data) data.decodeField<List<MessageComponent>>("components", json) else components,
            flags = data.intField("flags") ?: flags,
            pinned = data.boolField("pinned") ?: pinned,
            type = data.intField("type") ?: type,
            poll = if ("poll" in data) data.decodeField<Poll>("poll", json) else poll,
            thread = if ("thread" in data) data.decodeField<Channel>("thread", json) else thread,
            interaction = if ("interaction" in data) data.decodeField<MessageInteraction>("interaction", json) else interaction,
            interaction_metadata = if ("interaction_metadata" in data) data.decodeField<MessageInteractionMetadata>("interaction_metadata", json) else interaction_metadata,
            sticker_items = if ("sticker_items" in data) data.decodeField<List<StickerItem>>("sticker_items", json) else sticker_items,
            stickers = if ("stickers" in data) data.decodeField<List<Sticker>>("stickers", json) else stickers,
            message_snapshots = if ("message_snapshots" in data) data.decodeField<List<MessageSnapshot>>("message_snapshots", json) else message_snapshots,
            referenced_message = if ("referenced_message" in data) data.decodeField<Message>("referenced_message", json) else referenced_message,
            message_reference = if ("message_reference" in data) data.decodeField<MessageReference>("message_reference", json) else message_reference,
            member = if ("member" in data) data.decodeField<Member>("member", json) else member,
            application_id = data.stringField("application_id") ?: application_id,
            author = if ("author" in data) data.decodeField<User>("author", json) else author
        )
    }
}

private inline fun <reified T> JsonObject.decodeField(key: String, json: Json): T? =
    this[key]?.takeIf { it !is JsonNull }?.let { element ->
        runCatching { json.decodeFromJsonElement<T>(element) }.getOrNull()
    }

private fun JsonObject.stringField(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.boolField(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.boolean

private fun JsonObject.intField(key: String): Int? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private const val COMPONENTS_V2_FLAG = 1 shl 15
private const val EPHEMERAL_FLAG = 1 shl 6
private const val SUPPRESS_NOTIFICATIONS_FLAG = 1 shl 12

fun MessageComponent.collectText(): List<String> = buildList {    content?.takeIf { it.isNotBlank() }?.let { add(it) }
    components?.forEach { addAll(it.collectText()) }
    accessory?.let { addAll(it.collectText()) }
}

fun MessageComponent.collectFallbackText(): List<String> = buildList {
    label?.takeIf { it.isNotBlank() }?.let { add(it) }
    name?.takeIf { it.isNotBlank() }?.let { add(it) }
    description?.takeIf { it.isNotBlank() }?.let { add(it) }
    content?.takeIf { it.isNotBlank() }?.let { add(it) }
    items?.forEach { item -> item.description?.takeIf { it.isNotBlank() }?.let { add(it) } }
    components?.forEach { addAll(it.collectFallbackText()) }
    accessory?.let { addAll(it.collectFallbackText()) }
}

fun collectReferencedAttachments(components: List<MessageComponent>): Set<String> {
    val keys = mutableSetOf<String>()

    fun collect(component: MessageComponent) {
        component.media?.attachmentKey()?.let { keys.add(it) }
        component.file?.attachmentKey()?.let { keys.add(it) }
        component.items.orEmpty().forEach { item -> item.media.attachmentKey()?.let { keys.add(it) } }
        component.components.orEmpty().forEach { collect(it) }
        component.accessory?.let { collect(it) }
    }

    components.forEach { collect(it) }
    return keys
}

private fun UnfurledMediaItem.attachmentKey(): String? =
    attachment_id ?: url.takeIf { it.startsWith("attachment://") }?.removePrefix("attachment://")

@Serializable
data class AllowedMentions(
    val parse: List<String> = emptyList(),
    val roles: List<String> = emptyList(),
    val users: List<String> = emptyList(),
    val replied_user: Boolean = true
)

@Serializable
data class MessageReference(
    val message_id: String? = null,
    val channel_id: String? = null,
    val guild_id: String? = null,
    val fail_if_not_exists: Boolean? = null,
    val type: Int? = null
)

@Serializable
data class MessageSnapshot(
    val message: SnapshotMessage
)

@Serializable
data class SnapshotMessage(
    val author: User? = null,
    val content: String = "",
    val timestamp: String = "",
    val edited_timestamp: String? = null,
    val attachments: List<Attachment> = emptyList(),
    val embeds: List<Embed> = emptyList(),
    val type: Int? = null,
    val flags: Int? = null,
    val sticker_items: List<StickerItem>? = null,
    val components: List<MessageComponent>? = null
)

val SnapshotMessage.isComponentsV2: Boolean get() = ((flags ?: 0) and COMPONENTS_V2_FLAG) != 0

val SnapshotMessage.previewText: String
    get() = if (content.isNotBlank()) {
        content
    } else {
        val collected = components.orEmpty().flatMap { it.collectText() }.joinToString("\n").trim()
        if (collected.isNotBlank()) collected
        else components.orEmpty().flatMap { it.collectFallbackText() }.joinToString("\n").trim()
    }

@Serializable
data class Poll(
    val question: PollMedia,
    val answers: List<PollAnswer>,
    val expiry: String? = null,
    val allow_multiselect: Boolean = false,
    val layout_type: Int = 1,
    val results: PollResults? = null
)

@Serializable
data class PollMedia(
    val text: String? = null,
    val emoji: Emoji? = null
)

@Serializable
data class PollAnswer(
    val answer_id: Int,
    val poll_media: PollMedia
)

@Serializable
data class PollResults(
    val is_finalized: Boolean,
    val answer_counts: List<PollAnswerCount>
)

@Serializable
data class PollAnswerCount(
    val id: Int,
    val count: Int,
    val me_voted: Boolean
)

@Serializable
data class MessageComponent(
    val type: Int,
    val id: Int? = null,
    val components: List<MessageComponent>? = null,
    val style: Int? = null,
    val label: String? = null,
    val emoji: Emoji? = null,
    val custom_id: String? = null,
    val url: String? = null,
    val disabled: Boolean? = null,
    val placeholder: String? = null,
    val min_values: Int? = null,
    val max_values: Int? = null,
    val options: List<SelectMenuOption>? = null,

    val content: String? = null,
    val media: UnfurledMediaItem? = null,
    val items: List<MediaGalleryItem>? = null,
    val accessory: MessageComponent? = null,
    val accent_color: Int? = null,
    val spoiler: Boolean? = null,
    val divider: Boolean? = null,
    val spacing: Int? = null,
    val file: UnfurledMediaItem? = null,
    val name: String? = null,
    val size: Int? = null,
    val description: String? = null
)

@Serializable
data class UnfurledMediaItem(
    val url: String = "",
    val proxy_url: String? = null,
    val height: Int? = null,
    val width: Int? = null,
    val placeholder: String? = null,
    val content_type: String? = null,
    val flags: Int? = null,
    val attachment_id: String? = null
) {
    val isAnimated: Boolean get() = ((flags ?: 0) and 1) != 0
}

@Serializable
data class MediaGalleryItem(
    val media: UnfurledMediaItem = UnfurledMediaItem(),
    val description: String? = null,
    val spoiler: Boolean? = null,
    val id: Int? = null
)

@Serializable
data class SelectMenuOption(
    val label: String,
    val value: String,
    val description: String? = null,
    val emoji: Emoji? = null,
    val default: Boolean = false
)

@Serializable
data class MessageInteraction(
    val id: String,
    val type: Int,
    val name: String,
    val user: User? = null,
    val ephemerality_reason: Int? = null
)

@Serializable
data class MessageInteractionMetadata(
    val id: String,
    val type: Int,
    val user: User? = null,
    val authorizing_integration_owners: Map<String, String>? = null,
    val original_response_message_id: String? = null,
    val target_user: User? = null,
    val target_message_id: String? = null,
    val ephemerality_reason: Int? = null
)

@Serializable
data class MessageReaction(
    val emoji: Emoji,
    val count: Int,
    val count_details: ReactionCountDetails,
    val me: Boolean,
    val me_burst: Boolean,
    val burst_colors: List<String>? = null,
    val burst_count: Int? = 0
)

@Serializable
data class ReactionCountDetails(
    val burst: Int,
    val normal: Int
)

@Serializable
data class MessageReactionAdd(
    val user_id: String,
    val channel_id: String,
    val message_id: String,
    val guild_id: String? = null,
    val member: Member? = null,
    val emoji: Emoji,
    val burst: Boolean = false,
    val type: Int? = null
)

@Serializable
data class MessageReactionRemove(
    val user_id: String,
    val channel_id: String,
    val message_id: String,
    val guild_id: String? = null,
    val emoji: Emoji,
    val burst: Boolean = false,
    val type: Int? = null
)

@Serializable
data class MessageReactionRemoveAll(
    val channel_id: String,
    val message_id: String,
    val guild_id: String? = null
)

@Serializable
data class MessageReactionRemoveEmoji(
    val channel_id: String,
    val message_id: String,
    val guild_id: String? = null,
    val emoji: Emoji
)

enum class AutocompleteType {
    MENTION, USER, CHANNEL, COMMAND, EMOJI, ROLE
}

@Serializable
data class MessageAcknowledge(
    val channel_id: String,
    val message_id: String,
    val mention_count: Int? = null,
    val manual: Boolean = false
)
