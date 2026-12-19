package me.lampu.lampcord

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.ChannelApi
import me.lampu.lampcord.shared.api.MessageApi
import me.lampu.lampcord.shared.notifications.MessageNotifier
import me.lampu.lampcord.shared.state.SessionManager
import me.lampu.lampcord.shared.state.TokenStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.utils.Logging
import org.koin.core.context.GlobalContext

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val channelId = intent.getStringExtra(NotificationHelper.EXTRA_CHANNEL_ID) ?: return
        val accountId = intent.getStringExtra(NotificationHelper.EXTRA_ACCOUNT_ID)

        when (intent.action) {
            ACTION_DISMISSED -> NotificationHelper.dismissChannel(context, channelId, accountId)

            ACTION_REPLY -> {
                val results = RemoteInput.getResultsFromIntent(intent)
                val text = results?.getCharSequence(NotificationHelper.KEY_TEXT_REPLY)?.toString()?.trim()
                if (text.isNullOrBlank()) return
                val koin = GlobalContext.get()
                if (!isAuthorizedForActiveAccount(accountId, koin.get(), koin.get())) {
                    Logging.w(TAG, "Refused notification reply for non-active account $accountId")
                    return
                }
                val messageApi = koin.get<MessageApi>()
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val sent = messageApi.sendMessage(channelId, text)
                        if (sent == null) return@launch
                        val currentLastId = NotificationMessageCache.getMeta(channelId, accountId)?.lastMessageId
                        if (currentLastId == null || sent.id > currentLastId) {
                            NotificationMessageCache.updateLastMessageId(channelId, sent.id, accountId)
                        }
                        val self = koin.get<UserStore>().currentUser.value
                        NotificationMessageCache.addMessage(
                            channelId,
                            NotificationMessage(
                                authorName = self?.global_name ?: self?.username ?: "You",
                                authorAvatarUrl = self?.id,
                                text = text,
                                timestamp = System.currentTimeMillis(),
                                isFromSelf = true
                            ),
                            accountId = accountId
                        )
                        (koin.get<MessageNotifier>() as? AndroidMessageNotifier)
                            ?.refreshChannelNotification(channelId, accountId)
                    } catch (e: Exception) {
                        Logging.e(TAG, "Reply from the notification failed", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_MARK_READ -> {
                val messageId = intent.getStringExtra(NotificationHelper.EXTRA_MESSAGE_ID) ?: return
                val koin = GlobalContext.get()
                if (!isAuthorizedForActiveAccount(accountId, koin.get(), koin.get())) {
                    Logging.w(TAG, "Refused mark-as-read for non-active account $accountId")
                    return
                }
                val channelApi = koin.get<ChannelApi>()
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        channelApi.ackMessage(channelId, messageId)
                        (koin.get<MessageNotifier>() as? AndroidMessageNotifier)
                            ?.dismissChannelNotifications(channelId, accountId)
                            ?: NotificationHelper.dismissChannel(context, channelId, accountId)
                    } catch (e: Exception) {
                        Logging.e(TAG, "Mark as read from the notification failed", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun isAuthorizedForActiveAccount(
        targetAccountId: String?,
        sessionManager: SessionManager,
        tokenStore: TokenStore
    ): Boolean {
        val activeAccountId = sessionManager.activeAccountId() ?: return false
        return if (!targetAccountId.isNullOrBlank()) {
            targetAccountId == activeAccountId
        } else {
            // Fail closed if multiple accounts exist and the notification carries no account boundary.
            tokenStore.getAccounts().size <= 1
        }
    }

    companion object {
        private const val TAG = "notifications"
        const val ACTION_REPLY = "me.lampu.lampcord.action.REPLY"
        const val ACTION_MARK_READ = "me.lampu.lampcord.action.MARK_READ"
        const val ACTION_DISMISSED = "me.lampu.lampcord.action.DISMISSED"
    }
}
