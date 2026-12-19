package me.lampu.lampcord.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.notifications.IncomingNotificationData

class NotificationStore(
    private val scope: CoroutineScope
) {
    data class InAppNotification(
        val id: String,
        val data: IncomingNotificationData
    )

    data class BackgroundAccountUnread(
        val accountId: String,
        val count: Int,
        val latestAuthor: String,
        val latestPreview: String,
        val latestChannelId: String,
        val latestGuildId: String?,
        val unreadChannelIds: Set<String> = emptySet()
    )

    private val _toasts = MutableStateFlow<List<InAppNotification>>(emptyList())
    val toasts: StateFlow<List<InAppNotification>> = _toasts.asStateFlow()

    private val _backgroundUnreads = MutableStateFlow<Map<String, BackgroundAccountUnread>>(emptyMap())
    val backgroundUnreads: StateFlow<Map<String, BackgroundAccountUnread>> = _backgroundUnreads.asStateFlow()

    private val dismissJobs = mutableMapOf<String, Job>()
    private val seenBackgroundMessageIds = LinkedHashSet<String>()

    fun show(data: IncomingNotificationData) {
        val id = toastKey(data)
        // Push payloads have no timestamp; a late push must not replace a richer gateway notification.
        val existing = _toasts.value.firstOrNull { it.id == id }
        if (existing != null && existing.data.message.timestamp.isNotBlank() && data.message.timestamp.isBlank()) return
        _toasts.update { current ->
            current.filterNot { it.id == id } + InAppNotification(id, data)
        }
        dismissJobs[id]?.cancel()
        dismissJobs[id] = scope.launch {
            delay(5000)
            dismiss(id)
        }
    }

    fun recordBackgroundNotification(data: IncomingNotificationData, preview: String) {
        val accountId = data.receivingUserId?.takeIf { it.isNotBlank() } ?: return
        val seenKey = "$accountId:${data.message.id}"
        if (!seenBackgroundMessageIds.add(seenKey)) return
        if (seenBackgroundMessageIds.size > MAX_SEEN_BACKGROUND_MESSAGES) {
            seenBackgroundMessageIds.remove(seenBackgroundMessageIds.first())
        }

        _backgroundUnreads.update { current ->
            val prev = current[accountId]
            val updated = BackgroundAccountUnread(
                accountId = accountId,
                count = (prev?.count ?: 0) + 1,
                latestAuthor = data.authorDisplayName,
                latestPreview = preview,
                latestChannelId = data.message.channel_id,
                latestGuildId = data.message.guild_id,
                unreadChannelIds = (prev?.unreadChannelIds ?: emptySet()) + data.message.channel_id
            )
            current + (accountId to updated)
        }
    }

    fun clearBackgroundAccount(accountId: String) {
        if (accountId.isBlank()) return
        _backgroundUnreads.update { current ->
            if (accountId in current) current - accountId else current
        }
        _toasts.update { current ->
            current.filterNot { it.data.receivingUserId == accountId }
        }
    }

    fun dismissBackgroundChannel(accountId: String, channelId: String) {
        if (accountId.isBlank() || channelId.isBlank()) return
        _backgroundUnreads.update { current ->
            val existing = current[accountId] ?: return@update current
            val remaining = existing.unreadChannelIds - channelId
            if (remaining.isEmpty()) {
                current - accountId
            } else {
                current + (accountId to existing.copy(unreadChannelIds = remaining))
            }
        }
    }

    fun clearAllBackgroundAccounts() {
        _backgroundUnreads.value = emptyMap()
        seenBackgroundMessageIds.clear()
    }

    fun dismiss(id: String) {
        dismissJobs.remove(id)?.cancel()
        _toasts.update { current -> current.filterNot { it.id == id } }
    }

    fun dismissChannel(channelId: String, accountId: String? = null) {
        _toasts.update { current ->
            current.filterNot { toast ->
                toast.data.message.channel_id == channelId &&
                    (accountId == null || toast.data.receivingUserId == null || toast.data.receivingUserId == accountId)
            }
        }
        if (!accountId.isNullOrBlank()) {
            dismissBackgroundChannel(accountId, channelId)
        }
    }

    fun dismissAll() {
        dismissJobs.keys.toList().forEach(::dismiss)
    }

    private fun toastKey(data: IncomingNotificationData): String =
        data.receivingUserId?.takeIf { it.isNotBlank() }?.let { "$it:${data.message.id}" } ?: data.message.id

    private companion object {
        const val MAX_SEEN_BACKGROUND_MESSAGES = 128
    }
}
