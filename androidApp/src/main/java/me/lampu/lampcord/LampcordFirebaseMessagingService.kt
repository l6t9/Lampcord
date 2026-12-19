package me.lampu.lampcord

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import me.lampu.lampcord.shared.notifications.IncomingCallNotifier
import me.lampu.lampcord.shared.notifications.MessageNotifier
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.SessionManager
import me.lampu.lampcord.shared.state.TokenStore
import me.lampu.lampcord.shared.utils.Logging
import org.koin.core.context.GlobalContext

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class LampcordFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        runCatching { GlobalContext.get().get<SessionManager>().onPushTokenRefreshed(token) }
            .onFailure { Logging.e(TAG, "Unable to register a new push token", it) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val koin = runCatching { GlobalContext.get() }.getOrNull() ?: return
        val sessionManager = runCatching { koin.get<SessionManager>() }.getOrNull() ?: return
        val tokenStore = runCatching { koin.get<TokenStore>() }.getOrNull() ?: return
        if (!sessionManager.hasActiveSession() && !tokenStore.hasAccounts()) return

        if (message.data.isCallRingEnd()) {
            IncomingCallNotifier.notifyIncomingCall(this, null)
        }
        val notifier = runCatching { koin.get<MessageNotifier>() }
            .onFailure { Logging.e(TAG, "Push received before the app finished starting", it) }
            .getOrNull() ?: return

        val ackAccountId = message.data.ackReceivingUserId()
        message.data.ackChannelIds().forEach { channelId ->
            runCatching { notifier.dismissChannelNotifications(channelId, ackAccountId) }
                .onFailure { Logging.e(TAG, "Unable to dismiss acked channel $channelId", it) }
        }

        val parsed = message.data.toIncomingNotificationData()
        if (parsed == null) {
            Logging.d(TAG, "Ignored push payload type=${message.data["type"]} keys=${message.data.keys.sorted()}")
            return
        }
        val activeAccountId = sessionManager.activeAccountId()
        val receivingUserId = parsed.receivingUserId
        Logging.d(
            TAG,
            "Push received type=${parsed.pushType} hasReceivingUser=${!receivingUserId.isNullOrBlank()} " +
                "matchesActive=${receivingUserId == activeAccountId}"
        )
        val data = if (!receivingUserId.isNullOrBlank()) {
            val summary = tokenStore.findAccount(receivingUserId)
            val isBackgroundAccount = activeAccountId != null && receivingUserId != activeAccountId
            if (isBackgroundAccount) {
                if (!Settings.shared.backgroundAccountNotifications) return
                if (summary == null) {
                    Logging.w(TAG, "Dropped push for unknown account $receivingUserId")
                    return
                }
            } else if (activeAccountId == null && summary == null) {
                return
            }
            parsed.copy(receivingAccountName = summary?.displayName)
        } else {
            if (!sessionManager.hasActiveSession()) return
            parsed
        }

        runCatching { notifier.showMessageNotification(data) }
            .onFailure { Logging.e(TAG, "Unable to show a notification for ${data.message.channel_id}", it) }
    }

    private companion object {
        const val TAG = "push"
    }
}
