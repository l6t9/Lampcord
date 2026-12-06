package me.lampu.lampcord.shared.ui.baseplates

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.SettingsScreen
import me.lampu.lampcord.shared.ui.components.AttachmentViewer
import me.lampu.lampcord.shared.ui.components.ChannelHeader
import me.lampu.lampcord.shared.ui.components.ChatArea
import me.lampu.lampcord.shared.ui.components.ChatInputBar
import me.lampu.lampcord.shared.ui.components.ChatSkeleton
import me.lampu.lampcord.shared.ui.components.DmCallStage
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator
import me.lampu.lampcord.shared.ui.components.DesktopWindowTitleBarControls
import me.lampu.lampcord.shared.ui.components.LocalDesktopWindowDragModifier
import me.lampu.lampcord.shared.ui.components.DiscordBottomSheet
import me.lampu.lampcord.shared.ui.components.FloatingGlobalSearchOverlay
import me.lampu.lampcord.shared.ui.components.DiscordSheetCornerRadius
import me.lampu.lampcord.shared.ui.components.rememberDiscordSheetState
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.ForumPostList
import me.lampu.lampcord.shared.ui.components.FriendsList
import me.lampu.lampcord.shared.ui.components.MemberList
import me.lampu.lampcord.shared.ui.components.QuickSwitcher
import me.lampu.lampcord.shared.ui.components.Sidebar
import me.lampu.lampcord.shared.ui.components.ThreadPanel
import me.lampu.lampcord.shared.ui.components.VoiceArea
import me.lampu.lampcord.shared.ui.components.chat.SearchScreen
import me.lampu.lampcord.shared.ui.components.guilds.ChannelsAndRoles
import me.lampu.lampcord.shared.ui.components.chat.ChannelSettingsScreen
import me.lampu.lampcord.shared.ui.components.guilds.ServerSettings
import me.lampu.lampcord.shared.ui.components.guilds.ServerBottomSheet
import me.lampu.lampcord.shared.ui.components.profiles.FullProfileOverlay
import me.lampu.lampcord.shared.ui.components.profiles.ProfileCard
import me.lampu.lampcord.shared.ui.components.profiles.ProfileCardSkeleton
import me.lampu.lampcord.shared.ui.components.profiles.UserProfileDialog
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.ui.kit.resizeCursor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DesktopBaseplate(
    navigationStore: NavigationStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    voiceStore: VoiceStore = koinInject(),
    widthBreakpoint: WindowWidthBreakpoint = WindowWidthBreakpoint.EXPANDED,
    settingsStore: me.lampu.lampcord.shared.state.SettingsStore = koinInject(),
    guildStore: me.lampu.lampcord.shared.state.GuildStore = koinInject(),
) {
    val selectedChannel = navigationStore.selectedChannel
    val selectedThread = navigationStore.selectedThread
    val activeChannel = selectedThread ?: selectedChannel
    val isDesktopSystem = getPlatformName() != "android" && getPlatformName() != "ios"
    var showAddServer by remember { mutableStateOf(false) }

    data class DesktopLocation(
        val channel: Channel?,
        val friends: Boolean,
        val roles: Boolean
    )
    val history = remember { mutableStateListOf<DesktopLocation>() }
    var historyIndex by remember { mutableIntStateOf(-1) }
    val location = DesktopLocation(
        activeChannel,
        navigationStore.isFriendsSelected,
        navigationStore.isChannelsAndRolesVisible
    )
    LaunchedEffect(location) {
        if (historyIndex >= 0 && history.getOrNull(historyIndex) == location) return@LaunchedEffect
        while (history.size > historyIndex + 1) history.removeAt(history.lastIndex)
        history.add(location)
        historyIndex = history.lastIndex
    }
    fun restoreLocation(target: DesktopLocation) {
        navigationStore.isChannelsAndRolesVisible = target.roles
        navigationStore.isFriendsSelected = target.friends
        navigationStore.selectedThread = null
        navigationStore.selectedChannel = target.channel
    }
    val canGoBack = historyIndex > 0
    val canGoForward = historyIndex >= 0 && historyIndex < history.lastIndex

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isDesktopSystem) {
                val guild = navigationStore.selectedGuild
                val title = when {
                    guild != null -> guild.name ?: "Server"
                    navigationStore.isFriendsSelected -> "Friends"
                    else -> "Direct Messages"
                }
                val guildIconUrl = if (!navigationStore.isFriendsSelected && guild != null) {
                    CdnUrls.getGuildIconUrl(guild.id, guild.icon, 64)
                } else null
                DesktopTopBar(
                    title = title,
                    guildIconUrl = guildIconUrl,
                    useDiscordMark = guild == null || navigationStore.isFriendsSelected,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    onBack = {
                        if (canGoBack) {
                            historyIndex -= 1
                            restoreLocation(history[historyIndex])
                        }
                    },
                    onForward = {
                        if (canGoForward) {
                            historyIndex += 1
                            restoreLocation(history[historyIndex])
                        }
                    }
                )
                if (settingsStore.horizontalGuildBar) {
                    me.lampu.lampcord.shared.ui.components.guilds.FloatingGuildBar(
                        onAddServer = { showAddServer = true },
                        floating = false,
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(end = 8.dp)
                    .systemBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                val density = LocalDensity.current
                val defaultSidebarWidth = 312.dp
                var sidebarWidth by remember { mutableStateOf(defaultSidebarWidth) }
                var sidebarHandleHovered by remember { mutableStateOf(false) }
                Sidebar(
                    modifier = Modifier.width(sidebarWidth),
                    showAccountPanel = true
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(12.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .resizeCursor()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                when (awaitPointerEvent().type) {
                                    PointerEventType.Enter -> sidebarHandleHovered = true
                                    PointerEventType.Exit -> sidebarHandleHovered = false
                                }
                            }
                        }
                    }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { sidebarWidth = defaultSidebarWidth })
                        }
                        .draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { deltaPx ->
                                val deltaDp = with(density) { deltaPx.toDp() }
                                sidebarWidth = (sidebarWidth + deltaDp).coerceIn(200.dp, 460.dp)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isDesktopSystem) {
                        VerticalDragHandle()
                    } else {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = sidebarHandleHovered,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            VerticalDragHandle()
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    verticalArrangement = Arrangement.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        val quickSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                        val quickEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                        val reduceMotion = Settings.shared.reduceMotion

                        AnimatedContent(
                            targetState = activeChannel?.id
                                ?: if (navigationStore.isChannelsAndRolesVisible) "roles" else if (navigationStore.isFriendsSelected) "friends" else "none",
                            transitionSpec = {
                                if (reduceMotion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    (fadeIn(quickEffectsSpec) + slideInHorizontally(quickSpatialSpec) { it / 8 }).togetherWith(
                                        fadeOut(quickEffectsSpec) + slideOutHorizontally(quickSpatialSpec) { -it / 8 }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer),
                            label = "MainContentTransition"
                        ) { target ->
                            if (activeChannel != null && target == activeChannel.id) {
                                val isVoice = activeChannel.type == 2 || activeChannel.type == 13
                                Column(modifier = Modifier.fillMaxSize()) {
                                    ChannelHeader(
                                        activeChannel,
                                        navigationStore,
                                        isCompactMemberList = widthBreakpoint == WindowWidthBreakpoint.MEDIUM,
                                        showMemberListToggle = true,
                                        isMemberListVisible = navigationStore.isProfilePanelVisible
                                    )
                                    DmCallStage(activeChannel)

                                    Surface(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.background
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            if (isVoice) {
                                                if (voiceStore.isVoiceChatTextVisible && widthBreakpoint >= WindowWidthBreakpoint.LARGE) {
                                                    Row(Modifier.fillMaxSize()) {
                                                        VoiceArea(activeChannel, modifier = Modifier.weight(1f))
                                                        Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                                        Box(modifier = Modifier.width(400.dp).fillMaxHeight()) {
                                                            DesktopFloatingChat(activeChannel)
                                                        }
                                                    }
                                                } else if (voiceStore.isVoiceChatTextVisible) {
                                                    DesktopFloatingChat(activeChannel)
                                                } else {
                                                    VoiceArea(activeChannel)
                                                }
                                            } else if (activeChannel.type == 15 && selectedThread == null) {
                                                ForumPostList()
                                            } else {
                                                DesktopFloatingChat(activeChannel)
                                            }
                                        }
                                    }
                                }
                            } else if (target == "roles") {
                                ChannelsAndRoles()
                            } else if (target == "friends") {
                                FriendsList()
                            } else {
                                ChatUnselectedPlaceholder()
                            }
                        }
                    }
                }

                val showPersistentSidePanel = activeChannel != null &&
                                    activeChannel.type != 15 &&
                                    (activeChannel.guild_id != null || activeChannel.type == 1 || activeChannel.type == 3) &&
                                    widthBreakpoint >= WindowWidthBreakpoint.EXPANDED &&
                                    navigationStore.isProfilePanelVisible
                val defaultMemberListWidth = when (widthBreakpoint) {
                    WindowWidthBreakpoint.EXTRA_LARGE -> 300.dp
                    else -> 240.dp
                }
                var memberListWidth by remember { mutableStateOf(defaultMemberListWidth) }
                var memberHandleHovered by remember { mutableStateOf(false) }

                AnimatedVisibility(
                    visible = navigationStore.isThreadPanelVisible,
                    enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(340.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        ThreadPanel()
                    }
                }

                var searchWidth by remember { mutableStateOf(400.dp) }
                var searchHandleHovered by remember { mutableStateOf(false) }
                val defaultSearchWidth = 400.dp
                AnimatedVisibility(
                    visible = navigationStore.isSearchVisible,
                    enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut()
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(12.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .resizeCursor()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            when (awaitPointerEvent().type) {
                                                PointerEventType.Enter -> searchHandleHovered = true
                                                PointerEventType.Exit -> searchHandleHovered = false
                                            }
                                        }
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures(onDoubleTap = { searchWidth = defaultSearchWidth })
                                }
                                .draggable(
                                    orientation = Orientation.Horizontal,
                                    state = rememberDraggableState { deltaPx ->
                                        val deltaDp = with(density) { deltaPx.toDp() }
                                        searchWidth = (searchWidth - deltaDp).coerceIn(320.dp, 720.dp)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isDesktopSystem) {
                                VerticalDragHandle()
                            } else {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = searchHandleHovered,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    VerticalDragHandle()
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(searchWidth)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            SearchScreen(
                                onDismiss = { navigationStore.isSearchVisible = false },
                                embedded = true
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showPersistentSidePanel,
                    enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut()
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(12.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .resizeCursor()
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        when (awaitPointerEvent().type) {
                                            PointerEventType.Enter -> memberHandleHovered = true
                                            PointerEventType.Exit -> memberHandleHovered = false
                                        }
                                    }
                                }
                            }
                                .pointerInput(Unit) {
                                    detectTapGestures(onDoubleTap = { memberListWidth = defaultMemberListWidth })
                                }
                                .draggable(
                                    orientation = Orientation.Horizontal,
                                    state = rememberDraggableState { deltaPx ->
                                        val deltaDp = with(density) { deltaPx.toDp() }
                                        memberListWidth = (memberListWidth - deltaDp).coerceIn(200.dp, 460.dp)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isDesktopSystem) {
                                VerticalDragHandle()
                            } else {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = memberHandleHovered,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    VerticalDragHandle()
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(memberListWidth)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            MemberList()
                        }
                    }
                }
            }
        }

    val showModalSidePanel = activeChannel != null &&
                        activeChannel.type != 15 &&
                        (activeChannel.guild_id != null || activeChannel.type == 1 || activeChannel.type == 3) &&
                        widthBreakpoint == WindowWidthBreakpoint.MEDIUM &&
                        navigationStore.isMemberListModalVisible

    AnimatedVisibility(
        visible = showModalSidePanel,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickableCursor(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { navigationStore.isMemberListModalVisible = false }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(320.dp)
                    .align(Alignment.CenterEnd)
                    .clickableCursor(enabled = false) {}
                    .animateEnterExit(
                        enter = slideInHorizontally { it },
                        exit = slideOutHorizontally { it }
                    ),
                shape = RoundedCornerShape(0.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp
            ) {
                MemberList()
            }
        }
    }

    if (navigationStore.isSettingsVisible) {
        Box(modifier = Modifier.fillMaxSize()) {
            SettingsScreen(onDismiss = { navigationStore.isSettingsVisible = false })
        }
        if (isDesktopSystem) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                DesktopWindowTitleBarControls()
            }
        }
    }

    if (navigationStore.isServerSettingsVisible) {
        ServerSettings(onDismiss = { navigationStore.isServerSettingsVisible = false })
    }

    if (navigationStore.channelSettingsChannel != null) {
        ChannelSettingsScreen(onDismiss = { navigationStore.closeChannelSettings() })
    }

    if (navigationStore.isQuickSwitcherVisible) {
        QuickSwitcher(onDismiss = { navigationStore.isQuickSwitcherVisible = false })
    }

    if (navigationStore.isAttachmentViewerVisible) {
        AttachmentViewer(
            items = navigationStore.attachmentViewerItems,
            selectedIndex = navigationStore.attachmentViewerIndex,
            onIndexChange = { navigationStore.attachmentViewerIndex = it },
            onDismiss = { navigationStore.closeAttachmentViewer() }
        )
    }

    if (isDesktopSystem && !profileStore.isFullProfileVisible &&
        (profileStore.isProfileLoading || profileStore.selectedProfile != null)
    ) {
        UserProfileDialog(
            profile = profileStore.selectedProfile,
            onDismiss = {
                profileStore.selectedProfile = null
                profileStore.isProfileLoading = false
            }
        )
    }

    if (isDesktopSystem) {
        FullProfileOverlay(profileStore)
    }

    if (!isDesktopSystem) {
        if (navigationStore.isServerMenuVisible) {
            navigationStore.selectedGuild?.let { guild ->
                ServerBottomSheet(
                    guild = guild,
                    onDismiss = { navigationStore.isServerMenuVisible = false },
                    sheetState = rememberDiscordSheetState()
                )
            }
        }

        if (profileStore.isProfileLoading || profileStore.selectedProfile != null) {
            TabletProfileSheet(profileStore)
        }
    }

    if (navigationStore.isFloatingSearchVisible) {
        FloatingGlobalSearchOverlay(
            onDismiss = { navigationStore.isFloatingSearchVisible = false }
        )
    }

    if (showAddServer) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
            me.lampu.lampcord.shared.ui.components.guilds.AddServerPage(
                onBack = { showAddServer = false },
                onJoined = { joined ->
                    guildStore.joinCompleted(joined)
                    showAddServer = false
                }
            )
        }
    }

    // Search is rendered as a right-side drawer in the main desktop row.
    }
}

