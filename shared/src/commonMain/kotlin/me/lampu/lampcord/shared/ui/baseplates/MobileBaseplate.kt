package me.lampu.lampcord.shared.ui.baseplates

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.back
import me.lampu.lampcord.shared.generated.resources.channels
import me.lampu.lampcord.shared.generated.resources.friends
import me.lampu.lampcord.shared.generated.resources.messages
import me.lampu.lampcord.shared.generated.resources.home
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_nav_you
import me.lampu.lampcord.shared.generated.resources.mentions
import me.lampu.lampcord.shared.generated.resources.password_manager_open_settings
import me.lampu.lampcord.shared.generated.resources.pins
import me.lampu.lampcord.shared.generated.resources.profile
import me.lampu.lampcord.shared.generated.resources.search
import me.lampu.lampcord.shared.generated.resources.settings
import org.jetbrains.compose.resources.stringResource

import me.lampu.lampcord.shared.api.CdnUrls
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.entryProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.ui.SettingsScreen
import me.lampu.lampcord.shared.ui.AboutContent
import me.lampu.lampcord.shared.ui.settings.*
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.components.*
import me.lampu.lampcord.shared.ui.components.ForumPostList
import me.lampu.lampcord.shared.ui.components.GlobalSnackbarHost
import me.lampu.lampcord.shared.ui.components.chat.ChannelSettingsScreen
import me.lampu.lampcord.shared.ui.components.chat.PinnedMessagesScreen
import me.lampu.lampcord.shared.ui.components.chat.SearchScreen
import me.lampu.lampcord.shared.ui.components.guilds.AddServerPage
import me.lampu.lampcord.shared.ui.components.guilds.FloatingGuildBar
import me.lampu.lampcord.shared.ui.components.guilds.ServerBottomSheet
import me.lampu.lampcord.shared.ui.components.guilds.ServerSettings
import me.lampu.lampcord.shared.ui.components.members.MemberHeader
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.UserProfile
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.shape.CircleShape
import me.lampu.lampcord.shared.utils.PermissionHelper
import me.lampu.lampcord.shared.ui.components.profiles.ProfileBanner
import me.lampu.lampcord.shared.model.ProfileCollectibles
import me.lampu.lampcord.shared.model.ProfileFrameProduct
import me.lampu.lampcord.shared.ui.components.profiles.ProfileFrameOverlay
import me.lampu.lampcord.shared.ui.components.profiles.profileBannerHeight
import me.lampu.lampcord.shared.ui.components.profiles.ProfileCard
import me.lampu.lampcord.shared.ui.components.profiles.ProfileCardSkeleton

import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.navigation.Navigator
import me.lampu.lampcord.shared.ui.navigation.Screen
import me.lampu.lampcord.shared.ui.navigation.rememberNavigationState
import me.lampu.lampcord.shared.ui.navigation.toEntries
import me.lampu.lampcord.shared.ui.navigation.entry
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.ui.theme.RequiemColors
import me.lampu.lampcord.shared.ui.components.sheet.CustomKeyboardGeometry
import me.lampu.lampcord.shared.ui.components.sheet.CustomKeyboardPortal
import me.lampu.lampcord.shared.ui.components.sheet.DraggableKeyboardSheet
import me.lampu.lampcord.shared.ui.components.sheet.KeyboardSheetPolicy
import me.lampu.lampcord.shared.ui.components.sheet.LocalCustomKeyboardGeometry
import me.lampu.lampcord.shared.ui.components.sheet.LocalCustomKeyboardPortal
import me.lampu.lampcord.shared.ui.components.sheet.LocalCustomKeyboardSheetState
import me.lampu.lampcord.shared.ui.components.sheet.rememberKeyboardSheetDetents
import me.lampu.lampcord.shared.ui.components.sheet.rememberKeyboardSheetState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import me.lampu.lampcord.shared.utils.performIfEnabled

