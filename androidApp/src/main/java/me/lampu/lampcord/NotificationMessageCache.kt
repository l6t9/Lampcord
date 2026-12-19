package me.lampu.lampcord

import android.graphics.Bitmap
import android.util.LruCache

data class NotificationMessage(
    val authorName: String,
    val authorAvatarUrl: String?,
    val text: String,
    val timestamp: Long,
    val isFromSelf: Boolean
)

data class ChannelNotificationMeta(
    val channelId: String,
    val guildId: String?,
    val conversationTitle: String?,
    val conversationName: String,
    val isDirectMessage: Boolean,
    val lastMessageId: String,
    val accountId: String? = null,
    val accountName: String? = null
)

object NotificationMessageCache {
    private const val MAX_MESSAGES_PER_CHANNEL = 12
    private const val MAX_SEEN_MESSAGES = 100
    private const val MAX_CHANNELS = 100

    // Access order so the least recently used channel is evicted first.
    private val messagesByKey =
        object : LinkedHashMap<String, MutableList<NotificationMessage>>(16, 0.75f, true) {}
    private val seenMessageIds = LinkedHashSet<String>()
    private val metaByKey = mutableMapOf<String, ChannelNotificationMeta>()
    private val avatarCache = LruCache<String, Bitmap>(24)

    fun keyFor(channelId: String, accountId: String? = null): String =
        if (accountId.isNullOrBlank()) channelId else "$accountId:$channelId"

    @Synchronized
    fun markMessageSeen(messageId: String, accountId: String? = null): Boolean {
        val seenKey = if (accountId.isNullOrBlank()) messageId else "$accountId:$messageId"
        if (!seenMessageIds.add(seenKey)) return false
        if (seenMessageIds.size > MAX_SEEN_MESSAGES) seenMessageIds.remove(seenMessageIds.first())
        return true
    }

    @Synchronized
    fun addMessage(channelId: String, message: NotificationMessage, accountId: String? = null) {
        val key = keyFor(channelId, accountId)
        val isNewChannel = !messagesByKey.containsKey(key)
        val list = messagesByKey.getOrPut(key) { mutableListOf() }
        list.add(message)
        while (list.size > MAX_MESSAGES_PER_CHANNEL) list.removeAt(0)
        if (isNewChannel && messagesByKey.size > MAX_CHANNELS) {
            val oldest = messagesByKey.keys.first()
            messagesByKey.remove(oldest)
            metaByKey.remove(oldest)
        }
    }

    @Synchronized
    fun setMeta(channelId: String, meta: ChannelNotificationMeta, accountId: String? = meta.accountId) {
        metaByKey[keyFor(channelId, accountId)] = meta
    }

    @Synchronized
    fun updateLastMessageId(channelId: String, messageId: String, accountId: String? = null) {
        val key = keyFor(channelId, accountId)
        metaByKey[key]?.let { metaByKey[key] = it.copy(lastMessageId = messageId) }
    }

    @Synchronized
    fun getMeta(channelId: String, accountId: String? = null): ChannelNotificationMeta? =
        metaByKey[keyFor(channelId, accountId)]

    @Synchronized
    fun getMetaByKey(key: String): ChannelNotificationMeta? = metaByKey[key]

    @Synchronized
    fun getMessages(channelId: String, accountId: String? = null): List<NotificationMessage> =
        messagesByKey[keyFor(channelId, accountId)]?.toList() ?: emptyList()

    @Synchronized
    fun getMessagesByKey(key: String): List<NotificationMessage> =
        messagesByKey[key]?.toList() ?: emptyList()

    @Synchronized
    fun clearChannel(channelId: String, accountId: String? = null) {
        val key = keyFor(channelId, accountId)
        messagesByKey.remove(key)
        metaByKey.remove(key)
    }

    @Synchronized
    fun activeKeysForChannel(channelId: String, accountId: String? = null): List<Pair<String, String?>> {
        if (!accountId.isNullOrBlank()) {
            val key = keyFor(channelId, accountId)
            return if (messagesByKey.containsKey(key) || metaByKey.containsKey(key)) {
                listOf(channelId to accountId)
            } else {
                emptyList()
            }
        }
        return metaByKey.values
            .filter { it.channelId == channelId }
            .map { it.channelId to it.accountId }
            .ifEmpty { listOf(channelId to null) }
    }

    @Synchronized
    fun activeKeys(): Set<String> = messagesByKey.keys.toSet()

    @Synchronized
    fun clearAll() {
        messagesByKey.clear()
        metaByKey.clear()
    }

    fun cacheAvatar(url: String, bitmap: Bitmap) {
        avatarCache.put(url, bitmap)
    }

    fun getCachedAvatar(url: String?): Bitmap? {
        if (url == null) return null
        return avatarCache.get(url)
    }
}
