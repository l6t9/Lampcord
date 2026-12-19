package me.lampu.lampcord

import android.app.Notification
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.LocusIdCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.notifications.IncomingCallNotifier
import me.lampu.lampcord.shared.notifications.IncomingNotificationData
import me.lampu.lampcord.shared.notifications.MessageNotifier
import me.lampu.lampcord.shared.notifications.NotificationPushType
import me.lampu.lampcord.shared.notifications.isDirectMessageChannel
import me.lampu.lampcord.shared.model.previewText
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.NotificationStore
import me.lampu.lampcord.shared.state.TokenStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.utils.Logging

class AndroidMessageNotifier(
    private val context: Context,
    private val notificationStore: NotificationStore,
    private val userStore: UserStore,
    private val tokenStore: TokenStore,
    private val activeAccountIdProvider: () -> String? = { userStore.currentUser.value?.id },
    private val scope: CoroutineScope
) : MessageNotifier {

    override val isInForeground: Boolean
        get() = AppLifecycleTracker.isInForeground

    private fun resolveActiveAccountId(): String? =
        userStore.currentUser.value?.id ?: activeAccountIdProvider()

    private fun isBackgroundAccount(data: IncomingNotificationData): Boolean {
        val receivingId = data.receivingUserId?.takeIf { it.isNotBlank() } ?: return false
        val activeId = resolveActiveAccountId() ?: return false
        return receivingId != activeId
    }

    private fun allowQuickActions(accountId: String?): Boolean {
        val activeId = resolveActiveAccountId() ?: return false
        return if (!accountId.isNullOrBlank()) {
            accountId == activeId
        } else {
            tokenStore.getAccounts().size <= 1
        }
    }

    override fun showMessageNotification(data: IncomingNotificationData) {
        val backgroundAccount = isBackgroundAccount(data)
        if (backgroundAccount) {
            notificationStore.recordBackgroundNotification(data, previewText(data))
        }

        if (data.pushType == NotificationPushType.CALL_RING) {
            if (!backgroundAccount) {
                IncomingCallNotifier.notifyIncomingCall(context, data.message.channel_id)
                if (AppLifecycleTracker.isInForeground) return
            }
        }

        if (AppLifecycleTracker.isInForeground) {
            if (Settings.shared.showInAppNotifications) notificationStore.show(data)
            // Keep active-account pushes in-app while foregrounded, but still surface
            // background-account pushes in the Android shade so they are not missed.
            if (!backgroundAccount) return
        }
        if (!Settings.shared.notificationsEnabled) return

        scope.launch { postSystemNotification(data) }
    }

    override fun dismissChannelNotifications(channelId: String) {
        dismissChannelNotifications(channelId, accountId = resolveActiveAccountId())
    }

    override fun dismissChannelNotifications(channelId: String, accountId: String?) {
        NotificationHelper.dismissChannel(context, channelId, accountId)
        notificationStore.dismissChannel(channelId, accountId)
    }

    override fun dismissAllNotifications() {
        NotificationHelper.dismissAll(context)
    }

    fun refreshChannelNotification(channelId: String, accountId: String? = null) {
        scope.launch { refreshFromCache(channelId, accountId) }
    }

    private suspend fun postSystemNotification(data: IncomingNotificationData) {
        try {
            postSystemNotificationInternal(data)
        } catch (e: Exception) {
            Logging.e(TAG, "Unable to post a notification for ${data.message.channel_id}", e)
        }
    }

    private suspend fun postSystemNotificationInternal(data: IncomingNotificationData) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        NotificationHelper.ensureMessageChannels(context)

        val channelId = data.message.channel_id
        val accountId = data.receivingUserId
        val backgroundAccount = isBackgroundAccount(data)
        val accountName = data.receivingAccountName
            ?: accountId?.let { tokenStore.findAccount(it)?.displayName }
        if (!NotificationMessageCache.markMessageSeen(data.message.id, accountId)) return
        val avatar = NotificationHelper.loadAvatar(data.authorAvatarUrl)
        val timestamp = parseTimestamp(data.message.timestamp)

        val conversationName = conversationName(data)
        NotificationMessageCache.addMessage(
            channelId,
            NotificationMessage(
                authorName = data.authorDisplayName,
                authorAvatarUrl = data.authorAvatarUrl,
                text = previewText(data),
                timestamp = timestamp,
                isFromSelf = false
            ),
            accountId = accountId
        )
        NotificationMessageCache.setMeta(
            channelId,
            ChannelNotificationMeta(
                channelId = channelId,
                guildId = data.message.guild_id,
                conversationTitle = data.channelLabel,
                conversationName = conversationName,
                isDirectMessage = isDirectMessageChannel(data.channel?.type, data.message.guild_id),
                lastMessageId = data.message.id,
                accountId = accountId,
                accountName = if (backgroundAccount || tokenStore.getAccounts().size > 1) accountName else null
            ),
            accountId = accountId
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !backgroundAccount) {
            NotificationHelper.publishConversationShortcut(
                context, channelId, data.message.guild_id, conversationName, avatar, accountId
            )
        }

        val notification = buildMessagingNotification(data, avatar, timestamp, backgroundAccount)
        try {
            manager.notify(NotificationHelper.notificationIdFor(channelId, accountId), notification)
        } catch (e: SecurityException) {
            Logging.w(TAG, "Not allowed to post a notification for $channelId", e)
            return
        }

        NotificationHelper.updateGroupSummary(context)
    }

    private suspend fun refreshFromCache(channelId: String, accountId: String? = null) {
        try {
            refreshFromCacheInternal(channelId, accountId)
        } catch (e: Exception) {
            Logging.e(TAG, "Unable to refresh the notification for $channelId", e)
        }
    }

    private suspend fun refreshFromCacheInternal(channelId: String, accountId: String? = null) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val meta = NotificationMessageCache.getMeta(channelId, accountId) ?: return
        val messages = NotificationMessageCache.getMessages(channelId, accountId)
        if (messages.isEmpty()) return

        val last = messages.last()
        val avatar = NotificationHelper.loadAvatar(last.authorAvatarUrl)
        val channelForNotice = NotificationHelper.conversationChannelId(
            context, channelId, meta.conversationName, meta.isDirectMessage, accountId
        )

        val quickActions = allowQuickActions(accountId)
        val builder = baseBuilder(context, channelForNotice, meta, messages, avatar)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(NotificationHelper.buildContentIntent(context, channelId, meta.guildId, accountId))
            .setDeleteIntent(NotificationHelper.buildDeleteIntent(context, channelId, accountId))

        if (quickActions) {
            builder
                .addAction(NotificationHelper.buildReplyAction(context, channelId, meta.guildId, accountId))
                .addAction(NotificationHelper.buildMarkReadAction(context, channelId, meta.guildId, meta.lastMessageId, accountId))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && quickActions) {
            val bubbleIcon = avatar?.let(IconCompat::createWithBitmap)
                ?: IconCompat.createWithResource(context, R.drawable.ic_stat_notify)
            builder.setBubbleMetadata(
                NotificationCompat.BubbleMetadata.Builder(
                    NotificationHelper.buildBubbleIntent(context, channelId, meta.guildId, accountId),
                    bubbleIcon
                )
                    .setDesiredHeight(600)
                    .setAutoExpandBubble(false)
                    .setSuppressNotification(false)
                    .build()
            )
            builder.setShortcutId(NotificationHelper.shortcutIdFor(channelId, accountId))
            builder.addPerson(NotificationHelper.buildPerson(last.authorName, avatar, key = last.authorAvatarUrl))
            if (meta.conversationTitle == null) {
                builder.setLocusId(LocusIdCompat(channelId))
            }
        }

        try {
            manager.notify(NotificationHelper.notificationIdFor(channelId, accountId), builder.build())
        } catch (e: SecurityException) {
            Logging.w(TAG, "Not allowed to refresh the notification for $channelId", e)
        }

        NotificationHelper.updateGroupSummary(context)
    }

    private fun previewText(data: IncomingNotificationData): String {
        if (!Settings.shared.showMessagePreview) return context.getString(R.string.notification_preview_hidden)
        val message = data.message
        return when {
            message.previewText.isNotBlank() -> message.previewText
            message.attachments.isNotEmpty() -> context.getString(R.string.notification_preview_attachment)
            message.sticker_items?.isNotEmpty() == true -> context.getString(R.string.notification_preview_sticker)
            message.embeds.isNotEmpty() -> context.getString(R.string.notification_preview_embed)
            else -> context.getString(R.string.notification_preview_message)
        }
    }

    private fun conversationName(data: IncomingNotificationData): String =
        if (data.isDm) data.authorDisplayName else (data.channelLabel ?: data.authorDisplayName)

    private fun buildMessagingNotification(
        data: IncomingNotificationData,
        avatar: android.graphics.Bitmap?,
        timestamp: Long,
        backgroundAccount: Boolean
    ): Notification {
        val channelId = data.message.channel_id
        val accountId = data.receivingUserId
        val meta = NotificationMessageCache.getMeta(channelId, accountId)
        val conversationName = meta?.conversationName ?: conversationName(data)
        val isDirectMessage = meta?.isDirectMessage
            ?: isDirectMessageChannel(data.channel?.type, data.message.guild_id)
        val channelForNotice = if (backgroundAccount) {
            NotificationHelper.ensureMessageChannels(context)
            NotificationHelper.messageChannelId(isDirectMessage)
        } else {
            NotificationHelper.conversationChannelId(
                context, channelId, conversationName, isDirectMessage, accountId
            )
        }

        val messages = NotificationMessageCache.getMessages(channelId, accountId)
        val quickActions = !backgroundAccount && allowQuickActions(accountId)
        val builder = baseBuilder(
            context,
            channelForNotice,
            meta,
            messages,
            avatar,
            sortKey = timestamp
        )
            .setOnlyAlertOnce(messages.size > 1)
            .setContentIntent(NotificationHelper.buildContentIntent(context, channelId, data.message.guild_id, accountId))
            .setDeleteIntent(NotificationHelper.buildDeleteIntent(context, channelId, accountId))

        if (quickActions) {
            builder
                .addAction(NotificationHelper.buildReplyAction(context, channelId, data.message.guild_id, accountId))
                .addAction(NotificationHelper.buildMarkReadAction(context, channelId, data.message.guild_id, data.message.id, accountId))
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && Settings.shared.notificationSound) {
            builder.setDefaults(Notification.DEFAULT_SOUND)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && quickActions) {
            applyBubble(builder, data, avatar, channelId, accountId)
        }

        return builder.build()
    }

    private fun baseBuilder(
        context: Context,
        channelId: String,
        meta: ChannelNotificationMeta?,
        messages: List<NotificationMessage>,
        avatar: android.graphics.Bitmap?,
        sortKey: Long = messages.lastOrNull()?.timestamp ?: System.currentTimeMillis()
    ): NotificationCompat.Builder {
        val selfUser = userStore.currentUser.value
        val selfName = meta?.accountName?.takeIf { it.isNotBlank() }
            ?: selfUser?.global_name
            ?: selfUser?.username
            ?: "You"
        val selfPerson = Person.Builder()
            .setName(selfName)
            .setKey(meta?.accountId ?: "me")
            .build()

        val conversationTitle = meta?.conversationTitle
        val messagingStyle = NotificationCompat.MessagingStyle(selfPerson)
            .setGroupConversation(conversationTitle != null)
        conversationTitle?.let { messagingStyle.conversationTitle = it }

        var previous = 0L
        messages.forEach { msg ->
            val at = if (msg.timestamp <= previous) previous + 1 else msg.timestamp
            previous = at
            val person = if (msg.isFromSelf) selfPerson
            else NotificationHelper.buildPerson(
                msg.authorName,
                if (msg.authorAvatarUrl == messages.last().authorAvatarUrl) avatar else null,
                key = msg.authorAvatarUrl
            )
            messagingStyle.addMessage(msg.text, at, person)
        }

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(context.getColor(R.color.notification_accent))
            .setStyle(messagingStyle)
            .setGroup(NotificationHelper.GROUP_KEY_MESSAGES)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(sortKey)
            .setNumber(messages.size)
            .apply {
                if (avatar != null) setLargeIcon(avatar)
                meta?.accountName?.takeIf { it.isNotBlank() }?.let { setSubText(it) }
            }
    }

    private fun applyBubble(
        builder: NotificationCompat.Builder,
        data: IncomingNotificationData,
        avatar: android.graphics.Bitmap?,
        channelId: String,
        accountId: String?
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        val icon = avatar?.let(IconCompat::createWithBitmap)
            ?: IconCompat.createWithResource(context, R.drawable.ic_stat_notify)
        builder.setBubbleMetadata(
            NotificationCompat.BubbleMetadata.Builder(
                NotificationHelper.buildBubbleIntent(context, channelId, data.message.guild_id, accountId),
                icon
            )
                .setDesiredHeight(600)
                .setAutoExpandBubble(false)
                .setSuppressNotification(false)
                .build()
        )
        builder.setShortcutId(NotificationHelper.shortcutIdFor(channelId, accountId))
        builder.addPerson(
            NotificationHelper.buildPerson(data.authorDisplayName, avatar, key = data.message.author?.id)
        )
        if (data.isDm || data.isMention) {
            builder.setLocusId(LocusIdCompat(channelId))
        }
    }

    private fun parseTimestamp(iso: String): Long {
        return try {
            kotlin.time.Instant.parse(iso).toEpochMilliseconds()
        } catch (e: Exception) {
            System.currentTimeMillis()
        }
    }

    private companion object {
        const val TAG = "notifications"
    }
}
