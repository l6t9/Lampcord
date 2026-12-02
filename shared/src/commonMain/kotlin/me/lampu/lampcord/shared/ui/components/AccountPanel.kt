@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package me.lampu.lampcord.shared.ui.components

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.cancel
import me.lampu.lampcord.shared.generated.resources.deafen
import me.lampu.lampcord.shared.generated.resources.mute
import me.lampu.lampcord.shared.generated.resources.save
import me.lampu.lampcord.shared.generated.resources.settings
import me.lampu.lampcord.shared.generated.resources.status_dnd
import me.lampu.lampcord.shared.generated.resources.status_idle
import me.lampu.lampcord.shared.generated.resources.status_invisible
import me.lampu.lampcord.shared.generated.resources.status_online
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.HorizontalDivider
import me.lampu.lampcord.shared.ui.components.rememberDiscordSheetState
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.api.CdnUrls
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.PresenceStore
import me.lampu.lampcord.shared.state.ProfileStore
import me.lampu.lampcord.shared.state.SessionManager
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.voice.VoiceDevice
import me.lampu.lampcord.shared.voice.listVoiceInputDevices
import me.lampu.lampcord.shared.voice.listVoiceOutputDevices
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.kit.handCursor
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AccountPanel(
    joinedAbove: Boolean = false,
    userStore: UserStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    voiceStore: VoiceStore = koinInject(),
    presenceStore: PresenceStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    profileStore: ProfileStore = koinInject(),
    sessionManager: SessionManager = koinInject()
) {
    val currentUser by userStore.currentUser.collectAsState()
    val user = currentUser ?: return
    
    val userSettings = settingsStore.userSettings
    val scope = rememberCoroutineScope()
    
    var panelPosition by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var showStatusMenu by remember { mutableStateOf(false) }
    val isTouchPlatform = getPlatformName() == "android" || getPlatformName() == "ios"
    var showAccountPicker by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showCustomStatusDialog by remember { mutableStateOf(false) }
    
    val isMuted = voiceStore.selfMuted
    val isDeafened = voiceStore.selfDeafened

    if (showCustomStatusDialog) {
        CustomStatusDialog(
            initialText = userSettings?.custom_status?.text ?: "",
            onDismiss = { showCustomStatusDialog = false },
            onSave = { text ->
                scope.launch {
                    presenceStore.updateCustomStatus(text.ifBlank { null })
                }
                showCustomStatusDialog = false
            }
        )
    }

    val topCorner by animateDpAsState(
        targetValue = if (joinedAbove) 4.dp else 16.dp,
        animationSpec = if (Settings.shared.reduceMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "accountPanelTopCorner"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { panelPosition = it.positionInRoot() },
        shape = RoundedCornerShape(
            topStart = topCorner,
            topEnd = topCorner,
            bottomStart = 16.dp,
            bottomEnd = 16.dp
        ),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        val member = navigationStore.selectedGuild?.let { userStore.getMember(it.id, user.id) }
        val nameplate = if (Settings.shared.showNameplates) member?.collectibles?.nameplate ?: user.collectibles?.nameplate else null
        var isHovered by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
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
            if (nameplate != null) {
                val decoUrl = "https://cdn.discordapp.com/assets/collectibles/${nameplate.asset}img.png?passthrough=true"
                AsyncImage(
                    model = decoUrl,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alpha = 0.4f,
                    allowAnimation = isHovered
                )
            }

            val status = userSettings?.status ?: "online"
            val statusLabel = when (status) {
                "idle" -> stringResource(Res.string.status_idle)
                "dnd" -> stringResource(Res.string.status_dnd)
                "invisible" -> stringResource(Res.string.status_invisible)
                else -> stringResource(Res.string.status_online)
            }

            val muteLabel = if (isMuted) "Unmute" else stringResource(Res.string.mute)
            val deafenLabel = if (isDeafened) "Undeafen" else stringResource(Res.string.deafen)
            val muteIcon = if (isMuted) Icons.Filled.MicOff() else Icons.Rounded.Mic()
            val deafenIcon = if (isDeafened) Icons.Filled.HeadsetOff() else Icons.Rounded.Headphones()
            val inputDevices = remember {
                listVoiceInputDevices().ifEmpty { listOf(VoiceDevice("", "System default")) }
            }
            val outputDevices = remember {
                listVoiceOutputDevices().ifEmpty { listOf(VoiceDevice("", "System default")) }
            }
            var inputVolume by remember { mutableFloatStateOf(Settings.shared.voiceInputVolume) }
            var outputVolume by remember { mutableFloatStateOf(Settings.shared.voiceOutputVolume) }
            val settingsLabel = stringResource(Res.string.settings)

            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickableCursor { showStatusMenu = true }
                        .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val avatarUrl = member?.avatar?.let {
                        "https://cdn.discordapp.com/guilds/${navigationStore.selectedGuild?.id}/users/${user.id}/avatars/$it.png?size=160"
                    } ?: CdnUrls.getUserAvatarUrl(user.id, user.avatar, 160)

                    Box(modifier = Modifier.size(40.dp)) {
                        AvatarWithDecoration(
                            avatarUrl = avatarUrl,
                            decorationData = if (Settings.shared.showAvatarDecorations) member?.avatar_decoration_data ?: user.avatar_decoration_data ?: member?.collectibles?.avatar_decoration ?: user.collectibles?.avatar_decoration else null,
                            size = 40.dp,
                            status = status,
                            forceAnimate = true
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    val roleData = remember(member, navigationStore.selectedGuild) {
                        val m = member ?: return@remember null
                        val g = navigationStore.selectedGuild ?: return@remember null
                        val colorRole = m.getRoleColorRole(g)
                        if (colorRole != null) {
                            val primaryInt = colorRole.colors?.primary_color ?: colorRole.color
                            val gradient = if (colorRole.colors?.secondary_color != null) {
                                listOfNotNull(
                                    Color(primaryInt or 0xFF000000.toInt()),
                                    Color(colorRole.colors.secondary_color or 0xFF000000.toInt()),
                                    colorRole.colors.tertiary_color?.let { Color(it or 0xFF000000.toInt()) }
                                )
                            } else null
                            val color = if (primaryInt != 0) Color(primaryInt or 0xFF000000.toInt()) else Color.Unspecified
                            color to gradient
                        } else null
                    }
                    val roleColor = roleData?.first ?: Color.Unspecified
                    val roleGradient = roleData?.second

                    Column(modifier = Modifier.weight(1f)) {
                        UsernameView(
                            name = member?.nick ?: user.global_name ?: user.username ?: "Unknown",
                            style = if (Settings.shared.showDisplayNameStyles) member?.display_name_styles ?: user.display_name_styles else null,
                            baseStyle = MaterialTheme.typography.titleSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = if (roleColor != Color.Unspecified) roleColor else MaterialTheme.colorScheme.onSurface,
                            roleGradient = roleGradient,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            marquee = true
                        )
                    
                        val presences by presenceStore.presences.collectAsState()
                        val presence = presences[user.id]
                        val activity = presence?.activities?.firstOrNull()

                        if (activity != null) {
                            UserActivity(
                                activity = activity,
                                compact = true
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isHovered) user.username ?: statusLabel else statusLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    Icons.Rounded.ExpandMore(),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountVoiceSplitToggle(
                        icon = muteIcon,
                        label = muteLabel,
                        active = isMuted,
                        leading = true,
                        onClick = voiceStore::toggleVoiceMute,
                        deviceTitle = "Input Device",
                        volumeTitle = "Input Volume",
                        devices = inputDevices,
                        selectedDevice = Settings.shared.voiceInputDevice,
                        onSelectDevice = { Settings.shared.voiceInputDevice = it },
                        volume = inputVolume,
                        onVolumeChange = {
                            inputVolume = it
                            Settings.shared.voiceInputVolume = it
                        },
                        onOpenVoiceSettings = { navigationStore.navigateToSettings("VOICE_VIDEO") }
                    )
                    AccountVoiceSplitToggle(
                        icon = deafenIcon,
                        label = deafenLabel,
                        active = isDeafened,
                        leading = false,
                        onClick = voiceStore::toggleVoiceDeaf,
                        deviceTitle = "Output Device",
                        volumeTitle = "Output Volume",
                        devices = outputDevices,
                        selectedDevice = Settings.shared.voiceOutputDevice,
                        onSelectDevice = { Settings.shared.voiceOutputDevice = it },
                        volume = outputVolume,
                        onVolumeChange = {
                            outputVolume = it
                            Settings.shared.voiceOutputVolume = it
                        },
                        onOpenVoiceSettings = { navigationStore.navigateToSettings("VOICE_VIDEO") }
                    )
                }
                AccountPanelButton(Icons.Rounded.Settings(), settingsLabel) {
                    navigationStore.isSettingsVisible = true
                }
            }

            if (showStatusMenu && isTouchPlatform) {
                DiscordBottomSheet(
                    onDismissRequest = { showStatusMenu = false },
                    sheetState = rememberDiscordSheetState(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    dragHandle = { BottomSheetDefaults.DragHandle() }
                ) {
                    ContextMenuSheetContent(
                        items = listOf(
                            ContextMenuItem("View Profile", { Icons.Rounded.Person() }, onClick = {
                                showStatusMenu = false
                                profileStore.showProfile(user.id, navigationStore.selectedGuild?.id, panelPosition)
                            }, group = "Account"),
                            ContextMenuItem("Edit Custom Status", { Icons.Rounded.Edit() }, onClick = {
                                showStatusMenu = false
                                showCustomStatusDialog = true
                            }, group = "Account"),
                            ContextMenuItem("Switch Account", { Icons.Rounded.Groups() }, onClick = {
                                showStatusMenu = false
                                showAccountPicker = true
                            }, group = "Account"),
                            ContextMenuItem(stringResource(Res.string.settings), { Icons.Rounded.Settings() }, onClick = {
                                showStatusMenu = false
                                navigationStore.isSettingsVisible = true
                            }, group = "Account"),
                            ContextMenuItem(stringResource(Res.string.status_online), onClick = {
                                scope.launch { presenceStore.updateStatus("online") }
                                showStatusMenu = false
                            }, group = "Status"),
                            ContextMenuItem(stringResource(Res.string.status_idle), onClick = {
                                scope.launch { presenceStore.updateStatus("idle") }
                                showStatusMenu = false
                            }, group = "Status"),
                            ContextMenuItem(stringResource(Res.string.status_dnd), onClick = {
                                scope.launch { presenceStore.updateStatus("dnd") }
                                showStatusMenu = false
                            }, group = "Status"),
                            ContextMenuItem(stringResource(Res.string.status_invisible), onClick = {
                                scope.launch { presenceStore.updateStatus("invisible") }
                                showStatusMenu = false
                            }, group = "Status")
                        ),
                        header = null,
                        reactions = null,
                        onDismiss = { showStatusMenu = false },
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = showStatusMenu && !isTouchPlatform,
                onDismissRequest = { showStatusMenu = false },
                modifier = Modifier.width(220.dp)
            ) {
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Text("View Profile") },
                    onClick = {
                        showStatusMenu = false
                        profileStore.showProfile(user.id, navigationStore.selectedGuild?.id, panelPosition)
                    },
                    leadingIcon = { Icon(Icons.Rounded.Person(), null) }
                )
                
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Text("Edit Custom Status") },
                    onClick = {
                        showStatusMenu = false
                        showCustomStatusDialog = true
                    },
                    leadingIcon = { Icon(Icons.Rounded.Edit(), null) }
                )

                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Text("Switch Account") },
                    onClick = {
                        showStatusMenu = false
                        showAccountPicker = true
                    },
                    leadingIcon = { Icon(Icons.Rounded.Groups(), null) }
                )

                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Text(stringResource(Res.string.settings)) },
                    onClick = {
                        showStatusMenu = false
                        navigationStore.isSettingsVisible = true
                    },
                    leadingIcon = { Icon(Icons.Rounded.Settings(), null) }
                )
                
                HorizontalDivider()
                
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusIndicator(status = "online", size = 12.dp, borderWidth = 0.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.status_online))
                    }},
                    onClick = {
                        scope.launch { presenceStore.updateStatus("online") }
                        showStatusMenu = false
                    }
                )
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusIndicator(status = "idle", size = 12.dp, borderWidth = 0.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.status_idle))
                    }},
                    onClick = {
                        scope.launch { presenceStore.updateStatus("idle") }
                        showStatusMenu = false
                    }
                )
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusIndicator(status = "dnd", size = 12.dp, borderWidth = 0.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.status_dnd))
                    }},
                    onClick = {
                        scope.launch { presenceStore.updateStatus("dnd") }
                        showStatusMenu = false
                    }
                )
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    text = { Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusIndicator(status = "invisible", size = 12.dp, borderWidth = 0.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.status_invisible))
                    }},
                    onClick = {
                        scope.launch { presenceStore.updateStatus("invisible") }
                        showStatusMenu = false
                    }
                )
            }

            if (showAccountPicker) {
                androidx.compose.ui.window.Popup(
                    onDismissRequest = { showAccountPicker = false },
                    alignment = Alignment.BottomStart,
                    offset = IntOffset(16, (-70).dp.value.toInt()),
                    properties = androidx.compose.ui.window.PopupProperties(focusable = true)
                ) {
                    AccountPicker(
                        tokenStore = sessionManager.tokenStore,
                        userStore = userStore,
                        onAccountSelected = { account ->
                            if (account.user.id != user.id) {
                                sessionManager.switchAccount(account.token)
                            }
                            showAccountPicker = false
                        },
                        onAddAccount = {
                            showAccountPicker = false
                            showAddAccountDialog = true
                        }
                    )
                }
            }

            if (showAddAccountDialog) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showAddAccountDialog = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        me.lampu.lampcord.shared.ui.LoginScreen(onBack = { showAddAccountDialog = false }, onLoginSuccess = { showAddAccountDialog = false })
                    }
                }
            }
        }
    }
}

