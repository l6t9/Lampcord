package me.lampu.lampcord.shared.ui

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.dismiss
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.baseplates.*
import me.lampu.lampcord.shared.ui.components.*
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject

@Composable
fun MainScreen(
    navigationStore: NavigationStore = koinInject(),
    messageStore: MessageStore = koinInject(),
    errorStore: AppErrorStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    voiceStore: VoiceStore = koinInject(),
    userStore: UserStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    tokenStore: TokenStore = koinInject(),
    sessionManager: SessionManager = koinInject(),
    onExitApp: () -> Unit = {}
) {
    val currentUser by userStore.currentUser.collectAsState()
    val guilds by guildStore.guilds.collectAsState()

    var showOnboarding by remember {
        mutableStateOf(
            if (Settings.shared.onboardingCompleted) {
                false
            } else if (sessionManager.hasActiveSession() || tokenStore.hasAccounts()) {
                // Existing user/install migration: don't show onboarding
                Settings.shared.onboardingCompleted = true
                false
            } else {
                true
            }
        )
    }

    if (showOnboarding) {
        OnboardingScreen(
            onCompleted = { showOnboarding = false }
        )
        return
    }

    CompositionLocalProvider(
        LocalCurrentUser provides currentUser,
        LocalGuilds provides guilds
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val reduceMotion = Settings.shared.reduceMotion

        val loadingMessage = remember(navigationStore.isConnecting, messageStore.loadingMessages.size) {
            if (navigationStore.isConnecting) {
                if (messageStore.loadingMessages.isNotEmpty()) {
                    messageStore.loadingMessages.random()
                } else "Connecting to Discord..."
            } else ""
        }

        // Desktop layouts show the call in the sidebar instead
        val hasVoiceBar = voiceStore.activeChannel != null &&
            !me.lampu.lampcord.shared.ui.baseplates.usesDesktopBaseplate(maxWidth)
        Column(Modifier.fillMaxSize().then(if (hasVoiceBar) Modifier.statusBarsPadding() else Modifier)) {
            if (hasVoiceBar) VoiceConnectionPanel(voiceStore)
            if (navigationStore.isConnected && navigationStore.isConnecting) {
                Column(Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = loadingMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
            AnimatedContent(
                modifier = Modifier.weight(1f),
                targetState = navigationStore.isConnected to navigationStore.isConnecting,
                transitionSpec = {
                    if (reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(300)).togetherWith(fadeOut(tween(300)))
                    }
                },
                label = "MainScreenContentTransition"
            ) { (isConnected, isConnecting) ->
                when {
                    isConnected -> {
                        MainAdaptiveScaffold(
                            navigationStore = navigationStore,
                            profileStore = profileStore,
                            userStore = userStore,
                            voiceStore = voiceStore,
                            onExitApp = onExitApp
                        )
                    }
                    isConnecting || sessionManager.hasActiveSession() -> {
                        Box(
                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ContainedLoadingIndicator(modifier = Modifier.size(48.dp))
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = loadingMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    else -> {
                        LoginScreen(
                            onLoginSuccess = {  }
                        )
                    }
                }
            }
        }
        if (navigationStore.isConnected) VoiceCallDialogs()

        if (navigationStore.isConnected) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                InAppNotificationHost()
            }
        }

        val errors = errorStore.errors
        if (errors.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(8.dp),
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(errors.first().message, modifier = Modifier.weight(1f))
                        TextButton(onClick = { errorStore.clear() }) {
                            Text(stringResource(Res.string.dismiss))
                        }
                    }
                }
            }
        }

        if (navigationStore.isQuickSwitcherVisible) {
            QuickSwitcher(
                onDismiss = { navigationStore.isQuickSwitcherVisible = false }
            )
        }

        navigationStore.forwardingMessage?.let { message ->
            ForwardDialog(
                message = message,
                onDismiss = { navigationStore.forwardingMessage = null }
            )
        }
    }
    }
}
