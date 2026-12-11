package me.lampu.lampcord.shared.ui.components

import me.lampu.lampcord.shared.settings.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.state.DmCategoriesStore
import me.lampu.lampcord.shared.ui.LocalCurrentUser
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.setClipboardText
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.handCursor

@Composable
fun DMItem(
    channel: Channel,
    dmCategoryId: String? = null,
    navigationStore: NavigationStore = koinInject(),
    userStore: UserStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    userGuildSettingsStore: UserGuildSettingsStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    dmCategoriesStore: DmCategoriesStore = koinInject()
) {
    val isSelected = navigationStore.selectedChannel?.id == channel.id
    val readState by remember(channel.id) {
        readStateStore.readStates.map { it[channel.id] }.distinctUntilChanged()
    }.collectAsState(initial = readStateStore.readStates.value[channel.id])
    val unread by remember(channel, readState) {
        androidx.compose.runtime.derivedStateOf { readStateStore.isUnread(channel) }
    }
    
    val isGroupDm = channel.type == 3
    val currentUser = LocalCurrentUser.current

    val recipients by remember(channel.recipients, channel.recipient_ids, currentUser) {
        derivedStateOf {
            val fallback = channel.recipients?.associateBy { it.id }.orEmpty()
            val ids = channel.recipients?.map { it.id }.orEmpty()
                .ifEmpty { channel.recipient_ids.orEmpty() }
            val list = ids.mapNotNull { id -> userStore.userState(id).value ?: fallback[id] }
            val otherUsers = if (currentUser != null) list.filter { it.id != currentUser.id } else list
            if (otherUsers.isNotEmpty()) otherUsers else list
        }
    }

    val recipient = recipients.firstOrNull()

    val avatarUrl = remember(channel, isGroupDm, recipient) {
        if (isGroupDm) {
            channel.icon?.let { CdnUrls.getChannelIconUrl(channel.id, it, 64) }
        } else {
            recipient?.let { CdnUrls.getUserAvatarUrl(it.id, it.avatar, 64) }
        }
    }

    val name = remember(channel, isGroupDm, recipients, recipient) {
        if (isGroupDm) {
            if (!channel.name.isNullOrBlank()) {
                channel.name
            } else {
                recipients.mapNotNull { it.global_name ?: it.username }
                    .joinToString(", ")
                    .ifEmpty { "Unnamed Group DM" }
            }
        } else {
            recipient?.let { it.global_name ?: it.username } ?: "Unnamed DM"
        }
    }

    val userSettings = settingsStore.userSettings
    val status = if (!isGroupDm) {
        recipient?.let { presenceStore.getUserStatus(it.id, currentUser?.id, userSettings?.status) } ?: "offline"
    } else null

    var isHovered by remember { mutableStateOf(false) }

    val isMuted by remember(channel.id) {
        userGuildSettingsStore.userGuildSettings
            .map { userGuildSettingsStore.isChannelMuted(null, channel.id) }
            .distinctUntilChanged()
    }.collectAsState(initial = userGuildSettingsStore.isChannelMuted(null, channel.id))

    val scope = rememberCoroutineScope()

    val mentionCount = remember(channel.id, readState) { readStateStore.getMentionCount(channel.id) }

    val errorColor = MaterialTheme.colorScheme.error
    val contextMenuItems = remember(channel, isGroupDm, userSettings, isMuted, recipient, errorColor, dmCategoryId, dmCategoriesStore.categories.toList()) {
        val items = mutableListOf<ContextMenuItem>()
        items.add(ContextMenuItem(if (isMuted) "Unmute" else "Mute", { if (isMuted) Icons.Filled.Notifications() else Icons.AutoMirrored.Filled.VolumeOff() }, onClick = {
            guildStore.toggleMuteChannel("@me", channel.id)
        }, group = "Primary"))
        items.add(ContextMenuItem("Mark as Read", { Icons.Filled.Check() }, onClick = {
            readStateStore.markChannelRead(channel.id)
        }, group = "Primary"))
        items.add(ContextMenuItem("Pinned Messages", { Icons.Filled.PushPin() }, onClick = {
            navigationStore.isPinsVisible = true
        }, group = "Primary"))
        items.add(
            ContextMenuItem(
                if (channel.isPinned()) "Unpin DM" else "Pin DM",
                { Icons.Filled.PushPin() },
                onClick = { navigationStore.setDmPinned(channel.id, !channel.isPinned()) },
                group = "Primary"
            )
        )
        if (!isGroupDm && recipient != null) {
            items.add(ContextMenuItem("Profile", { Icons.Filled.AccountCircle() }, onClick = { profileStore.showProfile(recipient.id) }, group = "Primary"))
        }
        if (dmCategoryId != null) {
            items.add(ContextMenuItem("Remove from category", { Icons.Filled.Folder() }, onClick = {
                dmCategoriesStore.removeChannelFromCategory(dmCategoryId, channel.id)
            }, group = "Category"))
        }
        dmCategoriesStore.categories.filter { it.id != dmCategoryId }.forEach { category ->
            items.add(ContextMenuItem("Move to ${category.name}", { Icons.Filled.Folder() }, onClick = {
                dmCategoriesStore.addChannelToCategory(category.id, channel.id)
            }, group = "Category"))
        }
        items.add(ContextMenuItem("New category", { Icons.Filled.Add() }, onClick = {
            val base = channel.name?.takeIf { it.isNotBlank() } ?: recipient?.global_name ?: recipient?.username ?: "DM Category"
            dmCategoriesStore.addCategory(base, channel.id)
        }, group = "Category"))
        items.add(ContextMenuItem(if (isGroupDm) "Leave Group" else "Close DM", { Icons.Filled.Close() }, onClick = {
            navigationStore.closeDm(channel.id)
        }, color = errorColor, group = "Destructive"))

        if (userSettings?.developer_mode == true) {
            items.add(ContextMenuItem("Copy ID", { Icons.Filled.Dns() }, onClick = { setClipboardText(channel.id) }, group = "Developer"))
        }

        items
    }
    
    val nameplate = if (Settings.shared.showNameplates) recipient?.collectibles?.nameplate else null

    val itemHeight = when (settingsStore.messageSpacingMode) {
        me.lampu.lampcord.shared.settings.MessageSpacingMode.COMPACT -> 44.dp
        me.lampu.lampcord.shared.settings.MessageSpacingMode.DEFAULT -> 53.dp
        me.lampu.lampcord.shared.settings.MessageSpacingMode.SPACIOUS -> 60.dp
    }

    val haptic = LocalHapticFeedback.current

    ContextMenu(items = contextMenuItems) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .padding(horizontal = 8.dp)
                .handCursor()

                .alpha(if (isMuted && !isSelected) 0.5f else 1f)
                .then(
                    if (getPlatformName() != "android" && getPlatformName() != "ios") {
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    when (event.type) {
                                        PointerEventType.Enter -> isHovered = true
                                        PointerEventType.Exit -> isHovered = false
                                    }
                                }
                            }
                        }
                    } else Modifier
                ),
            onClick = {
                navigationStore.selectChannel(channel, explicitlySelected = true)
            },
            color = when {
                isSelected -> MaterialTheme.colorScheme.secondaryContainer
                isHovered -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                else -> Color.Transparent
            },
            shape = RoundedCornerShape(50)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (nameplate != null && (isHovered || isSelected)) {
                    val decoUrl = "https://cdn.discordapp.com/assets/collectibles/${nameplate.asset}img.png?passthrough=true"
                    AsyncImage(
                        model = decoUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alpha = 0.4f,
                        allowAnimation = isHovered
                    )
                }

                val showUnread = unread && !isSelected
                val showUnreadDot = unread && !isSelected && mentionCount == 0 && !isMuted
                if (showUnreadDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (-4).dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface)
                    )
                }
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp).fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val nameColor = when {
                        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                        showUnread -> MaterialTheme.colorScheme.onSurface
                        isHovered -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(modifier = Modifier.size(32.dp)) {
                        if (isGroupDm) {
                            if (avatarUrl != null) {
                                AvatarWithDecoration(
                                    avatarUrl = avatarUrl,
                                    decorationData = null,
                                    size = 32.dp,
                                    status = null,
                                    isHovered = isHovered
                                )
                            } else {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups(),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            AvatarWithDecoration(
                                avatarUrl = avatarUrl,
                                decorationData = if (Settings.shared.showAvatarDecorations) recipient?.avatar_decoration_data ?: recipient?.collectibles?.avatar_decoration else null,
                                size = 32.dp,
                                status = status,
                                isHovered = isHovered
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    val showUnread = unread && !isSelected
                    UsernameView(
                        name = name,
                        style = if (!isGroupDm && Settings.shared.showDisplayNameStyles) recipient?.display_name_styles else null,
                        baseStyle = if (showUnread) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = nameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        ignoreEffects = !isHovered,
                        ignoreColors = !isHovered,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!isGroupDm) {
                        recipient?.primary_guild?.let {
                            Spacer(Modifier.width(4.dp))
                            ClanTagView(it, modifier = Modifier.weight(1f, fill = false))
                        }
                        recipient?.let { 
                            UserTagView(it, modifier = Modifier.padding(start = 4.dp)) 
                        }
                    }

                    if (channel.isPinned()) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.PushPin(),
                            contentDescription = "Pinned",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (mentionCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = CircleShape,
                            modifier = Modifier.height(16.dp).widthIn(min = 16.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = if (mentionCount > 99) "99+" else mentionCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onError,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
