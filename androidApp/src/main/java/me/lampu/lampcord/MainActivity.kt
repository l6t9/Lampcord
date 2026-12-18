package me.lampu.lampcord

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.oauth.OAuthAuthorizationHandler
import me.lampu.lampcord.shared.oauth.OAuthRequestSource
import me.lampu.lampcord.shared.state.ChannelNavigator
import me.lampu.lampcord.shared.state.DiscordLinkHandler
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.App
import org.koin.core.context.GlobalContext

open class MainActivity : ComponentActivity() {

    protected open val isBubble: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val requestNotificationsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        requestNotificationsPermissionIfNeeded()

        val koin = GlobalContext.get()
        val navigationStore = koin.get<NavigationStore>()
        val settingsStore = koin.get<SettingsStore>()
        scope.launch {
            snapshotFlow {
                (navigationStore.isConnected || navigationStore.isConnecting) &&
                    settingsStore.notificationsEnabled && settingsStore.backgroundGatewayEnabled
            }.collect { shouldRun ->
                if (shouldRun) {
                    ContextCompat.startForegroundService(
                        this@MainActivity,
                        Intent(this@MainActivity, GatewayKeepAliveService::class.java)
                    )
                } else {
                    stopService(Intent(this@MainActivity, GatewayKeepAliveService::class.java))
                }
            }
        }

        setContent {
            App(onExitApp = ::finish)
        }
        handleNotificationIntent(intent)
        handleDeepLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
        handleDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        GlobalContext.get().get<NavigationStore>().isBubble = isBubble
        me.lampu.lampcord.shared.update.AndroidUpdateInstallManager.setForegroundActivity(this, true)
    }

    override fun onPause() {
        me.lampu.lampcord.shared.update.AndroidUpdateInstallManager.setForegroundActivity(this, false)
        super.onPause()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun requestNotificationsPermissionIfNeeded() {
        if (isBubble) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            if (granted != PackageManager.PERMISSION_GRANTED) {
                requestNotificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val channelId = intent.getStringExtra(NotificationHelper.EXTRA_CHANNEL_ID) ?: return
        val guildId = intent.getStringExtra(NotificationHelper.EXTRA_GUILD_ID)
        intent.removeExtra(NotificationHelper.EXTRA_CHANNEL_ID)
        intent.removeExtra(NotificationHelper.EXTRA_GUILD_ID)

        val navigator = GlobalContext.get().get<ChannelNavigator>()
        navigator.navigateToChannel(channelId, guildId)
    }
    private fun handleDeepLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        val koin = GlobalContext.get()
        if (koin.get<OAuthAuthorizationHandler>()
                .handleIncomingUrl(data.toString(), OAuthRequestSource.ANDROID_DEEPLINK)
        ) {
            intent.data = null
            return
        }
        if (koin.get<DiscordLinkHandler>().open(data.toString())) {
            intent.data = null
        }
    }
}
