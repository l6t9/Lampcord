package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.guilds.GuildChannelList
import me.lampu.lampcord.shared.ui.components.guilds.GuildRail
import me.lampu.lampcord.shared.ui.components.guilds.JoinServerDialog
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.theme.RequiemColors
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject

@Composable
fun Sidebar(
    navigationStore: NavigationStore = koinInject(),
    voiceStore: VoiceStore = koinInject(),
    userStore: UserStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    modifier: Modifier = Modifier,
    showAccountPanel: Boolean = getPlatformName() != "android" && getPlatformName() != "ios"
) {

    val isDesktop = getPlatformName() != "android" && getPlatformName() != "ios"
    var showJoinDialog by remember { mutableStateOf(false) }
    var showFabActions by remember { mutableStateOf(true) }
    val fabNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    when {
                        available.y < -1f -> showFabActions = false
                        available.y > 1f -> showFabActions = true
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Overscrolling upwards means the list is at the top again.
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    showFabActions = true
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(navigationStore.selectedGuild?.id, navigationStore.isFavoritesSelected) {
        showFabActions = true
    }
    val guildStore: GuildStore = koinInject()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current

    if (showJoinDialog) {
        JoinServerDialog(
            onDismiss = { showJoinDialog = false },
            onJoined = { joined ->
                guildStore.joinCompleted(joined)
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                showJoinDialog = false
            }
        )
    }

    Column(
        modifier = modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.Top
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.Start
        ) {
            Surface(
                modifier = Modifier.fillMaxHeight().width(72.dp),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp
            ) {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    GuildRail(
                        onAddServer = { showJoinDialog = true },
                        onDiscover = { uriHandler.openUri("https://discord.com/guild-discovery") }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    shape = if (isDesktop) RoundedCornerShape(16.dp) else RoundedCornerShape(topStart = 24.dp),
                    color = if (isSystemInDarkTheme()) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    tonalElevation = 0.dp
                ) {
                    Box(Modifier.fillMaxSize().nestedScroll(fabNestedScroll)) {
                        when {
                            navigationStore.isFavoritesSelected && me.lampu.lampcord.shared.settings.Settings.shared.favoritesServerEnabled -> {
                                FavoritesChannelList()
                            }
                            navigationStore.selectedGuild != null -> {
                                GuildChannelList()
                            }
                            else -> {
                                DMList()
                            }
                        }

                        // Metrolist-style floating actions: a small secondary FAB
                        // above the main one, bottom-end of the channel list.
                        val fabBottom = when {
                            showAccountPanel -> 16.dp
                            settingsStore.useYouBar -> 88.dp
                            // M3E navigation bar is 80dp tall plus the nav inset
                            // (added by navigationBarsPadding below).
                            else -> 96.dp
                        }
                        val isMobilePlatform = getPlatformName() == "android" || getPlatformName() == "ios"
                        val showGuildActions = isMobilePlatform && (
                            navigationStore.selectedGuild != null || navigationStore.isFavoritesSelected
                        )
                        ChannelListFabActions(
                            visible = showFabActions && showGuildActions,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 16.dp, bottom = fabBottom),
                            onDiscover = {
                                uriHandler.openUri("https://discord.com/guild-discovery")
                            },
                            onAddServer = { showJoinDialog = true }
                        )
                    }
                }
            }
        }

        if (showAccountPanel) {
            Column(modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = voiceStore.activeChannel != null,
                    enter = androidx.compose.animation.expandVertically(expandFrom = androidx.compose.ui.Alignment.Top) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically(shrinkTowards = androidx.compose.ui.Alignment.Top) + androidx.compose.animation.fadeOut()
                ) {
                    SidebarVoicePanel(voiceStore, userStore)
                }
                AccountPanel(joinedAbove = voiceStore.activeChannel != null)
            }
        }
    }
}

@Composable
fun SidebarVoicePanel(
    voiceStore: VoiceStore,
    userStore: UserStore
) {
    val activeChannel = voiceStore.activeChannel ?: return
    val guildStore: GuildStore = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val guilds by guildStore.guilds.collectAsState()
    val guild = remember(activeChannel.guild_id, guilds) {
        guilds.find { it.id == activeChannel.guild_id }
    }
    val connected = voiceStore.isVoiceConnected
    val name = if (guild != null) "${activeChannel.name ?: "Voice"} / ${guild.name}" else voiceChannelName(activeChannel, userStore)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (connected) "Voice Connected" else "Connecting",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (connected) Color(0xFF6DD58C) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "$name · ${voiceStatusText(voiceStore)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    onClick = { voiceStore.disconnectFromVoice() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.CallEnd(), "Disconnect", modifier = Modifier.size(20.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Sending camera and screen video is not implemented yet; only receiving is.
                VoicePanelButton(Icons.Filled.Videocam(), "Turn on camera", position = GroupPosition.First, enabled = false) {}
                VoicePanelButton(Icons.Filled.ScreenShare(), "Share your screen", position = GroupPosition.Middle, enabled = false) {}
                VoicePanelButton(
                    Icons.Filled.GraphicEq(),
                    if (settingsStore.noiseCancellation) "Turn off noise suppression" else "Turn on noise suppression",
                    position = GroupPosition.Last,
                    checked = settingsStore.noiseCancellation
                ) { settingsStore.noiseCancellation = !settingsStore.noiseCancellation }
            }
        }
    }
}

private enum class GroupPosition { First, Middle, Last }

@Composable
private fun RowScope.VoicePanelButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    position: GroupPosition,
    enabled: Boolean = true,
    checked: Boolean = false,
    onClick: () -> Unit
) {
    val outer = 18.dp
    val inner = if (checked) outer else 8.dp
    val shape = when (position) {
        GroupPosition.First -> RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
        GroupPosition.Middle -> RoundedCornerShape(inner)
        GroupPosition.Last -> RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f).height(36.dp),
        shape = shape,
        color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription,
                modifier = Modifier.size(18.dp),
                tint = if (enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.38f)
            )
        }
    }
}

@Composable
private fun ChannelListFabActions(
    visible: Boolean,
    modifier: Modifier = Modifier,
    onDiscover: () -> Unit,
    onAddServer: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            SmallFloatingActionButton(
                onClick = onDiscover,
                shape = RoundedCornerShape(8.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                me.lampu.lampcord.shared.ui.icons.PackIcon(
                    assetName = "CompassIcon",
                    fallback = me.lampu.lampcord.shared.ui.icons.IconsDiscord.Compass(),
                    contentDescription = "Discover",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            FloatingActionButton(
                onClick = onAddServer,
                shape = RoundedCornerShape(12.dp)
            ) {
                me.lampu.lampcord.shared.ui.icons.PackIcon(
                    assetName = "PlusLargeIcon",
                    fallback = Icons.Rounded.Add(),
                    contentDescription = "Add a Server",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