private data class BottomNavItem(val key: String, val screen: Screen)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun MobileBaseplate(
    navigationStore: NavigationStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    userStore: UserStore = koinInject(),
    voiceStore: VoiceStore = koinInject(),
    onExitApp: () -> Unit = {}
) {
    val sheetState = rememberKeyboardSheetState()
    val sheetProgress by sheetState.progress
    val portal = remember { CustomKeyboardPortal() }
    val (minimum, maximum) = rememberKeyboardSheetDetents(navigationStore.isChatInputFocused)
    val geometry = remember(minimum, maximum) { CustomKeyboardGeometry(minimum, maximum) }

    CompositionLocalProvider(
        LocalCustomKeyboardSheetState provides sheetState,
        LocalCustomKeyboardPortal provides portal,
        LocalCustomKeyboardGeometry provides geometry
    ) {
        MobileBaseplateContentRoot(
            navigationStore = navigationStore,
            profileStore = profileStore,
            userStore = userStore,
            voiceStore = voiceStore,
            onExitApp = onExitApp,
            onChatPanelSwipedAway = {
                sheetState.collapse()
                navigationStore.closeCustomKeyboardPicker()
            }
        )

        if (navigationStore.isCustomKeyboardPickerVisible) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomCenter
            ) {
                if (sheetProgress > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                MaterialTheme.colorScheme.scrim.copy(
                                    alpha = KeyboardSheetPolicy.backdropAlpha(sheetProgress)
                                )
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { sheetState.collapse() }
                    )
                }
                DraggableKeyboardSheet(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    state = sheetState,
                    peekHeight = geometry.minimum,
                    expandedHeight = geometry.maximum,
                    onBackdropClick = { sheetState.collapse() }
                ) { expanded ->
                    portal.content?.invoke(expanded)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MobileBaseplateContentRoot(
    navigationStore: NavigationStore,
    profileStore: ProfileStore,
    userStore: UserStore,
    voiceStore: VoiceStore,
    onExitApp: () -> Unit,
    onChatPanelSwipedAway: () -> Unit
) {
    val presenceStore: PresenceStore = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val sessionManager: SessionManager = koinInject()
    val gatewayManager: me.lampu.lampcord.shared.gateway.GatewayManager = koinInject()
    val guildStore: GuildStore = koinInject()
    val readStateStore: ReadStateStore = koinInject()
    val notificationStore: NotificationStore = koinInject()
    val tokenStore: TokenStore = koinInject()
    val channelNavigator: ChannelNavigator = koinInject()
    val allUsers by userStore.users.collectAsState()
    val currentUser by userStore.currentUser.collectAsState()
    val backgroundUnreads by notificationStore.backgroundUnreads.collectAsState()
    val backgroundUnreadCount = backgroundUnreads
        .filterKeys { it != currentUser?.id }
        .values
        .sumOf { it.count }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var showUserStatusSheet by remember { mutableStateOf(false) }
    var suppressYouNavClick by remember { mutableStateOf(false) }
    var showCustomStatusDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showFloatingAddServer by remember { mutableStateOf(false) }

    val initialStartRoute = remember {
        if (navigationStore.isFriendsSelected) Screen.Friends else Screen.Chat
    }
    val topLevelRoutes = remember {
        setOf(
            Screen.Chat,
            Screen.You,
            Screen.Friends,
            Screen.Mentions,
            Screen.Search,
            Screen.GlobalSearch,
            Screen.Settings,
            Screen.ServerSettings,
            Screen.ChannelSettings,
            Screen.Pins,
            Screen.ChannelsAndRoles,
            Screen.EasterEgg
        )
    }
    val navigationState = rememberNavigationState(
        startRoute = initialStartRoute,
        topLevelRoutes = topLevelRoutes
    )
    val navigator = remember { Navigator(navigationState) }
    var settingsReturnRoute by remember { mutableStateOf<Screen>(Screen.You) }

    fun closeSettings() {
        navigationStore.backInterceptor.clear()
        navigationState.backStacks[Screen.Settings]?.let { stack ->
            while (stack.size > 1) {
                stack.removeLastOrNull()
            }
        }
        navigationStore.isSettingsVisible = false
        navigator.navigate(settingsReturnRoute)
    }

    val initialPanel = remember {
        if (navigationStore.pendingOpenServerList) DiscordPanelValue.Start else DiscordPanelValue.Center
    }
    val panelState = rememberDiscordPanelsState(initialValue = initialPanel)
    var lastPanelValue by remember { mutableStateOf(initialPanel) }
    val keyboardController = LocalSoftwareKeyboardController.current

    val routeIndexMap = remember {
        mapOf<Any, Int>(
            Screen.Chat to 0,
            Screen.You to 1,
            Screen.Friends to 1,
            Screen.GlobalSearch to 2,
            Screen.Mentions to 3,
            Screen.Settings to 4,
            Screen.Search to 5,
            Screen.Pins to 6,
            Screen.Threads::class to 7,
            Screen.ChannelsAndRoles to 8,
            Screen.ServerSettings to 9,
            Screen.ChannelSettings to 10,
            Screen.Theming to 11,
            Screen.ThemeEditor::class to 12,
            Screen.VoiceSettings to 12,
        )
    }
    val quickSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val quickEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    LaunchedEffect(navigationStore.isSettingsVisible) {
        if (navigationStore.isSettingsVisible) {
            if (navigationState.topLevelRoute != Screen.Settings) {
                if (navigationState.topLevelRoute in topLevelRoutes) {
                    settingsReturnRoute = navigationState.topLevelRoute
                }
                navigator.navigate(Screen.Settings)
            }
        } else if (navigationState.topLevelRoute == Screen.Settings) {
            closeSettings()
        }
    }
    LaunchedEffect(navigationStore.isServerSettingsVisible) {
        if (navigationStore.isServerSettingsVisible) navigator.navigate(Screen.ServerSettings)
        else if (navigationState.topLevelRoute == Screen.ServerSettings) navigator.goBack()
    }
    LaunchedEffect(navigationStore.channelSettingsChannel) {
        if (navigationStore.channelSettingsChannel != null) navigator.navigate(Screen.ChannelSettings)
        else if (navigationState.topLevelRoute == Screen.ChannelSettings) navigator.goBack()
    }
    // Remember which panel was active when leaving Chat, and restore it when
    // coming back (e.g. Search opened from the member list returns to it).
    var panelBeforeRoute by remember { mutableStateOf<DiscordPanelValue?>(null) }
    var previousRoute by remember { mutableStateOf(navigationState.topLevelRoute) }
    LaunchedEffect(navigationState.topLevelRoute) {
        val route = navigationState.topLevelRoute
        if (previousRoute == Screen.Chat && route != Screen.Chat) {
            panelBeforeRoute = panelState.currentValue
        }
        if (route == Screen.Chat && previousRoute != Screen.Chat) {
            if (previousRoute == Screen.You) {
                // Leaving You goes straight to the channel list, exactly like
                // Discord's tab stack; the chat pane must not flash or slide.
                lastPanelValue = DiscordPanelValue.Start
                panelState.snapTo(DiscordPanelValue.Start)
            } else {
                panelBeforeRoute?.let { panelState.currentValue = it }
            }
            panelBeforeRoute = null
        }
        previousRoute = route
    }

    LaunchedEffect(navigationStore.requestGlobalSearch) {
        if (navigationStore.requestGlobalSearch) {
            navigationStore.requestGlobalSearch = false
            panelState.close()
            navigator.navigate(Screen.GlobalSearch)
        }
    }
    LaunchedEffect(navigationStore.isSearchVisible) {
        if (navigationStore.isSearchVisible) {
            panelState.close()
            navigator.navigate(Screen.Search)
        } else if (navigationState.topLevelRoute == Screen.Search) navigator.goBack()
    }

    // Keep GlobalSearch as a tab route (no panel-state side effects).
    LaunchedEffect(navigationStore.isPinsVisible) {
        if (navigationStore.isPinsVisible) navigator.navigate(Screen.Pins)
        else if (navigationState.topLevelRoute == Screen.Pins) navigator.goBack()
    }
    LaunchedEffect(navigationStore.isChannelsAndRolesVisible) {
        if (navigationStore.isChannelsAndRolesVisible) navigator.navigate(Screen.ChannelsAndRoles)
        else if (navigationState.topLevelRoute == Screen.ChannelsAndRoles) navigator.goBack()
    }
    LaunchedEffect(navigationStore.isNotificationsSettingsVisible) {
        if (navigationStore.isNotificationsSettingsVisible) navigator.navigate(Screen.NotificationsSettings)
        else if (navigationState.topLevelRoute == Screen.NotificationsSettings) navigator.goBack()
    }
    LaunchedEffect(navigationStore.isMentionsSelected) {
        if (navigationStore.isMentionsSelected) navigator.navigate(Screen.Mentions)
        else if (navigationState.topLevelRoute == Screen.Mentions) navigator.goBack()
    }

    LaunchedEffect(navigationStore.selectedGuild?.id, navigationStore.isFriendsSelected, navigationStore.isMentionsSelected) {
        if (navigationStore.isFriendsSelected) {
            navigator.navigate(Screen.Friends)
        } else if (navigationStore.isMentionsSelected) {
            navigator.navigate(Screen.Mentions)
        } else if (navigationStore.selectedGuild != null) {
            navigator.navigate(Screen.Chat)
        }
    }

    LaunchedEffect(navigationState.topLevelRoute) {
        val route = navigationState.topLevelRoute

        if (route == Screen.Chat) {
            panelState.currentValue = lastPanelValue
        } else if (route == Screen.You) {
            // The You page has its own bottom spring; jumping the panel closed
            // keeps the center content from sliding in horizontally with it.
            panelState.snapClosed()
        } else {
            panelState.close()
        }

        if (route !is Screen.Settings && navigationStore.isSettingsVisible) navigationStore.isSettingsVisible = false
        if (route !is Screen.ServerSettings && navigationStore.isServerSettingsVisible) navigationStore.isServerSettingsVisible = false
        if (route !is Screen.ChannelSettings && navigationStore.channelSettingsChannel != null) navigationStore.closeChannelSettings()
        if (route !is Screen.Search && navigationStore.isSearchVisible) navigationStore.isSearchVisible = false
        if (route !is Screen.Pins && navigationStore.isPinsVisible) navigationStore.isPinsVisible = false
        if (route !is Screen.ChannelsAndRoles && navigationStore.isChannelsAndRolesVisible) navigationStore.isChannelsAndRolesVisible = false
        if (route !is Screen.NotificationsSettings && navigationStore.isNotificationsSettingsVisible) navigationStore.isNotificationsSettingsVisible = false
        if (route != Screen.Chat && navigationStore.selectedThread != null) navigationStore.selectedThread = null

        when (route) {
            is Screen.Friends -> {
                navigationStore.isFriendsSelected = true
                navigationStore.isMentionsSelected = false
            }
            is Screen.Mentions -> {
                navigationStore.isFriendsSelected = false
                navigationStore.isMentionsSelected = true
            }
            is Screen.Chat -> {
                navigationStore.isFriendsSelected = false
                navigationStore.isMentionsSelected = false
            }
            else -> {}
        }
    }

    LaunchedEffect(navigationStore.pendingOpenServerList) {
        if (navigationStore.pendingOpenServerList) {
            navigationStore.pendingOpenServerList = false
            panelBeforeRoute = DiscordPanelValue.Start
            lastPanelValue = DiscordPanelValue.Start
            if (navigationState.topLevelRoute != Screen.Chat) {
                navigator.navigate(Screen.Chat)
            }
            panelState.snapTo(DiscordPanelValue.Start)
        }
    }

    LaunchedEffect(Unit) {
        navigationStore.focusChatRequest.collect {
            panelState.close()
            if (navigationState.topLevelRoute != Screen.Chat) navigator.navigate(Screen.Chat)
        }
    }

    LaunchedEffect(panelState.currentValue, navigationState.topLevelRoute) {
        if (navigationState.topLevelRoute == Screen.Chat) {
            lastPanelValue = panelState.currentValue
        }
        if (panelState.currentValue != DiscordPanelValue.Center) {
            keyboardController?.hide()
        }
        val chatPanelSwipedAway = navigationState.topLevelRoute != Screen.Chat ||
            panelState.currentValue != DiscordPanelValue.Center
        if (chatPanelSwipedAway && navigationStore.isCustomKeyboardPickerVisible) {
            onChatPanelSwipedAway()
        }
    }

    LaunchedEffect(currentUser?.id) {
        profileStore.preloadOwnProfile(currentUser?.id)
    }

    val currentRoute = navigationState.topLevelRoute
    val isChat = currentRoute == Screen.Chat
    val isSettingsRoot = currentRoute == Screen.Settings &&
        navigationState.backStacks[Screen.Settings]?.lastOrNull() == Screen.Settings
    val isSettingsRoute = currentRoute == Screen.Settings ||
        currentRoute == Screen.AccountSettings ||
        currentRoute == Screen.ProfilesSettings ||
        currentRoute == Screen.AppearanceSettings ||
        currentRoute == Screen.AccessibilitySettings ||
        currentRoute == Screen.LanguageSettings ||
        currentRoute == Screen.PrivacySettings ||
        currentRoute == Screen.ConnectionsSettings ||
        currentRoute == Screen.QrScanSettings ||
        currentRoute == Screen.DevicesSettings ||
        currentRoute == Screen.VoiceSettings ||
        currentRoute == Screen.ChatSettings ||
        currentRoute == Screen.NotificationsSettings ||
        currentRoute == Screen.NavigationSettings ||
        currentRoute == Screen.AdvancedSettings ||
        currentRoute == Screen.AdditionalSettings ||
        currentRoute == Screen.AboutSettings ||
        currentRoute == Screen.UpdatesSettings ||
        currentRoute == Screen.UpdateDetails
    val isTabRoute = currentRoute in setOf(
        Screen.Chat, Screen.Mentions, Screen.GlobalSearch
    )

    val targetNavBarVisibleAmount = remember(panelState.progress, panelState.currentValue, currentRoute, isTabRoute) {
        val progress = panelState.progress
        if (isTabRoute) {
            if (currentRoute == Screen.Chat) {
                if (panelState.currentValue == DiscordPanelValue.Start) {
                    1f
                } else {
                    progress.coerceIn(0f, 1f)
                }
            } else {
                (1f + progress).coerceIn(0f, 1f)
            }
        } else {
            0f
        }
    }

    val navBarVisibleAmount by animateFloatAsState(
        targetValue = targetNavBarVisibleAmount,
        animationSpec = if (me.lampu.lampcord.shared.settings.Settings.shared.reduceMotion) {
            androidx.compose.animation.core.snap()
        } else {
            MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        },
        label = "NavBarVisibleAmount"
    )

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navBarHeight = if (settingsStore.slimNavBar) 56.dp + bottomInset else 80.dp + bottomInset

    val entries = navigationState.toEntries(
        entryProvider {
            entry<Screen.Chat> {
                Box(Modifier.fillMaxSize()) {
                    MainBaseplateContent(
                        navigationStore,
                        profileStore,
                        presenceStore,
                        settingsStore,
                        voiceStore,
                        allUsers,
                        currentUser,
                        panelState,
                        navigationStore.selectedThread ?: navigationStore.selectedChannel
                    )
                }
            }
            entry<Screen.You> {
                val me = currentUser
                val profile = profileStore.ownProfile?.takeIf { it.user.id == me?.id }

                LaunchedEffect(me?.id, profile) {
                    if (me?.id != null && profile == null) {
                        profileStore.preloadOwnProfile(me.id)
                    }
                }

                var youVisible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { youVisible = true }
                val youPageProgress by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (youVisible) 1f else 0f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = 0.84f,
                        stiffness = 380f
                    ),
                    label = "YouPageProgress"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = (1f - youPageProgress) * size.height
                            alpha = 0.2f + 0.8f * youPageProgress
                        }
                        .clipToBounds()
                ) {
                    // Twice the status-bar height of breathing room at the top.
                    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    val contentLayout = Modifier
                        .fillMaxSize()
                        .padding(top = statusBarTop * 2)

                    if (profile != null) {
                        ProfileCard(
                            profile = profile,
                            modifier = contentLayout,
                            isExpanded = true,
                            fillAvailableHeight = true,
                            showBorder = false,
                            showFrameArt = false,
                            showMemberSince = true,
                            contentBottomPadding = 112.dp,
                            onOpenFriends = { navigator.navigate(Screen.Friends) },
                            onClose = { navigator.goBack() }
                        )
                        val frameSku = remember(profile) {
                            ProfileCollectibles.frameSku(profile.user_profile, profile.guild_member_profile)
                        }
                        val frameProduct = frameSku?.let { profileStore.getFrame(it) }
                        if (Settings.shared.showProfileFrames) frameProduct?.let { product ->
                            Box(modifier = contentLayout) {
                                ProfileFrameOverlay(
                                    product = product,
                                    modifier = Modifier.matchParentSize(),
                                    railTop = profileBannerHeight(0.dp, true, null, 0f),
                                    showBottom = false
                                )
                            }
                        }
                    } else if (me != null) {
                        Box(contentLayout, contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator(modifier = Modifier.size(40.dp))
                        }
                    }

                    HorizontalFloatingToolbar(
                        expanded = true,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .navigationBarsPadding(),
                        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                            toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        FilledTonalButton(
                            onClick = { navigator.navigate(Screen.ProfilesSettings) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Rounded.Edit(), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.profile))
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                settingsReturnRoute = Screen.You
                                navigationStore.isSettingsVisible = true
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Rounded.Settings(), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.settings))
                        }
                    }
                }
            }
            entry<Screen.Friends> {
                Box(Modifier.fillMaxSize()) {
                    FriendsList()
                }
            }
            entry<Screen.Mentions> {
                Box(Modifier.fillMaxSize()) {
                    me.lampu.lampcord.shared.ui.components.chat.MentionsScreen()
                }
            }
            entry<Screen.Search> {
                Box(Modifier.fillMaxSize()) {
                    SearchScreen(onDismiss = { navigationStore.isSearchVisible = false })
                }
            }
            entry<Screen.GlobalSearch> {
                Box(Modifier.fillMaxSize()) {
                    GlobalSearchScreen(onDismiss = { navigator.goBack() })
                }
            }
            entry<Screen.Settings> {
                Box(Modifier.fillMaxSize()) {
                    SettingsScreen(
                        onNavigateToAccount = { navigator.navigate(Screen.AccountSettings) },
                        onNavigateToProfiles = { navigator.navigate(Screen.ProfilesSettings) },
                        onNavigateToPrivacy = { navigator.navigate(Screen.PrivacySettings) },
                        onNavigateToConnections = { navigator.navigate(Screen.ConnectionsSettings) },
                        onNavigateToQrScan = { navigator.navigate(Screen.QrScanSettings) },
                        onNavigateToDevices = { navigator.navigate(Screen.DevicesSettings) },
                        onNavigateToAppearance = { navigator.navigate(Screen.AppearanceSettings) },
                        onNavigateToAccessibility = { navigator.navigate(Screen.AccessibilitySettings) },
                        onNavigateToLanguage = { navigator.navigate(Screen.LanguageSettings) },
                        onNavigateToVoice = { navigator.navigate(Screen.VoiceSettings) },
                        onNavigateToChat = { navigator.navigate(Screen.ChatSettings) },
                        onNavigateToNotifications = { navigator.navigate(Screen.NotificationsSettings) },
                        onNavigateToAdvanced = { navigator.navigate(Screen.AdvancedSettings) },
                        onNavigateToAdditional = { navigator.navigate(Screen.AdditionalSettings) },
                        onNavigateToAbout = { navigator.navigate(Screen.AboutSettings) },
                        onNavigateToDevTools = { navigator.navigate(Screen.DevToolsSettings) },
                        onNavigateToUpdates = { navigator.navigate(Screen.UpdatesSettings) },
                        onNavigateToTheming = { navigator.navigate(Screen.Theming) },
                        onNavigateToNavigation = { navigator.navigate(Screen.NavigationSettings) },
                        onNavigateToGuildList = { navigator.navigate(Screen.GuildListSettings) },
                        onDismiss = ::closeSettings
                    )
                }
            }
            entry<Screen.AccountSettings> {
                val userStoreForAccount: UserStore = koinInject()
                AccountSettings(onBack = { navigator.goBack() }, userStore = userStoreForAccount)
            }
            entry<Screen.ProfilesSettings> {
                val userStoreForProfiles: UserStore = koinInject()
                ProfilesSettings(onBack = { navigator.goBack() }, userStore = userStoreForProfiles)
            }
            entry<Screen.AppearanceSettings> {
                AppearanceSettings(
                    onNavigateToTheming = { navigator.navigate(Screen.Theming) },
                    onNavigateToNavigation = { navigator.navigate(Screen.NavigationSettings) },
                    onNavigateToGuildList = { navigator.navigate(Screen.GuildListSettings) },
                    onBack = { navigator.goBack() }
                )
            }
            entry<Screen.Theming> {
                Box(Modifier.fillMaxSize()) {
                    ThemeSettings(
                        onNavigateToEditor = { navigator.navigate(Screen.ThemeEditor(it)) },
                        onBack = { navigator.goBack() }
                    )
                }
            }
            entry<Screen.AccessibilitySettings> {
                AccessibilitySettings(onBack = { navigator.goBack() })
            }
            entry<Screen.LanguageSettings> {
                me.lampu.lampcord.shared.ui.settings.LanguageSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.PrivacySettings> {
                PrivacySettings(onBack = { navigator.goBack() })
            }
            entry<Screen.ConnectionsSettings> {
                ConnectionsSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.QrScanSettings> {
                me.lampu.lampcord.shared.ui.settings.QrScanSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.DevicesSettings> {
                DevicesSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.VoiceSettings> {
                me.lampu.lampcord.shared.ui.settings.VoiceSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.ChatSettings> {
                ChatSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.NotificationsSettings> {
                NotificationsSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.NavigationSettings> {
                NavigationSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.GuildListSettings> {
                GuildListSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.AdvancedSettings> {
                AdvancedSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.AdditionalSettings> {
                AdditionalSettings(onBack = { navigator.goBack() })
            }
            entry<Screen.UpdatesSettings> {
                me.lampu.lampcord.shared.ui.settings.UpdatesSettingsScreen(
                    onBack = { navigator.goBack() },
                    onOpenDetails = { navigator.navigate(Screen.UpdateDetails) },
                )
            }
            entry<Screen.UpdateDetails> {
                me.lampu.lampcord.shared.ui.settings.UpdateDetailsScreen(
                    onBack = { navigator.goBack() },
                )
            }
            entry<Screen.AboutSettings> {
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                SettingsSubScreen(title = "About", onNavigateBack = { navigator.goBack() }) {
                    AboutContent(version = me.lampu.lampcord.shared.update.APP_VERSION, onOpenUrl = { uriHandler.openUri(it) })
                }
            }
            entry<Screen.DevToolsSettings> {
                me.lampu.lampcord.shared.ui.settings.DevToolsSettingsScreen(onBack = { navigator.goBack() })
            }
            entry<Screen.EasterEgg> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("?", style = MaterialTheme.typography.displayLarge)
                        Text("The mysterious tab.", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = {
                            navigationStore.isSettingsVisible = true
                            navigator.navigate(Screen.Settings)
                        }) {
                            Text(stringResource(Res.string.password_manager_open_settings))
                        }
                    }
                }
            }
            entry<Screen.ServerSettings> {
                Box(Modifier.fillMaxSize()) {
                    ServerSettings(onDismiss = { navigationStore.isServerSettingsVisible = false })
                }
            }
            entry<Screen.ChannelSettings> {
                Box(Modifier.fillMaxSize()) {
                    ChannelSettingsScreen(onDismiss = { navigationStore.closeChannelSettings() })
                }
            }
            entry<Screen.Pins> {
                Box(Modifier.fillMaxSize()) {
                    PinnedMessagesScreen(onDismiss = { navigationStore.isPinsVisible = false })
                }
            }

            entry<Screen.ChannelsAndRoles> {
                val guild = navigationStore.selectedGuild
                Box(Modifier.fillMaxSize()) {
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = {
                                    Column {
                                        Text("Channels & Roles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        guild?.name?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                },
                                navigationIcon = {
                                    IconButton(onClick = { navigationStore.isChannelsAndRolesVisible = false }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack(), "Back")
                                    }
                                }
                            )
                        }
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            me.lampu.lampcord.shared.ui.components.guilds.ChannelsAndRoles()
                        }
                    }
                }
            }
            entry<Screen.ThemeEditor> { screen: Screen.ThemeEditor ->
                Box(Modifier.fillMaxSize()) {
                    ThemeEditorScreen(themeJson = screen.themeJson, onBack = { navigator.goBack() })
                }
            }
        }
    )

    // Material role mapping for the mobile shell: chat uses the M3
    // background, side panels use the container ladder.
    val lightPanelColor = MaterialTheme.colorScheme.surfaceContainer
    val darkPanelColor = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val chatBackground = MaterialTheme.colorScheme.background
    val memberHeaderColor = MaterialTheme.colorScheme.surfaceContainer

    val settingsContainerColor = MaterialTheme.colorScheme.surfaceContainerLow

    val activePanelColor = remember(currentRoute, panelState.progress, lightPanelColor, darkPanelColor, chatBackground, memberHeaderColor, settingsContainerColor, isSettingsRoute) {
        if (currentRoute == Screen.Chat) {
            val progress = panelState.progress
            val absProgress = kotlin.math.abs(progress).coerceIn(0f, 1f)

            if (progress > 0) {
                androidx.compose.ui.graphics.lerp(chatBackground, lightPanelColor, absProgress)
            } else if (progress < 0) {
                androidx.compose.ui.graphics.lerp(chatBackground, memberHeaderColor, absProgress)
            } else {
                chatBackground
            }
        } else if (isSettingsRoute) {
            settingsContainerColor
        } else {
            darkPanelColor
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(activePanelColor)
    ) {
        DiscordPanels(
            state = panelState,
            // Panels fill the full screen height so each panel's own background
            // determines the status-bar area; individual panels apply their own
            // status-bar insets (Sidebar, ChannelHeader, MemberList, screens).
            modifier = Modifier
                .fillMaxSize(),
            swipeToStartEnabled = isChat && !navigationStore.isBubble,
            swipeToEndEnabled = isChat && !navigationStore.isBubble && !Settings.shared.swipeToReplyEnabled,
            startPanel = {
                if (isChat) {
                    // The You bar lives inside the channel list panel, so the
                    // chat panel overlaps it instead of dismissing it, and it is
                    // always present with no enter/exit animation.
                    val privateChannels by guildStore.privateChannels.collectAsState()
                    val readStates by readStateStore.readStates.collectAsState()
                    val dmMentionCount = remember(privateChannels, readStates) {
                        privateChannels.sumOf { readStates[it.id]?.mention_count ?: 0 }
                    }
                    // The Metrolist-style top bar lives inside the channel list
                    // panel so it slides away with it; it replaces the in-list
                    // DM/server header, which hides itself when enabled.
                    val topBarEnabled = settingsStore.mobileTopBar
                    val topBarGuilds by guildStore.guilds.collectAsState()
                    val topBarTitle = navigationStore.selectedGuild?.let { selected ->
                        topBarGuilds.find { it.id == selected.id }?.name ?: selected.name
                    } ?: if (
                        navigationStore.isFavoritesSelected &&
                        me.lampu.lampcord.shared.settings.Settings.shared.favoritesServerEnabled
                    ) {
                        "Favorites"
                    } else {
                        "Direct Messages"
                    }
                    val topBarScrollBehavior = if (topBarEnabled) {
                        TopAppBarDefaults.enterAlwaysScrollBehavior()
                    } else {
                        null
                    }
                    Column(Modifier.fillMaxSize()) {
                        if (topBarEnabled && topBarScrollBehavior != null) {
                            MobileTopBar(
                                title = topBarTitle,
                                isGuildHeader = navigationStore.selectedGuild != null,
                                currentUser = currentUser,
                                onHeaderClick = {
                                    if (navigationStore.selectedGuild != null) {
                                        navigationStore.isServerMenuVisible = true
                                    }
                                },
                                showNotifications = !settingsStore.showNavMentions,
                                onOpenNotifications = { navigator.navigate(Screen.Mentions) },
                                onOpenProfile = {
                                    if (tokenStore.getAccounts().size > 1) {
                                        showUserStatusSheet = true
                                    } else {
                                        navigator.navigate(Screen.You)
                                    }
                                },
                                onLongPressProfile = { showUserStatusSheet = true },
                                scrollBehavior = topBarScrollBehavior
                            )
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(
                                    if (topBarScrollBehavior != null) {
                                        Modifier.nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (topBarEnabled) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                                    else Modifier
                                )
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                Sidebar()
                                if (settingsStore.useYouBar) ChannelListYouBar(
                                    currentUser = currentUser,
                                    currentRoute = currentRoute,
                                    presenceStore = presenceStore,
                                    settingsStore = settingsStore,
                                    navigationStore = navigationStore,
                                    navigator = navigator,
                                    haptic = haptic,
                                    panelState = panelState,
                                    dmMentionCount = dmMentionCount,
                                    backgroundUnreadCount = backgroundUnreadCount,
                                    onOpenProfile = {
                                        if (tokenStore.getAccounts().size > 1) {
                                            showUserStatusSheet = true
                                        } else {
                                            navigator.navigate(Screen.You)
                                        }
                                    },
                                    onLongPressProfile = { showUserStatusSheet = true }
                                )
                            }
                        }
                    }
                }
            },
            endPanel = {
                    if (isChat) {
                        MemberList(
                            overlapping = true,
                            onBack = { panelState.close() }
                        )
                    }
                },
                centerPanel = {
                    Box(Modifier.fillMaxSize()) {
                        val currentEntry = entries.lastOrNull()
                        if (currentEntry != null) {
                            val previousEntryState = remember { mutableStateOf(currentEntry) }
                            val lastEntryState = remember { mutableStateOf(currentEntry) }
                            val stackSizeState = remember { mutableIntStateOf(entries.size) }
                            val isPopState = remember { mutableStateOf(false) }
                            if (currentEntry.contentKey != lastEntryState.value.contentKey) {
                                previousEntryState.value = lastEntryState.value
                                isPopState.value = entries.size < stackSizeState.value
                                lastEntryState.value = currentEntry
                                stackSizeState.value = entries.size
                            }
                            val routeKey = currentEntry.contentKey.toString()
                            val prevKey = previousEntryState.value.contentKey.toString()
                            val disableMotion = me.lampu.lampcord.shared.settings.Settings.shared.reduceMotion ||
                                routeKey.contains("You") || prevKey.contains("You")

                            me.lampu.lampcord.shared.ui.navigation.PredictiveNavigationContent(
                                targetState = currentEntry,
                                previousState = previousEntryState.value,
                                backEnabled = navigator.canGoBack,
                                onBack = { navigator.goBack() },
                                modifier = Modifier.fillMaxSize(),
                                isPop = isPopState.value,
                                motionEnabled = !disableMotion,
                            ) { entry ->
                                entry.Content()
                            }
                        }

                        if (panelState.currentValue != DiscordPanelValue.Center) {
                            Box(
                                modifier = Modifier
                                    .zIndex(1f)
                                    .fillMaxSize()
                                    .clickableCursor(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { panelState.close() },
                                    )
                            )
                        }
                    }
                }
            )


            val navItems = remember(
                settingsStore.navTabsOrderJson,

                settingsStore.showNavHome,
                settingsStore.showNavDm,
                settingsStore.showNavSearch,
                settingsStore.showNavMentions,
                settingsStore.showNavSettings,
                settingsStore.mobileTopBar
            ) {
                val defaultOrder = listOf("home", "dm", "search", "mentions", "you")
                val order = runCatching {
                    settingsStore.navTabsOrderJson.removeSurrounding("[", "]").split(",").map { it.trim().removeSurrounding("\"") }
                }.getOrDefault(defaultOrder)

                val normalizedOrder = order
                    .map { if (it == "settings") "you" else it }
                    .filter { it != "friends" }
                    .let { list -> defaultOrder.filter { it in list } + defaultOrder.filter { it !in list } }

                val items = normalizedOrder.mapNotNull { key ->
                    when (key) {
                        "home" -> if (settingsStore.showNavHome) BottomNavItem("home", Screen.Chat) else null
                        "dm" -> if (settingsStore.showNavDm) BottomNavItem("dm", Screen.Chat) else null
                        "search" -> if (settingsStore.showNavSearch) BottomNavItem("search", Screen.GlobalSearch) else null
                        "mentions" -> if (settingsStore.showNavMentions) BottomNavItem("mentions", Screen.Mentions) else null
                        // The top bar's profile action replaces the You tab.
                        "you" -> if (settingsStore.showNavSettings && !settingsStore.mobileTopBar) {
                            BottomNavItem("you", Screen.You)
                        } else null
                        else -> null
                    }
                }.let { list ->
                    // DMs should always appear before Home when both are enabled.
                    val dmIndex = list.indexOfFirst { it.key == "dm" }
                    val homeIndex = list.indexOfFirst { it.key == "home" }
                    if (dmIndex != -1 && homeIndex != -1 && dmIndex > homeIndex) {
                        val mutable = list.toMutableList()
                        val dmItem = mutable.removeAt(dmIndex)
                        mutable.add(mutable.indexOfFirst { it.key == "home" }, dmItem)
                        mutable
                    } else list
                }

                if (items.isEmpty()) listOf(BottomNavItem("easter", Screen.EasterEgg)) else items
            }

            if (isTabRoute && navBarVisibleAmount > 0.001f) {
                val showDmTab = settingsStore.showNavDm
                val navItemSelected: (BottomNavItem) -> Boolean = { item ->
                    when (item.key) {
                        "home" -> currentRoute == Screen.Chat && if (showDmTab) {
                            navigationStore.selectedGuild != null || navigationStore.isFavoritesSelected
                        } else true
                        "dm" -> currentRoute == Screen.Chat && !navigationStore.isFavoritesSelected && navigationStore.selectedGuild == null
                        "search" -> currentRoute == Screen.GlobalSearch
                        "mentions" -> currentRoute == Screen.Mentions
                        "you" -> currentRoute == Screen.You
                        else -> false
                    }
                }
                val onNavItemClick: (BottomNavItem) -> Unit = { item ->
                    when (item.key) {
                        "home" -> {
                            if (showDmTab) {
                                val lastGuild = navigationStore.lastSelectedGuild
                                if (lastGuild != null) {
                                    navigationStore.selectGuild(lastGuild) { gatewayManager.sendSubscription(it) }
                                } else {
                                    navigationStore.selectHome()
                                }
                            } else {
                                navigationStore.selectHome()
                            }
                            navigator.navigate(Screen.Chat)
                        }
                        "dm" -> {
                            navigationStore.selectHome()
                            navigator.navigate(Screen.Chat)
                        }
                        "search" -> navigator.navigate(Screen.GlobalSearch)
                        "mentions" -> navigator.navigate(Screen.Mentions)
                        "you" -> {
                            if (suppressYouNavClick) {
                                suppressYouNavClick = false
                            } else if (tokenStore.getAccounts().size > 1) {
                                showUserStatusSheet = true
                            } else {
                                navigator.navigate(Screen.You)
                            }
                        }
                    }
                }
                val navIcon: @Composable (BottomNavItem, Boolean) -> Unit = { item, selected ->
                    if (item.key == "you") {
                        val me = currentUser
                        BadgedBox(
                            badge = {
                                if (backgroundUnreadCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text(if (backgroundUnreadCount > 99) "99+" else backgroundUnreadCount.toString())
                                    }
                                }
                            }
                        ) {
                            if (me != null) {
                                AvatarWithDecoration(
                                    avatarUrl = CdnUrls.getUserAvatarUrl(me.id, me.avatar, 64),
                                    decorationData = if (Settings.shared.showAvatarDecorations) me.avatar_decoration_data else null,
                                    size = 24.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle(),
                                    contentDescription = item.key,
                                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    } else {
                        val showAsServersTab = item.key == "home" && settingsStore.showNavDm
                        me.lampu.lampcord.shared.ui.icons.PackIcon(
                            assetName = when (item.key) {
                                "home" -> if (showAsServersTab) "DomainIcon" else "HomeIcon"
                                "dm" -> "ChatIcon"
                                "search" -> "MagnifyingGlassIcon"
                                "mentions" -> "BellIcon"
                                else -> "UserIcon"
                            },
                            fallback = when (item.key) {
                                "home" -> if (showAsServersTab) {
                                    if (selected) Icons.Filled.Domain() else Icons.Rounded.Domain()
                                } else if (selected) {
                                    Icons.Filled.Home()
                                } else {
                                    Icons.Rounded.Home()
                                }
                                "dm" -> if (selected) Icons.Filled.ChatBubble() else Icons.Rounded.ChatBubble()
                                "search" -> Icons.Filled.Search()
                                "mentions" -> if (selected) Icons.Filled.Notifications() else Icons.Rounded.Notifications()
                                else -> Icons.Rounded.AccountCircle()
                            },
                            contentDescription = item.key,
                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                if (settingsStore.useYouBar) {
                    // The You bar replaces the navigation bar inside the sidebar;
                    // the horizontal guild bar still floats above it.
                    if (settingsStore.horizontalGuildBar) {
                        val youBarBottomOffset = maxOf(16.dp, bottomInset) + 56.dp + 8.dp
                        FloatingGuildBar(
                            onAddServer = { showFloatingAddServer = true },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = youBarBottomOffset)
                                .graphicsLayer {
                                    translationY = (1f - navBarVisibleAmount) * 120.dp.toPx()
                                    alpha = navBarVisibleAmount
                                }
                        )
                    }
                } else {
                    // The navigation bar and the optional horizontal guild bar
                    // stacked above it slide down and fade out together.
                    val showHorizontalGuildBar = settingsStore.horizontalGuildBar
                    val navColumnHeight = if (settingsStore.floatingNavBar) 80.dp + bottomInset else navBarHeight
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationY = (1f - navBarVisibleAmount) *
                                    (navColumnHeight + if (showHorizontalGuildBar) 72.dp else 0.dp).toPx()
                                alpha = navBarVisibleAmount
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (showHorizontalGuildBar) {
                            FloatingGuildBar(
                                onAddServer = { showFloatingAddServer = true },
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        if (settingsStore.floatingNavBar) {
                            me.lampu.lampcord.shared.ui.components.FloatingNavigation(
                                items = navItems.map { item ->
                                    me.lampu.lampcord.shared.ui.components.FloatingNavItem(
                                        key = item.key,
                                        label = when (item.key) {
                                            "home" -> if (settingsStore.showNavDm) "Servers" else "Home"
                                            "dm" -> "Messages"
                                            "search" -> "Search"
                                            "mentions" -> "Mentions"
                                            "you" -> "You"
                                            else -> item.key.replaceFirstChar { it.uppercase() }
                                        },
                                        icon = { selected -> navIcon(item, selected) },
                                        modifier = if (item.key == "you") {
                                            Modifier.pointerInput(Unit) {
                                                awaitEachGesture {
                                                    awaitFirstDown(requireUnconsumed = false)
                                                    suppressYouNavClick = false
                                                    val releasedInTime = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                                        do { val event = awaitPointerEvent(PointerEventPass.Final) } while (event.changes.any { it.pressed })
                                                        true
                                                    }
                                                    if (releasedInTime == null) {
                                                        showUserStatusSheet = true
                                                        suppressYouNavClick = true
                                                        do { val event = awaitPointerEvent(PointerEventPass.Final) } while (event.changes.any { it.pressed })
                                                    }
                                                }
                                            }
                                        } else Modifier
                                    )
                                },
                                selectedKey = navItems.firstOrNull { navItemSelected(it) }?.key,
                                onSelect = { key -> navItems.firstOrNull { it.key == key }?.let(onNavItemClick) },
                                navigationVisible = navBarVisibleAmount > 0.001f,
                                showLabels = !settingsStore.slimNavBar,
                                separateKey = "search",
                                modifier = Modifier
                            )
                        } else if (settingsStore.slimNavBar) {
                            NavigationBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                                containerColor = MaterialTheme.colorScheme.background,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                navItems.forEach { item ->
                                    val selected = navItemSelected(item)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { onNavItemClick(item) },
                                        icon = { navIcon(item, selected) },
                                        label = null,
                                        alwaysShowLabel = false
                                    )
                                }
                            }
                        } else {
                            NavigationBar(
                                modifier = Modifier
                                    .fillMaxWidth(),
                                containerColor = MaterialTheme.colorScheme.background,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                navItems.forEach { item ->
                                    val selected = navItemSelected(item)
                                    NavigationBarItem(
                                        selected = selected,
                                        modifier = if (item.key == "you") {
                                            Modifier.pointerInput(Unit) {
                                                awaitEachGesture {
                                                    awaitFirstDown(requireUnconsumed = false)
                                                    suppressYouNavClick = false
                                                    val releasedInTime = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                                        do {
                                                            val event = awaitPointerEvent(PointerEventPass.Final)
                                                        } while (event.changes.any { it.pressed })
                                                        true
                                                    }
                                                    if (releasedInTime == null) {
                                                        showUserStatusSheet = true
                                                        suppressYouNavClick = true
                                                        do {
                                                            val event = awaitPointerEvent(PointerEventPass.Final)
                                                        } while (event.changes.any { it.pressed })
                                                    }
                                                }
                                            }
                                        } else Modifier,
                                        onClick = { onNavItemClick(item) },
                                        icon = { navIcon(item, selected) },
                                        label = {
                                            Text(
                                                when (item.key) {
                                                    "home" -> if (settingsStore.showNavDm) "Servers" else "Home"
                                                    "dm" -> "Messages"
                                                    "search" -> "Search"
                                                    "mentions" -> "Mentions"
                                                    "you" -> "You"
                                                    else -> item.key.replaceFirstChar { it.uppercase() }
                                                }
                                            )
                                        },
                                        alwaysShowLabel = true
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showFloatingAddServer) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                ) {
                    AddServerPage(
                        onBack = { showFloatingAddServer = false },
                        onJoined = { joined ->
                            guildStore.joinCompleted(joined)
                            haptic.performIfEnabled(HapticFeedbackType.LongPress)
                            showFloatingAddServer = false
                        }
                    )
                }
            }


            // One always-enabled root handler owns every back decision. Screens that
            // have their own transient back state register an interceptor so that
            // back is never routed to a stale handler during a screen transition.
            PlatformRootBackHandler(
                enabled = true,
                onBack = {
                    when {
                        navigationStore.backInterceptor.handleBack() -> true

                        navigationStore.isQuickSwitcherVisible -> {
                            navigationStore.isQuickSwitcherVisible = false
                            true
                        }
                        navigationStore.forwardingMessage != null -> {
                            navigationStore.forwardingMessage = null
                            true
                        }
                        navigationStore.isMediaPickerVisible -> {
                            navigationStore.isMediaPickerVisible = false
                            true
                        }
                        navigationStore.isAttachmentViewerVisible -> {
                            navigationStore.closeAttachmentViewer()
                            true
                        }
                        navigationStore.isMemberListModalVisible -> {
                            navigationStore.isMemberListModalVisible = false
                            true
                        }
                        navigationStore.isEmojiPickerVisible -> {
                            navigationStore.isEmojiPickerVisible = false
                            true
                        }
                        navigationStore.pendingInvite != null -> {
                            navigationStore.pendingInvite = null
                            true
                        }
                        navigationStore.selectedGuildOnboarding != null -> {
                            navigationStore.selectedGuildOnboarding = null
                            true
                        }
                        profileStore.isProfileLoading || profileStore.selectedProfile != null -> {
                            profileStore.selectedProfile = null
                            profileStore.isProfileExpanded = false
                            profileStore.isProfileLoading = false
                            true
                        }
                        showUserStatusSheet -> {
                            showUserStatusSheet = false
                            true
                        }
                        showCustomStatusDialog -> {
                            showCustomStatusDialog = false
                            true
                        }
                        showAddAccountDialog -> {
                            showAddAccountDialog = false
                            true
                        }
                        navigationStore.isNotificationsSettingsVisible -> {
                            navigationStore.isNotificationsSettingsVisible = false
                            true
                        }
                        navigationStore.isThreadPanelVisible -> {
                            navigationStore.isThreadPanelVisible = false
                            true
                        }
                        navigationStore.selectedThread != null -> {
                            navigationStore.selectedThread = null
                            true
                        }
                        navigationStore.isChannelsAndRolesVisible -> {
                            navigationStore.isChannelsAndRolesVisible = false
                            true
                        }
                        navigationStore.channelSettingsChannel != null -> {
                            navigationStore.closeChannelSettings()
                            true
                        }
                        navigationStore.isPinsVisible -> {
                            navigationStore.isPinsVisible = false
                            true
                        }
                        navigationStore.isServerSettingsVisible -> {
                            navigationStore.isServerSettingsVisible = false
                            true
                        }
                        navigationStore.isServerMenuVisible -> {
                            navigationStore.isServerMenuVisible = false
                            true
                        }
                        navigationStore.isAddFriendVisible -> {
                            navigationStore.isAddFriendVisible = false
                            true
                        }
                        navigationStore.isSearchVisible -> {
                            navigationStore.isSearchVisible = false
                            true
                        }
                        navigationStore.isSettingsVisible -> {
                            closeSettings()
                            true
                        }
                        panelState.currentValue == DiscordPanelValue.End -> {
                            panelState.close()
                            true
                        }
                        navigator.canGoBack -> {
                            navigator.goBack()
                            true
                        }
                        isChat && panelState.currentValue == DiscordPanelValue.Center -> {
                            panelState.openStart()
                            true
                        }
                        else -> false
                    }
                },
                onExit = onExitApp,
            )
    }

    if (navigationStore.isThreadPanelVisible) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(10f)
                .statusBarsPadding(),
            color = MaterialTheme.colorScheme.surface
        ) {
            ThreadPanel(onDismiss = { navigationStore.isThreadPanelVisible = false })
        }
    }

    if (navigationStore.isAttachmentViewerVisible) {
        AttachmentViewer(
            items = navigationStore.attachmentViewerItems,
            selectedIndex = navigationStore.attachmentViewerIndex,
            onIndexChange = { navigationStore.attachmentViewerIndex = it },
            onDismiss = { navigationStore.closeAttachmentViewer() }
        )
    }

    if (profileStore.isProfileLoading || profileStore.selectedProfile != null) {
        val sheetState = rememberDiscordSheetState()

        DiscordBottomSheet(
            fillHeight = true,
            fullBleed = true,
            dragHandle = {},
            onDismissRequest = {
                profileStore.selectedProfile = null
                profileStore.isProfileExpanded = false
                profileStore.isProfileLoading = false
            },
            sheetState = sheetState,
        ) {
            val p = profileStore.selectedProfile
            val cardShape = RoundedCornerShape(
                topStart = DiscordSheetCornerRadius,
                topEnd = DiscordSheetCornerRadius
            )

            Box(Modifier.fillMaxSize()) {
                val cardLayout = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxHeight(0.9f)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                Box(
                    modifier = cardLayout
                        .clip(cardShape)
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
                            modifier = Modifier.fillMaxSize(),
                            isExpanded = true,
                            fillAvailableHeight = true
                        )
                    }
                }

                if (p != null) {
                    val frameSku = remember(p) {
                        ProfileCollectibles.frameSku(p.user_profile, p.guild_member_profile)
                    }
                    val frameProduct = frameSku?.let { profileStore.getFrame(it) }
                    if (Settings.shared.showProfileFrames) frameProduct?.let { product ->
                        Box(modifier = cardLayout) {
                            ProfileFrameOverlay(
                                product = product,
                                modifier = Modifier.matchParentSize(),
                                railTop = profileBannerHeight(0.dp, true, null, 0f),
                                showBottom = false
                            )
                        }
                    }
                }

                Box(modifier = cardLayout) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.65f))
                    )
                }
            }
        }
    }

    if (showUserStatusSheet) {
        UserStatusBottomSheet(
            onDismiss = { showUserStatusSheet = false },
            onSwitchAccount = { account, unread ->
                if (sessionManager.switchAccountById(account.userId)) {
                    if (unread != null) {
                        channelNavigator.navigateToChannel(unread.latestChannelId, unread.latestGuildId)
                    } else {
                        navigationStore.pendingOpenServerList = true
                    }
                }
            },
            onOpenProfile = { navigator.navigate(Screen.You) },
            onSetCustomStatus = { showCustomStatusDialog = true },
            onAddAccount = { showAddAccountDialog = true }
        )
    }

    if (showCustomStatusDialog) {
        CustomStatusDialog(
            initialText = settingsStore.userSettings?.custom_status?.text ?: "",
            onDismiss = { showCustomStatusDialog = false },
            onSave = { text ->
                scope.launch {
                    presenceStore.updateCustomStatus(text.ifBlank { null })
                    showCustomStatusDialog = false
                }
            }
        )
    }

    if (showAddAccountDialog) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showAddAccountDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface
            ) {
                me.lampu.lampcord.shared.ui.LoginScreen(onBack = { showAddAccountDialog = false }, onLoginSuccess = { showAddAccountDialog = false })
            }
        }
    }

    if (navigationStore.isServerMenuVisible) {
        navigationStore.selectedGuild?.let { guild ->
            val sheetState = rememberDiscordSheetState()
            ServerBottomSheet(
                guild = guild,
                onDismiss = { navigationStore.isServerMenuVisible = false },
                sheetState = sheetState
            )
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        GlobalSnackbarHost(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 96.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MainBaseplateContent(
    navigationStore: NavigationStore,
    profileStore: ProfileStore,
    presenceStore: PresenceStore,
    settingsStore: SettingsStore,
    voiceStore: VoiceStore,
    allUsers: Map<String, me.lampu.lampcord.shared.model.User>,
    currentUser: me.lampu.lampcord.shared.model.User?,
    panelState: DiscordPanelsState,
    activeChannel: me.lampu.lampcord.shared.model.Channel?
) {
    key(navigationStore.selectedGuild?.id ?: "home") {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (activeChannel != null || navigationStore.isChannelsAndRolesVisible) {
                        val isMobilePlatform = me.lampu.lampcord.shared.utils.getPlatformName() in listOf("android", "ios")
                        val canOpenMemberListAction = activeChannel != null &&
                                !navigationStore.isChannelsAndRolesVisible &&
                                activeChannel.type != 15 &&
                                (isMobilePlatform || settingsStore.mobileShowMemberListButton)
                        val canToggleMemberListButton = settingsStore.mobileShowMemberListButton &&
                                !isMobilePlatform &&
                                activeChannel != null &&
                                !navigationStore.isChannelsAndRolesVisible &&
                                activeChannel.type != 15
                        val memberListVisible = panelState.currentValue == DiscordPanelValue.End
                        ChannelHeader(
                            channel = if (navigationStore.isChannelsAndRolesVisible) null else activeChannel,
                            navigationStore = navigationStore,
                            userStore = koinInject(),
                            presenceStore = presenceStore,
                            settingsStore = settingsStore,
                            voiceStore = voiceStore,
                            onNavigationClick = if (!navigationStore.isBubble && settingsStore.mobileShowChannelListButton) {
                                {
                                    when {
                                        navigationStore.selectedThread != null -> navigationStore.selectedThread = null
                                        navigationStore.isChannelsAndRolesVisible -> navigationStore.isChannelsAndRolesVisible = false
                                        else -> panelState.openStart()
                                    }
                                }
                            } else null,
                            onTitleClick = if (canOpenMemberListAction) {
                                { if (memberListVisible) panelState.close() else panelState.openEnd() }
                            } else null,
                            showMemberListToggle = canToggleMemberListButton,
                            isMemberListVisible = memberListVisible,
                            windowInsets = TopAppBarDefaults.windowInsets,
                        )
                    }
                }
            ) { padding ->
                val quickSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                val quickEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

                AnimatedContent(
                    targetState = activeChannel?.id
                        ?: if (navigationStore.isChannelsAndRolesVisible) "roles" else "none",
                    transitionSpec = {
                        if (me.lampu.lampcord.shared.settings.Settings.shared.reduceMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(quickEffectsSpec) + slideInHorizontally(quickSpatialSpec) { it / 8 }).togetherWith(
                                fadeOut(quickEffectsSpec) + slideOutHorizontally(quickSpatialSpec) { -it / 8 }
                            )
                        }
                    },
                    modifier = Modifier
                        .padding(top = padding.calculateTopPadding(), bottom = 0.dp)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                    label = "MainContentTransition"
                ) { target ->
                    Box(Modifier.fillMaxSize()) {
                        if (activeChannel != null && target == activeChannel.id) {
                            val isVoice = activeChannel.type == 2 || activeChannel.type == 13
                            if (isVoice && !voiceStore.isVoiceChatTextVisible) {
                                VoiceArea(activeChannel)
                            } else {
                                val density = LocalDensity.current
                                var composerHeightPx by remember { mutableStateOf(0) }
                                val composerBottomPadding = with(density) { composerHeightPx.toDp() }
                                val keyboardSheetMinHeight = LocalCustomKeyboardGeometry.current.minimum
                                val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
                                val navBottomDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
                                val customPickerVisible = navigationStore.isCustomKeyboardPickerVisible
                                val mobileFloatingBottom = when {
                                    customPickerVisible -> keyboardSheetMinHeight
                                    imeBottom > 0.dp -> imeBottom
                                    else -> navBottomDp
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                ) {
                                    DmCallStage(activeChannel)
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (activeChannel.type == 15 && navigationStore.selectedThread == null) {
                                            ForumPostList()
                                        } else {
                                            ChatArea(
                                                modifier = Modifier.fillMaxSize(),
                                                bottomContentPadding = composerBottomPadding + 10.dp
                                            )
                                        }
                                        if (!(activeChannel.type == 15 && navigationStore.selectedThread == null)) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                            ) {
                                                // TSX ChatInputScrimGradient: the scrim
                                                // extends 56dp above the pill and is fully
                                                // opaque at the bottom so messages can't show
                                                // through around the composer.
                                                val scrimColor = MaterialTheme.colorScheme.surface
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .height(navBottomDp)
                                                        .background(scrimColor)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .padding(bottom = navBottomDp)
                                                        .height((composerBottomPadding - navBottomDp).coerceAtLeast(0.dp))
                                                        .background(
                                                            Brush.verticalGradient(
                                                                0f to scrimColor.copy(alpha = 0f),
                                                                0.55f to scrimColor.copy(alpha = 0.98f),
                                                                1f to scrimColor
                                                            )
                                                        )
                                                )
                                                ChatInputBar(
                                                    channel = activeChannel,
                                                    modifier = Modifier.align(Alignment.BottomCenter),
                                                    onHeightChanged = { height -> composerHeightPx = height }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (target == "roles") {
                            me.lampu.lampcord.shared.ui.components.guilds.ChannelsAndRoles()
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                repeat(6) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        me.lampu.lampcord.shared.ui.components.ShimmerBox(
                                            modifier = Modifier.size(40.dp),
                                            shape = CircleShape
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                            me.lampu.lampcord.shared.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(0.35f).height(14.dp),
                                                shape = RoundedCornerShape(7.dp)
                                            )
                                            me.lampu.lampcord.shared.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(if (it % 2 == 0) 0.9f else 0.7f).height(12.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            me.lampu.lampcord.shared.ui.components.ShimmerBox(
                                                modifier = Modifier.fillMaxWidth(if (it % 2 == 0) 0.75f else 0.55f).height(12.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BoxScope.ChannelListYouBar(
    currentUser: me.lampu.lampcord.shared.model.User?,
    currentRoute: Screen,
    presenceStore: PresenceStore,
    settingsStore: SettingsStore,
    navigationStore: NavigationStore,
    navigator: Navigator,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    panelState: DiscordPanelsState,
    dmMentionCount: Int,
    backgroundUnreadCount: Int,
    onOpenProfile: () -> Unit,
    onLongPressProfile: () -> Unit
) {
    var swipeTotal by remember { mutableFloatStateOf(0f) }
    // TSX YouBar: a floating 56dp pill (radius 16 visual refresh,
    // 16dp side/bottom margins) over a gradient scrim
    // (YouBarFloatingShade: transparent -> MOBILE_FLOATINGBAR_BACKGROUND_SCRIM).
    val youBarBottomMargin = maxOf(16.dp, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .pointerInput(navigationStore.selectedGuild?.id) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeTotal = 0f },
                    onDragCancel = { swipeTotal = 0f },
                    onDragEnd = {
                        val threshold = 72f
                        if (swipeTotal > threshold) {
                            haptic.performIfEnabled(HapticFeedbackType.LongPress)
                            navigationStore.selectHome()
                            navigator.navigate(Screen.Chat)
                        } else if (swipeTotal < -threshold) {
                            haptic.performIfEnabled(HapticFeedbackType.LongPress)
                            navigator.navigate(Screen.Chat)
                            if (panelState.currentValue != DiscordPanelValue.Start) {
                                panelState.openStart()
                            }
                        }
                        swipeTotal = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        swipeTotal += dragAmount
                    }
                )
            }
    ) {
        val shadeColor = MaterialTheme.colorScheme.surface
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to shadeColor.copy(alpha = 0f),
                        0.45f to shadeColor.copy(alpha = 0.85f),
                        1f to shadeColor
                    )
                )
        )
        val nameplate = if (Settings.shared.showNameplates) currentUser?.collectibles?.nameplate else null
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = youBarBottomMargin)
        ) {
        val youBarInteractionSource = remember { MutableInteractionSource() }
        val youBarPressed by youBarInteractionSource.collectIsPressedAsState()
        val youBarScale by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (youBarPressed) 0.97f else 1f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "youBarScale"
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer {
                    scaleX = youBarScale
                    scaleY = youBarScale
                },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp
        ) {
        Box(Modifier.fillMaxWidth()) {
            if (nameplate != null) {
                val decoUrl = "https://cdn.discordapp.com/assets/collectibles/${nameplate.asset}img.png?passthrough=true"
                AsyncImage(
                    model = decoUrl,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alpha = 0.4f
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 72.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            val user = currentUser
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.large)
                    .combinedClickable(
                        interactionSource = youBarInteractionSource,
                        indication = null,
                        onClick = onOpenProfile,
                        onLongClick = {
                            haptic.performIfEnabled(HapticFeedbackType.LongPress)
                            onLongPressProfile()
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UsernameView(
                            name = user?.global_name ?: user?.username ?: stringResource(Res.string.lampcord_settings_nav_you),
                            style = if (Settings.shared.showDisplayNameStyles) user?.display_name_styles else null,
                            baseStyle = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        user?.primary_guild?.let {
                            Spacer(Modifier.width(4.dp))
                            ClanTagView(
                                it,
                                clickable = false,
                                containerColor = Color.White.copy(alpha = 0.12f)
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = me.lampu.lampcord.shared.ui.icons.IconsDiscord.ChevronSmallDown(),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (backgroundUnreadCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Badge(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ) {
                                Text(if (backgroundUnreadCount > 99) "99+" else backgroundUnreadCount.toString())
                            }
                        }
                    }
                    val rawStatus = presenceStore.getUserStatus(
                        user?.id ?: "",
                        user?.id,
                        settingsStore.userSettings?.status
                    )
                    val customStatusText = settingsStore.userSettings?.custom_status?.text
                    val statusLabel = customStatusText?.takeIf { it.isNotBlank() }
                        ?: when (rawStatus) {
                            "online" -> "Online"
                            "idle" -> "Idle"
                            "dnd" -> "Do Not Disturb"
                            else -> "Offline"
                        }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
            }

            val favoritesVisible = Settings.shared.favoritesServerEnabled
            val dmSelected = currentRoute == Screen.Chat &&
                navigationStore.selectedGuild == null &&
                !(navigationStore.isFavoritesSelected && favoritesVisible)
            val profileActions = buildList {
                if (settingsStore.showNavDm) add("dm")
                if (settingsStore.showNavSearch) add("search")
                add("mentions")
            }

            ButtonGroup(
                modifier = Modifier
                    .height(40.dp)
                    .animateContentSize(
                        animationSpec = if (Settings.shared.reduceMotion) snap() else spring(dampingRatio = 0.8f, stiffness = 500f)
                    ),
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                profileActions.forEachIndexed { index, action ->
                    val isFirst = index == 0
                    val isLast = index == profileActions.lastIndex
                    val onClick: () -> Unit = when (action) {
                        "dm" -> ({
                            navigationStore.isSettingsVisible = false
                            navigationStore.isSearchVisible = false
                            navigationStore.selectHome()
                            navigator.navigate(Screen.Chat)
                        })
                        "search" -> ({ navigator.navigate(Screen.GlobalSearch) })
                        else -> ({
                            navigationStore.isFriendsSelected = false
                            navigationStore.isMentionsSelected = true
                            navigator.navigate(Screen.Mentions)
                        })
                    }
                    customItem(
                        buttonGroupContent = {
                            val shapes = when {
                                profileActions.size == 1 -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                isFirst -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                isLast -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }
                            val selected = when (action) {
                                "dm" -> dmSelected
                                "search" -> currentRoute == Screen.GlobalSearch
                                else -> currentRoute == Screen.Mentions
                            }
                            ToggleButton(
                                checked = selected,
                                onCheckedChange = { onClick() },
                                shapes = shapes,
                                colors = FilledTonalToggleButtonDefaults.colors(),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.fillMaxSize().widthIn(min = 40.dp)
                            ) {
                                if (action == "dm") {
                                    BadgedBox(
                                        badge = {
                                            if (dmMentionCount > 0) {
                                                Badge { Text(if (dmMentionCount > 99) "99+" else dmMentionCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) Icons.Filled.ChatBubble() else Icons.Rounded.ChatBubble(),
                                            contentDescription = stringResource(Res.string.messages),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (action == "search") Icons.Filled.Search() else Icons.Rounded.Notifications(),
                                        contentDescription = if (action == "search") stringResource(Res.string.search) else stringResource(Res.string.mentions),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        },
                        menuContent = { menuState ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when (action) {
                                            "dm" -> stringResource(Res.string.messages)
                                            "search" -> stringResource(Res.string.search)
                                            else -> stringResource(Res.string.mentions)
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (action) {
                                            "dm" -> Icons.Rounded.ChatBubble()
                                            "search" -> Icons.Filled.Search()
                                            else -> Icons.Rounded.Notifications()
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    onClick()
                                    menuState.dismiss()
                                }
                            )
                        }
                    )
                }
            }
        }
        }
        }
        // TSX YouBarAvatar: the avatar is larger than the pill and
        // overflows it (no clipping) instead of sitting inside.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = 0.dp, y = (-6).dp)
                .size(64.dp)
        ) {
            AvatarWithDecoration(
                avatarUrl = currentUser?.avatar?.let { CdnUrls.getUserAvatarUrl(currentUser!!.id, it, 128) },
                decorationData = if (Settings.shared.showAvatarDecorations) currentUser?.avatar_decoration_data else null,
                size = 64.dp,
                modifier = Modifier.requiredSize(64.dp),
                status = presenceStore.getUserStatus(
                    currentUser?.id ?: "",
                    currentUser?.id,
                    settingsStore.userSettings?.status
                )
            )
        }
    }
    }
}

/**
 * Metrolist-style top app bar shown inside the channel list panel. It replaces
 * the in-list DM/server header: the title area opens the server menu when a
 * guild is selected.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MobileTopBar(
    title: String,
    isGuildHeader: Boolean,
    currentUser: me.lampu.lampcord.shared.model.User?,
    onHeaderClick: () -> Unit,
    showNotifications: Boolean,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onLongPressProfile: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior? = null
) {
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = androidx.compose.material3.ripple(),
                        enabled = isGuildHeader,
                        onClick = onHeaderClick
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isGuildHeader) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = me.lampu.lampcord.shared.ui.icons.IconsDiscord.ChevronSmallDown(),
                        contentDescription = "Server menu",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        actions = {
            if (showNotifications) {
                IconButton(onClick = onOpenNotifications) {
                    Icon(
                        imageVector = Icons.Rounded.Notifications(),
                        contentDescription = stringResource(Res.string.mentions)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onOpenProfile,
                        onLongClick = onLongPressProfile
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (currentUser != null) {
                    AvatarWithDecoration(
                        avatarUrl = CdnUrls.getUserAvatarUrl(currentUser.id, currentUser.avatar, 64),
                        decorationData = if (Settings.shared.showAvatarDecorations) currentUser.avatar_decoration_data else null,
                        size = 28.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle(),
                        contentDescription = null
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        scrollBehavior = scrollBehavior
    )
}
