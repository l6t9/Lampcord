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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.guilds.AddServerPage
import me.lampu.lampcord.shared.ui.components.guilds.GuildChannelList
import me.lampu.lampcord.shared.ui.components.guilds.GuildFolderColumn
import me.lampu.lampcord.shared.ui.components.guilds.GuildRail
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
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
    // On mobile the guild list can move into a horizontal floating bar above
    // the bottom navigation bar (Navigation settings); when it does, the
    // vertical rail disappears and the channel list takes the full width.
    val showVerticalRail = isDesktop || !settingsStore.horizontalGuildBar
    var showAddServer by remember { mutableStateOf(false) }
    val guildStore: GuildStore = koinInject()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Box(
        modifier = modifier.fillMaxHeight()
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Start
        ) {
            if (showVerticalRail) {
                Surface(
                    modifier = Modifier.fillMaxHeight().width(72.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp
                ) {
                    Box(Modifier.fillMaxSize().statusBarsPadding()) {
                        GuildRail(
                            onAddServer = { showAddServer = true }
                        )
                    }
                }

                // BetterFolders-style: every open folder gets its own column
                // beside the server rail instead of expanding inside it.
                if (settingsStore.guildFolderColumns) {
                    val folders = settingsStore.userSettings?.guild_folders ?: emptyList()
                    val openKeys = me.lampu.lampcord.shared.settings.Settings.shared.openGuildFolders
                        .split(';').filter { it.isNotEmpty() }.toSet()
                    folders.forEach { folder ->
                        val key = folder.id?.jsonPrimitive?.contentOrNull
                            ?: folder.guild_ids.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString("|")
                        if (key in openKeys) {
                            GuildFolderColumn(folder = folder)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    shape = when {
                        isDesktop -> RoundedCornerShape(16.dp)
                        settingsStore.horizontalGuildBar -> RoundedCornerShape(0.dp)
                        else -> RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                    },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp
                ) {
                    Box(Modifier.fillMaxSize()) {
                        when {
                            showAddServer -> {
                                AddServerPage(
                                    onBack = { showAddServer = false },
                                    onJoined = { joined ->
                                        guildStore.joinCompleted(joined)
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        showAddServer = false
                                    }
                                )
                            }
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

                    }
                }
            }
        }

        if (showAccountPanel) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                            1f to MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = voiceStore.activeChannel != null,
                    enter = androidx.compose.animation.expandVertically(expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut()
                ) {
                    SidebarVoicePanel(voiceStore, userStore)
                }
                AccountPanel(
                    joinedAbove = voiceStore.activeChannel != null,
                    floating = true
                )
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