/**
 * Chat message list with the composer floating above it, the same way the
 * mobile baseplate does it: the list reserves room for the composer and a
 * scrim gradient fades messages out behind it.
 */
@Composable
private fun DesktopFloatingChat(channel: Channel) {
    val density = LocalDensity.current
    var composerHeightPx by remember { mutableStateOf(0) }
    val composerBottomPadding = with(density) { composerHeightPx.toDp() }

    Box(modifier = Modifier.fillMaxSize()) {
        ChatArea(
            modifier = Modifier.fillMaxSize(),
            bottomContentPadding = composerBottomPadding + 10.dp
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            val scrimColor = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(composerBottomPadding)
                    .background(
                        Brush.verticalGradient(
                            0f to scrimColor.copy(alpha = 0f),
                            0.55f to scrimColor.copy(alpha = 0.98f),
                            1f to scrimColor
                        )
                    )
            )
            ChatInputBar(
                channel = channel,
                modifier = Modifier.align(Alignment.BottomCenter),
                onHeightChanged = { height -> composerHeightPx = height }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabletProfileSheet(profileStore: ProfileStore) {
    DiscordBottomSheet(
        fillHeight = true,
        fullBleed = true,
        dragHandle = {},
        onDismissRequest = {
            profileStore.selectedProfile = null
            profileStore.isProfileExpanded = false
            profileStore.isProfileLoading = false
        },
        sheetState = rememberDiscordSheetState()
    ) {
        val p = profileStore.selectedProfile
        Box(modifier = Modifier.fillMaxSize()) {
            val cardLayout = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxHeight(0.9f)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
            Box(
                modifier = cardLayout
                    .clip(
                        RoundedCornerShape(
                            topStart = DiscordSheetCornerRadius,
                            topEnd = DiscordSheetCornerRadius
                        )
                    )
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (p != null) {
                    ProfileCard(
                        profile = p,
                        modifier = Modifier.fillMaxSize(),
                        showBorder = false,
                        isExpanded = true,
                        fillAvailableHeight = true,
                        showBoardTab = true,
                        showFrameArt = false,
                        onExpand = null,
                        onDismiss = {
                            profileStore.selectedProfile = null
                            profileStore.isProfileExpanded = false
                            profileStore.isProfileLoading = false
                        }
                    )
                } else {
                    ProfileCardSkeleton(
                        modifier = Modifier.fillMaxWidth(),
                        isExpanded = true,
                        fillAvailableHeight = true
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopTopBar(
    title: String,
    guildIconUrl: String?,
    useDiscordMark: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.width(120.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = canGoBack,
                modifier = Modifier.size(32.dp)
            ) {
                me.lampu.lampcord.shared.ui.icons.PackIcon(
                    assetName = "ArrowLargeLeftIcon",
                    fallback = Icons.AutoMirrored.Filled.ArrowBack(),
                    contentDescription = "Back",
                    tint = if (canGoBack) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onForward,
                enabled = canGoForward,
                modifier = Modifier.size(32.dp)
            ) {
                me.lampu.lampcord.shared.ui.icons.PackIcon(
                    assetName = "ArrowSmallRightIcon",
                    fallback = Icons.AutoMirrored.Filled.ArrowForward(),
                    contentDescription = "Forward",
                    tint = if (canGoForward) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Row(
            modifier = Modifier.weight(1f).then(LocalDesktopWindowDragModifier.current),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (guildIconUrl != null) {
                AsyncImage(
                    model = guildIconUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(
                            if (me.lampu.lampcord.shared.settings.Settings.shared.guildIconShape == "circle") androidx.compose.foundation.shape.CircleShape
                            else RoundedCornerShape(6.dp)
                        )
                )
            } else if (useDiscordMark) {
                me.lampu.lampcord.shared.ui.icons.PackIcon(
                    assetName = "DiscordIcon",
                    fallback = Icons.Brand.Discord(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(if (me.lampu.lampcord.shared.settings.Settings.shared.guildIconShape == "circle") androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        DesktopWindowTitleBarControls()
    }
}

@Composable
fun ChatUnselectedPlaceholder(
    navigationStore: NavigationStore = koinInject()
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (navigationStore.selectedGuild == null) {
            Text("Select a friend to start chatting", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            ChatSkeleton()
        }
    }
}
