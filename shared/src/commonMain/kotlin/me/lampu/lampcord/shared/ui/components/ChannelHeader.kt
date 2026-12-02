package me.lampu.lampcord.shared.ui.components

import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.api.CdnUrls
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.PresenceStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.ui.theme.RequiemColors
import me.lampu.lampcord.shared.utils.CleanUtils
import me.lampu.lampcord.shared.utils.PermissionHelper
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChannelHeader(
    channel: Channel?,
    navigationStore: NavigationStore = koinInject(),
    userStore: UserStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    voiceStore: VoiceStore = koinInject(),
    isCompactMemberList: Boolean = false,
    onNavigationClick: (() -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null,
    showMemberListToggle: Boolean = false,
    isMemberListVisible: Boolean = false,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    val currentUser by userStore.currentUser.collectAsState()
    val allUsers by userStore.users.collectAsState()
    val isChannelsAndRoles = navigationStore.isChannelsAndRolesVisible
    val platform = me.lampu.lampcord.shared.utils.getPlatformName()
    val isDesktop = platform == "desktop" || platform == "macos" || platform == "windows" || platform == "linux"
    val isMobile = !isDesktop

    Column(modifier = Modifier.fillMaxWidth()) {
    TopAppBar(
        windowInsets = windowInsets,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        title = {
            val canClickTitle = onTitleClick != null && !isChannelsAndRoles && channel != null
            Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (canClickTitle) {
                    Modifier.clickableCursor(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onTitleClick?.invoke() }
                } else Modifier
            ) {
                if (isChannelsAndRoles) {
                    Text(
                        text = "Channels & Roles",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    )
                } else if (channel != null) {
                    val isDm = channel.type == 1 || channel.type == 3 || channel.guild_id == null
                    val name = remember(channel, allUsers, isDm, currentUser) {
                        if (isDm) {
                            if (channel.type == 3) {
                                if (!channel.name.isNullOrBlank()) {
                                    CleanUtils.cleanChannelName(channel.name)
                                } else {
                                    val recipients = channel.recipients?.mapNotNull { allUsers[it.id] ?: it }
                                        ?: channel.recipient_ids?.mapNotNull { allUsers[it] }
                                        ?: emptyList()
                                    val otherRecipients = if (currentUser != null) recipients.filter { it.id != currentUser?.id } else recipients
                                    val displayList = if (otherRecipients.isNotEmpty()) otherRecipients else recipients
                                    displayList.mapNotNull { it.global_name ?: it.username }
                                        .joinToString(", ")
                                        .ifEmpty { "Unnamed Group DM" }
                                }
                            } else {
                                val recipientId = channel.recipients?.firstOrNull()?.id
                                    ?: channel.recipient_ids?.firstOrNull()
                                val recipient = recipientId?.let { allUsers[it] }
                                    ?: channel.recipients?.firstOrNull()
                                recipient?.let { it.global_name ?: it.username } ?: "Unknown"
                            }
                        } else {
                            CleanUtils.cleanChannelName(channel.name ?: "unnamed")
                        }
                    }
                    val headerGuild = navigationStore.selectedGuild
                    val isPrivateChannel = remember(channel, headerGuild) {
                        if (headerGuild == null) false
                        else PermissionHelper.isChannelPrivate(headerGuild, channel)
                    }
                    val isRules = headerGuild?.rules_channel_id == channel.id
                    val baseVector = if (isRules) {
                        me.lampu.lampcord.shared.ui.icons.IconsDiscord.BookCheck()
                    } else when (channel.type) {
                        15 -> Icons.Filled.Forum()
                        2, 13 -> Icons.Filled.VoiceNormal()
                        5 -> Icons.Filled.Announcements()
                        10, 11, 12 -> Icons.Filled.ChannelListMagnifyingGlass()
                        else -> Icons.Filled.Text()
                    }
                    val baseAsset = if (isRules) {
                        "BookCheckIcon"
                    } else when (channel.type) {
                        15 -> "ForumIcon"
                        2, 13 -> "VoiceNormalIcon"
                        5 -> "AnnouncementsIcon"
                        10, 11, 12 -> "ChannelListMagnifyingGlassIcon"
                        else -> "TextIcon"
                    }
                    val lockVector = when (channel.type) {
                        15 -> Icons.Filled.ChannelForumLock()
                        2, 13 -> Icons.Filled.VoiceLock()
                        5 -> Icons.Filled.AnnouncementsLock()
                        else -> Icons.Filled.ChannelTextLock()
                    }
                    val lockAsset = when (channel.type) {
                        15 -> "ForumLockIcon"
                        2, 13 -> "VoiceLockIcon"
                        5 -> "AnnouncementsLockIcon"
                        else -> "TextLockIcon"
                    }
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isDm) {
                            me.lampu.lampcord.shared.ui.components.ChannelIcon(
                                baseAssetName = baseAsset,
                                baseFallback = baseVector,
                                lockAssetName = lockAsset,
                                lockFallback = lockVector,
                                locked = isPrivateChannel,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(me.lampu.lampcord.shared.ui.icons.packIconSize(20.dp)),
                                badgeSize = 10.dp,
                                badgeBackground = MaterialTheme.colorScheme.surfaceContainer
                            )
                            Spacer(Modifier.width(8.dp))
                        } else if (channel.type == 1) {
                            val recipientId = channel.recipients?.firstOrNull()?.id
                                ?: channel.recipient_ids?.firstOrNull()
                            val recipient = recipientId?.let { allUsers[it] } ?: channel.recipients?.firstOrNull()
                            if (recipient != null) {
                                Box(modifier = Modifier.size(32.dp)) {
                                    AvatarWithDecoration(
                                        avatarUrl = recipient.avatar?.let { CdnUrls.getUserAvatarUrl(recipient.id, it, 64) },
                                        decorationData = if (Settings.shared.showAvatarDecorations) recipient.avatar_decoration_data else null,
                                        size = 32.dp,
                                        modifier = Modifier.fillMaxSize(),
                                        status = presenceStore.getUserStatus(
                                            recipient.id,
                                            currentUser?.id,
                                            settingsStore.userSettings?.status
                                        )
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isDesktop) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = me.lampu.lampcord.shared.ui.icons.IconsDiscord.ChevronSmallRight(),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isDesktop && channel.topic?.isNotBlank() == true) {
                        Text(
                            text = " • ",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Text(
                            text = channel.topic,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
            }
        },
        navigationIcon = {
            val inThread = navigationStore.selectedThread != null
            if (isDesktop && inThread) {
                IconButton(onClick = { navigationStore.closeThread() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack(),
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else if (isMobile && onNavigationClick != null) {
                IconButton(onClick = onNavigationClick) {
                    me.lampu.lampcord.shared.ui.icons.PackIcon(
                        assetName = "ArrowLargeLeftIcon",
                        fallback = Icons.AutoMirrored.Filled.ArrowBack(),
                        contentDescription = "Back",
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (isDesktop) {
                Spacer(Modifier.width(8.dp))
            } else Box(Modifier.padding(start = 16.dp)) {
                if (isChannelsAndRoles) {
                    Icon(
                        imageVector = Icons.Filled.Flag(),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (channel != null) {
                    val isDm = channel.type == 1 || channel.type == 3 || channel.guild_id == null
                    val isThread = channel.type == 10 || channel.type == 11 || channel.type == 12

                    if (channel.type == 3) {
                        val groupIconUrl = channel.icon?.let { CdnUrls.getChannelIconUrl(channel.id, it, 96) }
                        if (groupIconUrl != null) {
                            Box(modifier = Modifier.size(28.dp)) {
                                AvatarWithDecoration(
                                    avatarUrl = groupIconUrl,
                                    decorationData = null,
                                    size = 28.dp
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Groups(),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (isDm) {
                        val recipientId = channel.recipients?.firstOrNull()?.id
                            ?: channel.recipient_ids?.firstOrNull()
                        val recipient = recipientId?.let { userStore.getUser(it) }
                            ?: channel.recipients?.firstOrNull()
                        if (recipient != null) {
                            Box(modifier = Modifier.size(28.dp)) {
                                AvatarWithDecoration(
                                    avatarUrl = recipient.avatar?.let { CdnUrls.getUserAvatarUrl(recipient.id, recipient.avatar, 96) },
                                    decorationData = if (Settings.shared.showAvatarDecorations) recipient.avatar_decoration_data else null,
                                    size = 28.dp,
                                    status = presenceStore.getUserStatus(
                                        recipient.id,
                                        currentUser?.id,
                                        settingsStore.userSettings?.status
                                    )
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AlternateEmail(),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val icon = when (channel.type) {
                            15 -> Icons.Rounded.Forum()
                            2, 13 -> Icons.AutoMirrored.Filled.VolumeUp()
                            5 -> Icons.Filled.Campaign()
                            else -> Icons.Filled.Tag()
                        }
                        Icon(
                            imageVector = if (isThread) Icons.Rounded.Topic() else icon,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        actions = {
            if (!isChannelsAndRoles && channel != null) {
                if (settingsStore.showCallButton && (channel.type == 1 || channel.type == 3)) VoiceCallButton(channel)

                if (settingsStore.showChatSearch) {
                    IconButton(onClick = {
                        navigationStore.searchScopeToChannel = true
                        navigationStore.isSearchVisible = !navigationStore.isSearchVisible
                    }) {
                        me.lampu.lampcord.shared.ui.icons.PackIcon(
                            assetName = "MagnifyingGlassIcon",
                            fallback = Icons.Filled.Search(),
                            contentDescription = "Search",
                            modifier = Modifier.size(22.dp),
                            tint = if (navigationStore.isSearchVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (settingsStore.showChatPins) {
                    IconButton(onClick = { navigationStore.isPinsVisible = !navigationStore.isPinsVisible }) {
                        Icon(
                            Icons.Filled.PushPin(),
                            "Pins",
                            modifier = Modifier.size(22.dp),
                            tint = if (navigationStore.isPinsVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (settingsStore.mobileShowMemberListButton && (channel.type == 2 || channel.type == 13)) {
                    IconButton(onClick = { voiceStore.isVoiceChatTextVisible = !voiceStore.isVoiceChatTextVisible }) {
                        Icon(
                            Icons.Rounded.Chat(),
                            if (voiceStore.isVoiceChatTextVisible) "Hide chat" else "Show chat",
                            modifier = Modifier.size(22.dp),
                            tint = if (voiceStore.isVoiceChatTextVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (showMemberListToggle) {
                    IconButton(onClick = { navigationStore.isProfilePanelVisible = !navigationStore.isProfilePanelVisible }) {
                        Icon(
                            if (isMemberListVisible) Icons.Filled.Group() else Icons.Rounded.Group(),
                            if (isMemberListVisible) "Hide member list" else "Show member list",
                            modifier = Modifier.size(22.dp),
                            tint = if (isMemberListVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        expandedHeight = 60.dp
    )
    }
}
