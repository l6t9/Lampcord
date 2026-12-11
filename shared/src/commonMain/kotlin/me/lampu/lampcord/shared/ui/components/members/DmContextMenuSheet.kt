package me.lampu.lampcord.shared.ui.components.members

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.state.ReadStateStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserGuildSettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject

/**
 * Discord's per-DM actions sheet, opened from the DM member-list header.
 * Mirrors the context menu shown by long-pressing a DM in the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DmContextMenuSheet(
    channel: Channel,
    onDismiss: () -> Unit,
    navigationStore: NavigationStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    userStore: UserStore = koinInject(),
    userGuildSettingsStore: UserGuildSettingsStore = koinInject()
) {
    val isGroupDm = channel.type == 3
    val allUsers by userStore.users.collectAsState()
    val recipientId = channel.recipients?.firstOrNull()?.id ?: channel.recipient_ids?.firstOrNull()
    val recipient = recipientId?.let { allUsers[it] } ?: channel.recipients?.firstOrNull()
    val isMuted by remember(channel.id) {
        userGuildSettingsStore.userGuildSettings
            .map { userGuildSettingsStore.isChannelMuted(null, channel.id) }
            .distinctUntilChanged()
    }.collectAsState(initial = userGuildSettingsStore.isChannelMuted(null, channel.id))
    val scope = rememberCoroutineScope()
    val errorColor = MaterialTheme.colorScheme.error

    val name = if (isGroupDm) {
        channel.name?.takeIf { it.isNotBlank() } ?: "Group DM"
    } else {
        recipient?.let { it.global_name ?: it.username } ?: "Direct Message"
    }
    val avatarUrl = if (isGroupDm) {
        channel.icon?.let { CdnUrls.getChannelIconUrl(channel.id, it, 96) }
    } else {
        recipient?.let { CdnUrls.getUserAvatarUrl(it.id, it.avatar, 96) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (avatarUrl != null) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (isGroupDm) "Group conversation" else "Direct message",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            DmSheetAction(
                icon = if (isMuted) Icons.Filled.Notifications() else Icons.AutoMirrored.Filled.VolumeOff(),
                label = if (isMuted) "Unmute" else "Mute"
            ) {
                guildStore.toggleMuteChannel("@me", channel.id)
                onDismiss()
            }
            DmSheetAction(icon = Icons.Filled.Check(), label = "Mark as Read") {
                readStateStore.markChannelRead(channel.id)
                onDismiss()
            }
            DmSheetAction(icon = Icons.Filled.PushPin(), label = "Pinned Messages") {
                navigationStore.isPinsVisible = true
                onDismiss()
            }
            DmSheetAction(
                icon = Icons.Filled.PushPin(),
                label = if (channel.isPinned()) "Unpin DM" else "Pin DM"
            ) {
                navigationStore.setDmPinned(channel.id, !channel.isPinned())
                onDismiss()
            }
            if (!isGroupDm && recipient != null) {
                DmSheetAction(icon = Icons.Filled.AccountCircle(), label = "Profile") {
                    profileStore.showProfile(recipient.id)
                    onDismiss()
                }
            }
            if (settingsStore.userSettings?.developer_mode == true) {
                DmSheetAction(icon = Icons.Filled.Dns(), label = "Copy ID") {
                    setClipboardText(channel.id)
                    onDismiss()
                }
            }
            DmSheetAction(
                icon = Icons.Filled.Close(),
                label = if (isGroupDm) "Leave Group" else "Close DM",
                color = errorColor
            ) {
                navigationStore.closeDm(channel.id)
                onDismiss()
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DmSheetAction(
    icon: ImageVector,
    label: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = color)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
