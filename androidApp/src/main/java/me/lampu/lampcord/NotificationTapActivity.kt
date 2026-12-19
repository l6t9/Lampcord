package me.lampu.lampcord

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import me.lampu.lampcord.shared.state.ChannelNavigator
import me.lampu.lampcord.shared.state.SessionManager
import me.lampu.lampcord.shared.utils.Logging
import org.koin.core.context.GlobalContext

/**
 * Non-exported internal trampoline for notification taps.
 * Because Android prevents other apps from launching non-exported activities directly,
 * only PendingIntents minted by Lampcord itself can trigger an account switch here.
 */
class NotificationTapActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val channelId = intent?.getStringExtra(NotificationHelper.EXTRA_CHANNEL_ID)
        val guildId = intent?.getStringExtra(NotificationHelper.EXTRA_GUILD_ID)
        val accountId = intent?.getStringExtra(NotificationHelper.EXTRA_ACCOUNT_ID)

        runCatching {
            val koin = GlobalContext.get()
            val sessionManager = koin.get<SessionManager>()
            val navigator = koin.get<ChannelNavigator>()

            var canNavigate = true
            if (!accountId.isNullOrBlank()) {
                val activeId = sessionManager.activeAccountId()
                if (activeId != accountId) {
                    canNavigate = sessionManager.switchAccountById(accountId)
                }
            }

            if (canNavigate && !channelId.isNullOrBlank()) {
                navigator.navigateToChannel(channelId, guildId)
            }
        }.onFailure {
            Logging.e(TAG, "Failed to handle notification tap", it)
        }

        val launchMain = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(launchMain)
        finish()
    }

    private companion object {
        const val TAG = "notifications"
    }
}