@Composable
fun CustomStatusDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Filled.Edit(),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Set a custom status",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "What's bubbling?",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Support for statuses is here!") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
            }
        },
        confirmButton = {
            ExpressiveTooltip(
                tooltipString = "Save changes",
                anchorPosition = TooltipAnchorPosition.End,
                content = {
                    tooltipText("Save changes")
                }
            )
            Button(
                onClick = { onSave(text) },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            ) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = {
            ExpressiveTooltip(
                tooltipString = "Close without saving",
                anchorPosition = TooltipAnchorPosition.End,
                content = {
                    tooltipText("Close without saving")
                }
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.cancel))
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = AlertDialogDefaults.TonalElevation
    )
}

@Composable
private fun AccountPanelButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
        contentColor = if (active) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(40.dp).handCursor()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AccountVoiceSplitToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    leading: Boolean,
    onClick: () -> Unit,
    deviceTitle: String,
    volumeTitle: String,
    devices: List<VoiceDevice>,
    selectedDevice: String,
    onSelectDevice: (String) -> Unit,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    onOpenVoiceSettings: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val outer = 20.dp
    val inner by animateDpAsState(
        targetValue = if (active) outer else 8.dp,
        animationSpec = if (Settings.shared.reduceMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "voiceSplitCorner"
    )
    // Each voice toggle is an independent split button: pill on the outer
    // edges of both segments, inner corner only where the chevron meets it.
    val mainShape = RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    val chevronShape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = outer, bottomEnd = outer)
    val container = if (active) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (active) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer

    Box {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                onClick = onClick,
                shape = mainShape,
                color = container,
                contentColor = content,
                modifier = Modifier.size(width = 40.dp, height = 40.dp).handCursor()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, label, modifier = Modifier.size(20.dp))
                }
            }
            Surface(
                onClick = { menuOpen = true },
                shape = chevronShape,
                color = container,
                contentColor = content,
                modifier = Modifier.size(width = 20.dp, height = 40.dp).handCursor()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown(),
                        contentDescription = "$deviceTitle options",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        val isTouchPlatform = getPlatformName() == "android" || getPlatformName() == "ios"
        if (menuOpen && isTouchPlatform) {
            DiscordBottomSheet(
                onDismissRequest = { menuOpen = false },
                sheetState = rememberDiscordSheetState(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                dragHandle = { BottomSheetDefaults.DragHandle() }
            ) {
                VoiceMenuSheetContent(
                    deviceTitle = deviceTitle,
                    volumeTitle = volumeTitle,
                    devices = devices,
                    selectedDevice = selectedDevice,
                    onSelectDevice = onSelectDevice,
                    volume = volume,
                    onVolumeChange = onVolumeChange,
                    onOpenVoiceSettings = onOpenVoiceSettings,
                    onDismiss = { menuOpen = false }
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen && !isTouchPlatform,
            onDismissRequest = { menuOpen = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            modifier = Modifier.width(280.dp)
        ) {
            Text(
                deviceTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            val deviceGroupShapes = MenuDefaults.groupShape(0, 2)
            val deviceGroupShape = RoundedCornerShape(16.dp)
            DropdownMenuGroup(
                shapes = deviceGroupShapes.copy(shape = deviceGroupShape, inactiveShape = deviceGroupShape),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                devices.forEachIndexed { index, device ->
                    DropdownMenuItem(
                        modifier = Modifier.handCursor(),
                        shape = matchMenuGroupCorners(
                            MenuDefaults.itemShape(index, devices.size).shape,
                            deviceGroupShape,
                            index,
                            devices.size
                        ),
                        text = { Text(device.name, style = MaterialTheme.typography.bodyLarge) },
                        trailingContent = if (device.id == selectedDevice) {
                            { Icon(Icons.Filled.Check(), null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        onClick = {
                            onSelectDevice(device.id)
                            menuOpen = false
                        }
                    )
                }
            }
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    "$volumeTitle ${(volume * 100f).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f
                )
            }
            val settingsGroupShapes = MenuDefaults.groupShape(1, 2)
            val settingsGroupShape = RoundedCornerShape(16.dp)
            DropdownMenuGroup(
                shapes = settingsGroupShapes.copy(shape = settingsGroupShape, inactiveShape = settingsGroupShape),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                DropdownMenuItem(
                    modifier = Modifier.handCursor(),
                    shape = matchMenuGroupCorners(
                        MenuDefaults.itemShape(0, 1).shape,
                        settingsGroupShape,
                        0,
                        1
                    ),
                    text = { Text("Voice Settings", style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(Icons.Rounded.Settings(), null) },
                    onClick = {
                        menuOpen = false
                        onOpenVoiceSettings()
                    }
                )
            }
        }
    }
}

@Composable
private fun VoiceMenuSheetContent(
    deviceTitle: String,
    volumeTitle: String,
    devices: List<VoiceDevice>,
    selectedDevice: String,
    onSelectDevice: (String) -> Unit,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    fun rowShape(index: Int, count: Int): androidx.compose.foundation.shape.RoundedCornerShape = when {
        count <= 1 -> RoundedCornerShape(28.dp)
        index == 0 -> RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        index == count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
        else -> RoundedCornerShape(6.dp)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
    ) {
        Text(
            deviceTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            devices.forEachIndexed { index, device ->
                Surface(
                    onClick = {
                        onSelectDevice(device.id)
                        onDismiss()
                    },
                    shape = rowShape(index, devices.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (device.id == selectedDevice) {
                            Icon(Icons.Filled.Check(), null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                "$volumeTitle ${(volume * 100f).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f
            )
        }
        Surface(
            onClick = {
                onDismiss()
                onOpenVoiceSettings()
            },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Settings(), null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text("Voice Settings", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun AccountVoiceToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    leading: Boolean,
    onClick: () -> Unit
) {
    val outer = 20.dp
    val inner by animateDpAsState(
        targetValue = if (active) outer else 8.dp,
        animationSpec = if (Settings.shared.reduceMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "voiceToggleCorner"
    )
    val shape = if (leading) {
        RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    } else {
        RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
    }
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (active) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (active) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(width = 44.dp, height = 40.dp).handCursor()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, label, modifier = Modifier.size(20.dp))
        }
    }
}
