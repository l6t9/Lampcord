package me.lampu.lampcord.shared.ui.components.guilds

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.copy_id
import me.lampu.lampcord.shared.generated.resources.leave_server
import me.lampu.lampcord.shared.generated.resources.mark_as_read
import me.lampu.lampcord.shared.generated.resources.server_settings
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import me.lampu.lampcord.shared.settings.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.state.rememberGuildMediaUrls
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.LocalCurrentUser
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.ChannelItem
import me.lampu.lampcord.shared.ui.components.ChannelSkeleton
import me.lampu.lampcord.shared.ui.components.VerticalScrollbar
import me.lampu.lampcord.shared.ui.components.chat.InviteDialog
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.theme.RequiemColors
import me.lampu.lampcord.shared.utils.Permission
import me.lampu.lampcord.shared.utils.PermissionHelper
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.setClipboardText
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.handCursor

@Composable
fun GuildChannelList(
    navigationStore: NavigationStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    userStore: UserStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    userGuildSettingsStore: me.lampu.lampcord.shared.state.UserGuildSettingsStore = koinInject()
) {
    val selectedGuild = navigationStore.selectedGuild
    val storeGuilds by guildStore.guilds.collectAsState()
    val guild = remember(selectedGuild, storeGuilds) {
        selectedGuild?.let { selected -> storeGuilds.firstOrNull { it.id == selected.id } ?: selected }
    }
    val currentUser = LocalCurrentUser.current
    val memberState = remember(guild?.id, currentUser?.id) {
        val guildId = guild?.id
        val userId = currentUser?.id
        if (guildId == null || userId == null) null else userStore.memberState(guildId, userId)
    }
    val member = memberState?.value
    val showHidden = settingsStore.showHiddenChannels
    // The Metrolist-style top bar replaces the in-list guild header on mobile.
    val hideGuildHeader = me.lampu.lampcord.shared.settings.Settings.shared.mobileTopBar

    val guildMedia = rememberGuildMediaUrls(
        guildId = guild?.id,
        guildIconUrl = null,
        guildBannerUrl = guild?.banner?.let {
            "https://cdn.discordapp.com/banners/${guild.id}/$it.png?size=600"
        }
    )
    val bannerUrl = guildMedia.banner
    val scrollState = rememberLazyListState()
    var isHovered by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var savedScrollIndex by remember { mutableIntStateOf(0) }
    var savedScrollOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(menuExpanded) {
        if (menuExpanded) {
            scrollState.scrollToItem(savedScrollIndex, savedScrollOffset)
        }
    }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }

    if (showLeaveDialog) {
        LeaveServerDialog(
            guildName = guild?.name ?: "this server",
            onDismiss = { showLeaveDialog = false },
            onConfirm = {
                guild?.let { g ->
                    guildStore.leaveGuild(g.id) { if (navigationStore.selectedGuild?.id == g.id) navigationStore.selectHome() }
                }
                showLeaveDialog = false
            }
        )
    }

    val alpha = remember(bannerUrl) {
        if (bannerUrl == null) 1f
        else if (scrollState.firstVisibleItemIndex > 0) 1f
        else (scrollState.firstVisibleItemScrollOffset.toFloat() / 200f).coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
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
    ) {
        val guildChannels by remember(guild?.id) {
            guild?.id?.let { guildStore.channelsForGuild(it) } ?: MutableStateFlow(emptyList())
        }.collectAsState()
        val userGuildSettings by userGuildSettingsStore.userGuildSettings.collectAsState()
        val visibleChannels = remember(guild, member, showHidden, guildChannels, userGuildSettings) {
            val g = guild
            val u = currentUser
            if (g == null) emptyList()
            else guildChannels.filter { channel ->
                if (channel.name.equals("server-hub", ignoreCase = true)) return@filter false
                if (showHidden) return@filter true

                val currentMember = member
                if (currentMember == null) return@filter true
                if (!PermissionHelper.canViewChannel(currentMember, g, channel, u?.id)) return@filter false
                val optIn = guildStore.isOptInChannelsEnabled(g.id)
                val browsableChannel = channel.type != 4 && channel.type != 14
                if (optIn && browsableChannel &&
                    !guildStore.isChannelOptedIn(g.id, channel.id, channel.parent_id)
                ) return@filter false
                true
            }
        }

        val allChannelsForThisGuild = guildChannels

        val visibleChannelIds = visibleChannels.asSequence().map { it.id }.toSet()
        val categories = allChannelsForThisGuild
            .asSequence()
            .filter { it.type == 4 }
            .filter { !it.name.equals("server-hub", ignoreCase = true) }
            .distinctBy { it.id }
            .filter { category ->
                category.id in visibleChannelIds || visibleChannels.any { it.parent_id == category.id }
            }
            .sortedBy { it.position ?: 0 }
            .toList()
        val rootChannels = visibleChannels.filter { it.parent_id == null && it.type != 4 }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.type == 2 || it.type == 13 }, { it.position ?: 0 }))

        val inviteChannel = remember(guild?.id, allChannelsForThisGuild, member, currentUser) {
            val g = guild ?: return@remember null
            val m = member
            allChannelsForThisGuild
                .filter { it.type == 0 || it.type == 2 || it.type == 5 }
                .sortedBy { it.position ?: 0 }
                .firstOrNull { channel ->
                    if (m == null) false
                    else PermissionHelper.hasPermission(m, g, channel, Permission.CREATE_INSTANT_INVITE, currentUser?.id)
                }
        }
        val canInvite = inviteChannel != null

        LazyColumn(
            state = scrollState,
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp + horizontalGuildBarOverlayPadding(settingsStore))
        ) {
            if (allChannelsForThisGuild.isEmpty() && navigationStore.selectedGuild != null) {
                items(15) {
                    ChannelSkeleton()
                }
            } else {
                if (bannerUrl != null) {
                    item {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val maxBannerHeight = 135.dp
                        val maxPx = with(density) { maxBannerHeight.toPx() }
                        val bannerAsCard = settingsStore.horizontalGuildBar
                        val collapsePx = if (bannerAsCard) {
                            when {
                                scrollState.firstVisibleItemIndex > 0 -> maxPx
                                else -> scrollState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, maxPx)
                            }
                        } else 0f
                        val targetHeight = if (!bannerAsCard) {
                            maxBannerHeight
                        } else {
                            with(density) { (maxPx - collapsePx).coerceAtLeast(0f).toDp() }
                        }
                        val bannerHeight by androidx.compose.animation.core.animateDpAsState(
                            targetValue = targetHeight,
                            animationSpec = androidx.compose.animation.core.spring(
                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                            ),
                            label = "guildBannerHeight"
                        )

                        if (!bannerAsCard) {
                            AsyncImage(
                                model = bannerUrl,
                                contentDescription = "Server Banner",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(maxBannerHeight)
                            )
                        } else {
                            val visible = bannerHeight > 1.dp || targetHeight > 1.dp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (visible) 12.dp else 0.dp, vertical = if (visible) 8.dp else 0.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(bannerHeight)
                                        .clip(RoundedCornerShape(16.dp))
                                ) {
                                    AsyncImage(
                                        model = bannerUrl,
                                        contentDescription = "Server Banner",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(maxBannerHeight)
                                    )
                                }
                            }
                        }
                    }
                }

                if (bannerUrl != null && !settingsStore.horizontalGuildBar) item { Spacer(modifier = Modifier.height(8.dp)) }



                if (!hideGuildHeader) stickyHeader(key = "guild-header") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                shape = RoundedCornerShape(0.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.Top
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            savedScrollIndex = scrollState.firstVisibleItemIndex
                                            savedScrollOffset = scrollState.firstVisibleItemScrollOffset
                                            if (getPlatformName() == "android" || getPlatformName() == "ios") {
                                                navigationStore.isServerMenuVisible = true
                                            } else {
                                                menuExpanded = true
                                            }
                                        }
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = guild?.name ?: "Guild",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        fontSize = 18.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = me.lampu.lampcord.shared.ui.icons.IconsDiscord.ChevronSmallDown(),
                                    contentDescription = "Server menu",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            ButtonGroup(
                                modifier = Modifier.height(40.dp),
                                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                customItem(
                                    buttonGroupContent = {
                                        val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                        FilledTonalButton(
                                            onClick = {
                                                navigationStore.searchScopeToChannel = false
                                                navigationStore.isSearchVisible = true
                                            },
                                            interactionSource = interactionSource,
                                            modifier = Modifier.width(44.dp).height(40.dp).animateWidth(interactionSource),
                                            shapes = ButtonDefaults.shapes(
                                                shape = if (canInvite) {
                                                    ButtonGroupDefaults.connectedLeadingButtonShape
                                                } else {
                                                    ButtonGroupDefaults.connectedTrailingButtonShape
                                                },
                                                pressedShape = if (canInvite) {
                                                    ButtonGroupDefaults.connectedLeadingButtonPressShape
                                                } else {
                                                    ButtonGroupDefaults.connectedTrailingButtonPressShape
                                                }
                                            ),
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Search(),
                                                contentDescription = "Search",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    menuContent = { menuState ->
                                        DropdownMenuItem(
                                            text = { Text("Search") },
                                            leadingIcon = { Icon(Icons.Filled.Search(), null) },
                                            onClick = {
                                                navigationStore.searchScopeToChannel = false
                                                navigationStore.isSearchVisible = true
                                                menuState.dismiss()
                                            }
                                        )
                                    }
                                )
                                if (canInvite) {
                                    customItem(
                                        buttonGroupContent = {
                                            val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                            FilledTonalButton(
                                                onClick = { showInviteDialog = true },
                                                interactionSource = interactionSource,
                                                modifier = Modifier.width(44.dp).height(40.dp).animateWidth(interactionSource),
                                                shapes = ButtonDefaults.shapes(
                                                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                                    pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                                                ),
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PersonAdd(),
                                                    contentDescription = "Invite",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        menuContent = { menuState ->
                                            DropdownMenuItem(
                                                text = { Text("Invite") },
                                                leadingIcon = { Icon(Icons.Rounded.PersonAdd(), null) },
                                                onClick = {
                                                    showInviteDialog = true
                                                    menuState.dismiss()
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }


                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(28.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                        modifier = Modifier.width(260.dp)
                    ) {
                        val g = guild
                        val u = currentUser
                        val canManageGuild = remember(g, member) {
                            if (g == null || member == null) false
                            else PermissionHelper.hasPermission(member, g, null, Permission.MANAGE_GUILD, u?.id)
                        }
                        val errorColor = MaterialTheme.colorScheme.error
                        val serverMenuItems = mutableListOf<me.lampu.lampcord.shared.ui.components.ContextMenuItem>()

                        if (g?.features?.contains("COMMUNITY") == true) {
                            serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                                "Channels & Roles",
                                { Icons.Filled.Flag() },
                                onClick = {
                                    navigationStore.isChannelsAndRolesVisible = true
                                    navigationStore.selectedChannel = null
                                    navigationStore.selectedThread = null
                                    menuExpanded = false
                                },
                                group = "Primary"
                            ))
                        }
                        serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                            stringResource(Res.string.mark_as_read),
                            { Icons.Filled.Check() },
                            onClick = {
                                g?.let { guildStore.markGuildAsRead(it.id) }
                                menuExpanded = false
                            },
                            group = "Primary"
                        ))
                        serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                            "Edit Profile",
                            { Icons.Filled.AccountCircle() },
                            onClick = {
                                navigationStore.navigateToSettings("PROFILES")
                                menuExpanded = false
                            },
                            group = "Primary"
                        ))
                        if (canInvite) {
                            serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                                "Invite to Server",
                                { Icons.Filled.PersonAdd() },
                                onClick = {
                                    showInviteDialog = true
                                    menuExpanded = false
                                },
                                group = "Primary"
                            ))
                        }
                        if (canManageGuild) {
                            serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                                stringResource(Res.string.server_settings),
                                { Icons.Filled.Settings() },
                                onClick = {
                                    navigationStore.isServerSettingsVisible = true
                                    menuExpanded = false
                                },
                                group = "Primary"
                            ))
                        }
                        serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                            stringResource(Res.string.leave_server),
                            { Icons.Filled.Logout() },
                            color = errorColor,
                            onClick = {
                                showLeaveDialog = true
                                menuExpanded = false
                            },
                            group = "Destructive"
                        ))
                        if (settingsStore.userSettings?.developer_mode == true) {
                            serverMenuItems.add(me.lampu.lampcord.shared.ui.components.ContextMenuItem(
                                stringResource(Res.string.copy_id),
                                { Icons.Filled.Dns() },
                                onClick = {
                                    g?.let { setClipboardText(it.id) }
                                    menuExpanded = false
                                },
                                group = "Developer"
                            ))
                        }

                        me.lampu.lampcord.shared.ui.components.ContextMenuDropdownContent(
                            items = serverMenuItems,
                            header = null,
                            reactions = null,
                            onDismiss = { menuExpanded = false }
                        )
                    }
                }
            }
                }

                if (guild != null && settingsStore.showChannelsAndRolesLink) {
                    item(key = "channels-and-roles") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { navigationStore.isChannelsAndRolesVisible = true }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ManageSearch(),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Channels & Roles",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Normal
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(rootChannels, key = { it.id }) { channel ->
                    Column((if (Settings.shared.reduceMotion) Modifier else Modifier.animateItem()).padding(vertical = if (settingsStore.messageSpacingMode == me.lampu.lampcord.shared.settings.MessageSpacingMode.DEFAULT) 1.dp else 0.dp)) {
                        ChannelItem(channel)
                        ChannelThreadBranch(channel, guildChannels)
                    }
                }
                
                items(categories, key = { it.id }) { category ->
                    Box(if (Settings.shared.reduceMotion) Modifier else Modifier.animateItem()) {
                        GuildCategoryItem(category, visibleChannels)
                    }
                }
            }
        }

        VerticalScrollbar(
            state = scrollState,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            isVisible = isHovered
        )

        if (showInviteDialog && inviteChannel != null) {
            InviteDialog(channel = inviteChannel, onDismiss = { showInviteDialog = false })
        }
    }
}
