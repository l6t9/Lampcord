@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.model.Guild
import me.lampu.lampcord.shared.model.GuildFolder
import me.lampu.lampcord.shared.state.*
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.baseplates.FloatingGuildUnreadDot
import me.lampu.lampcord.shared.ui.baseplates.FloatingGuildWell
import me.lampu.lampcord.shared.ui.baseplates.GuildIndicatorStyle
import me.lampu.lampcord.shared.ui.components.*
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.ui.kit.clickableCursor

private val FolderIconSize = 48.dp
private val PreviewIconSize = 20.dp
private val PreviewIconOffset = 10.dp
private val FolderCornerRadius = 16.dp

@Composable
fun FolderPreviewGrid(
    folder: GuildFolder,
    guildStore: GuildStore = koinInject()
) {
    val guilds by guildStore.guilds.collectAsState()
    val guildsInFolder = folder.guild_ids.mapNotNull { el ->
        val id = el.jsonPrimitive.contentOrNull ?: return@mapNotNull null
        guilds.find { it.id == id }
    }.take(4)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (guildsInFolder.isEmpty()) {
            Icon(
                imageVector = Icons.Filled.Folder(),
                contentDescription = folder.name ?: "Folder",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        } else {
            val fanShape = MaterialShapes.Fan.toShape()
            val size = 20.dp
            val gap = 1.dp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    FanPreviewIcon(guildsInFolder.getOrNull(0), fanShape, 270f, size)
                    FanPreviewIcon(guildsInFolder.getOrNull(1), fanShape, 0f, size)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    FanPreviewIcon(guildsInFolder.getOrNull(2), fanShape, 180f, size)
                    FanPreviewIcon(guildsInFolder.getOrNull(3), fanShape, 90f, size)
                }
            }
        }
    }
}

@Composable
private fun FanPreviewIcon(
    guild: Guild?,
    shape: androidx.compose.ui.graphics.Shape,
    rotation: Float,
    size: Dp
) {
    val iconUrl = guild?.icon?.let { "https://cdn.discordapp.com/icons/${guild.id}/$it.png?size=48" }
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (iconUrl != null) {
            AsyncImage(
                model = iconUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = -rotation },
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low
            )
        } else if (guild != null) {
            Text(
                text = guild.name?.take(1) ?: "?",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { rotationZ = -rotation }
            )
        }
    }
}

@Composable
fun GuildFolderItem(
    folder: GuildFolder,
    navigationStore: NavigationStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    userGuildSettingsStore: me.lampu.lampcord.shared.state.UserGuildSettingsStore = koinInject(),
    gatewayManager: GatewayManager = koinInject()
    , arrangeMode: Boolean = false
    , onArrangeMode: () -> Unit = {}
    , onDragStart: () -> Unit = {}
    , onDrag: (Float) -> Unit = {}
    , onDragEnd: () -> Unit = {}
    , onDragCancel: () -> Unit = {}
    , isDragging: Boolean = false
    , dragOffset: Float = 0f
    , expandAsOverlay: Boolean = false
    , overlayExpanded: Boolean = false
    , onOverlayExpandedChange: (Boolean) -> Unit = {}
    , expandAsColumn: Boolean = false
    , horizontalDrag: Boolean = false
    , tooltipAnchor: TooltipAnchorPosition = TooltipAnchorPosition.End
) {
    val canArrange = getPlatformName() == "android"
    var contextMenuRequest by remember { mutableStateOf(0) }
    val folderKey = remember(folder) {
        folder.id?.jsonPrimitive?.contentOrNull
            ?: folder.guild_ids.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString("|")
    }
    // Read straight from the preference store: its backing state is
    // observable, so folders closed by the "close other folders" option
    // recompose immediately instead of keeping stale local state.
    val persistedOpen = Settings.shared.isGuildFolderOpen(folderKey)
    val expanded = if (expandAsOverlay) overlayExpanded else persistedOpen
    var showFolderSettings by remember { mutableStateOf(false) }
    val folderColor = folder.color?.let { Color(it.toLong() or 0xFF000000L) } ?: MaterialTheme.colorScheme.primary

    val guildIds = remember(folder.guild_ids) { folder.guild_ids.mapNotNull { el -> el.jsonPrimitive.contentOrNull } }
    val isAnyChildSelected = guildIds.any { id -> id == navigationStore.selectedGuild?.id }
    val reduceMotion = Settings.shared.reduceMotion

    val isUnread = guildIds.any { id ->
        !userGuildSettingsStore.isGuildMuted(id) && guildStore.guildUnreadState(id).value
    }
    val mentionCount = guildIds.sumOf { guildStore.guildMentionCountState(it).value }

    val contextMenuItems = remember(folder, guildIds) {
        listOf(
            ContextMenuItem("Mark as Read", { Icons.Filled.Check() }, onClick = {
                guildStore.markFolderAsRead(folder)
            }, group = "Primary"),
            ContextMenuItem("Folder Settings", { Icons.Filled.Settings() }, onClick = {
                showFolderSettings = true
            }, group = "Primary")
        )
    }

    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val expansionProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring()
    )

    val haptic = LocalHapticFeedback.current

    // Window-space position of the overlay anchor cell, used to keep the
    // folder popup inside the screen when the folder sits near an edge.
    var overlayAnchorX by remember { mutableStateOf(0f) }
    var overlayWindowWidth by remember { mutableStateOf(0f) }

    val cell: @Composable () -> Unit = {
        Box(
            modifier = (if (expandAsOverlay) Modifier.size(FolderIconSize).onGloballyPositioned { coords ->
                overlayAnchorX = coords.positionInWindow().x
                var root = coords
                while (root.parentLayoutCoordinates != null) root = root.parentLayoutCoordinates!!
                overlayWindowWidth = root.size.width.toFloat()
            } else Modifier.fillMaxWidth().height(FolderIconSize))
                .graphicsLayer(clip = false),
            contentAlignment = Alignment.Center
        ) {
            val showIndicator = (!expanded && isAnyChildSelected) || (isUnread && !expanded)
            if (expandAsOverlay) {
                // M3E treatment for the horizontal bar: a cookie-shaped well in
                // the folder color frames the button while a child server is
                // selected or the overlay is open, replacing the rail's
                // left-edge capsule which looks out of place horizontally.
                FloatingGuildWell(
                    active = isAnyChildSelected || overlayExpanded,
                    color = folderColor.copy(alpha = 0.45f),
                    modifier = Modifier.size(FolderIconSize)
                )
            } else if (showIndicator) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(width = 8.dp, height = if (isAnyChildSelected) 40.dp else 8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.onSurface)
                )
            }

            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()

            val folderBgColor by animateColorAsState(
                targetValue = when {
                    expanded -> folderColor.copy(alpha = if (isHovered) 0.2f else 0.1f)
                    else -> folderColor.copy(
                        alpha = when {
                            isHovered -> 0.35f
                            expandAsOverlay -> 0.25f
                            else -> 0.2f
                        }
                    )
                },
                animationSpec = if (reduceMotion) snap() else spring()
            )

            ExpressiveTooltip(
                anchorPosition = tooltipAnchor,
                content = tooltipText(folder.name ?: "Folder"),
                interactionSource = interactionSource,
                anchor = {
                    ContextMenu(items = contextMenuItems, enabled = !canArrange, openRequest = contextMenuRequest) {
                        Box(
                            modifier = Modifier
                                .size(FolderIconSize)
                                .graphicsLayer {
                                    if (horizontalDrag) translationX = if (isDragging) dragOffset else 0f
                                    else translationY = if (isDragging) dragOffset else 0f
                                }
                                .pointerInput(canArrange) {
                                    if (canArrange) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                                val movedEarly = withTimeoutOrNull<Boolean>(220L) {
                                                    while (true) {
                                                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                                                        if (change == null || !change.pressed) return@withTimeoutOrNull true
                                                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull true
                                                    }
                                                    false
                                                } ?: false
                                                if (movedEarly) continue
                                                onDragStart()
                                                val movedDuringGrace = withTimeoutOrNull<Boolean>(280L) {
                                                    while (true) {
                                                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                                                        if (change == null || !change.pressed) return@withTimeoutOrNull false
                                                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull true
                                                    }
                                                    false
                                                } ?: false
                                                if (!movedDuringGrace) {
                                                    onDragCancel()
                                                    contextMenuRequest++
                                                    continue
                                                }
                                                while (true) {
                                                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                                                    if (change == null || !change.pressed) {
                                                        onDragEnd()
                                                        break
                                                    }
                                                    change.consume()
                                                    onDrag(
                                                        (change.position - change.previousPosition)
                                                            .let { if (horizontalDrag) it.x else it.y }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                .clickableCursor(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = {
                                        if (expandAsOverlay) {
                                            onOverlayExpandedChange(!overlayExpanded)
                                        } else {
                                            val opening = !persistedOpen
                                            if (opening && Settings.shared.guildFolderCloseOthers) {
                                                Settings.shared.openGuildFolderExclusively(folderKey)
                                            } else {
                                                Settings.shared.setGuildFolderOpen(folderKey, opening)
                                            }
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(
                                        if (me.lampu.lampcord.shared.settings.Settings.shared.guildIconShape == "circle") CircleShape
                                        else RoundedCornerShape(FolderCornerRadius)
                                    )
                                    .background(folderBgColor)
                            )
                            if (expanded) {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen(),
                                    contentDescription = folder.name ?: "Folder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                FolderPreviewGrid(folder)
                            }
                        }
                    }
                }
            )

            if (mentionCount > 0 && !expanded) {
                Box(modifier = Modifier.size(FolderIconSize).graphicsLayer(clip = false)) {
                    Surface(
                        color = MaterialTheme.colorScheme.error,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 3.dp, y = 3.dp)
                            .height(20.dp)
                            .widthIn(min = 20.dp),
                        shadowElevation = 2.dp,
                        border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.surface)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 5.dp)) {
                            Text(
                                text = if (mentionCount > 99) "99+" else mentionCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onError,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (expandAsOverlay && isUnread && !expanded) {
                FloatingGuildUnreadDot(
                    modifier = Modifier
                        .offset(y = 27.dp)
                        .graphicsLayer(clip = false)
                )
            }
        }

        if (expandAsOverlay && overlayExpanded) {
            FolderOverlayPopup(
                folder = folder,
                folderColor = folderColor,
                anchorWindowX = overlayAnchorX,
                windowWidth = overlayWindowWidth,
                onDismiss = { onOverlayExpandedChange(false) }
            )
        }
    }

    if (expandAsOverlay || expandAsColumn) {
        // Horizontal bar / folder-column layouts: folders never expand inline.
        // Overlay mode opens the guild list as a popup; column mode keeps the
        // open/closed state so the Sidebar can render a dedicated column.
        cell()
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (expansionProgress > 0f) {
                        val wellWidth = FolderIconSize.toPx()
                        val x = (size.width - wellWidth) / 2
                        drawRoundRect(
                            color = surfaceColor,
                            topLeft = Offset(x, 0f),
                            size = Size(wellWidth, size.height * expansionProgress),
                            cornerRadius = CornerRadius(FolderCornerRadius.toPx())
                        )
                    }
                }
        ) {
            cell()

            AnimatedVisibility(
                visible = expanded,
                enter = if (reduceMotion) EnterTransition.None else expandVertically(animationSpec = spring(stiffness = 300f)) + fadeIn(),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically(animationSpec = spring(stiffness = 300f)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Spacer(Modifier.height(4.dp))
                    val guilds by guildStore.guilds.collectAsState()
                    folder.guild_ids.forEach { el ->
                        val guildId = el.jsonPrimitive.contentOrNull ?: return@forEach
                        val guild = guilds.find { it.id == guildId }
                        if (guild != null) {
                            GuildIcon(
                                guild = guild,
                                isSelected = !navigationStore.isFavoritesSelected && navigationStore.selectedGuild?.id == guild.id,
                                onClick = {
                                    navigationStore.selectGuild(guild) { gatewayManager.sendSubscription(it) }
                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFolderSettings) {
        FolderSettingsDialog(
            folder = folder,
            onDismiss = { showFolderSettings = false }
        )
    }
}

@Composable
private fun FolderOverlayPopup(
    folder: GuildFolder,
    folderColor: Color,
    anchorWindowX: Float,
    windowWidth: Float,
    onDismiss: () -> Unit,
    navigationStore: NavigationStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    gatewayManager: GatewayManager = koinInject()
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val guilds by guildStore.guilds.collectAsState()

    val folderGuilds = remember(folder.guild_ids, guilds) {
        folder.guild_ids.mapNotNull { el ->
            val guildId = el.jsonPrimitive.contentOrNull ?: return@mapNotNull null
            guilds.find { it.id == guildId }
        }
    }

    // Servers are laid out as a grid inside the popup, like Discord's folder
    // popovers: four 48dp icons per row with 8dp gaps and 10dp outer padding.
    val gridColumns = 4
    val gridSpacing = 8.dp
    val popupPadding = 10.dp
    val popupWidth = FolderIconSize * gridColumns + gridSpacing * (gridColumns - 1) + popupPadding * 2

    // Center the popup over the folder button, clamped so it never leaves the
    // screen when the button is scrolled near an edge.
    val marginPx = with(density) { 8.dp.roundToPx() }
    val popupWidthPx = with(density) { popupWidth.roundToPx() }
    val anchorCenterX = anchorWindowX + with(density) { (FolderIconSize / 2).toPx() }
    val popupLeftX = if (windowWidth > 0f) {
        (anchorCenterX - popupWidthPx / 2f).coerceIn(
            marginPx.toFloat(),
            (windowWidth - popupWidthPx - marginPx).coerceAtLeast(marginPx.toFloat())
        )
    } else anchorWindowX
    val popupOffset = with(density) {
        IntOffset(
            (popupLeftX - anchorWindowX).roundToInt(),
            -(FolderIconSize + 8.dp).roundToPx()
        )
    }

    androidx.compose.ui.window.Popup(
        alignment = Alignment.BottomStart,
        offset = popupOffset,
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(
            focusable = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = androidx.compose.ui.graphics.lerp(
                MaterialTheme.colorScheme.surfaceContainer,
                folderColor,
                0.12f
            ),
            shadowElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, folderColor.copy(alpha = 0.25f)),
            modifier = Modifier.width(popupWidth)
        ) {
            Box(modifier = Modifier.heightIn(max = 264.dp)) {
                if (folderGuilds.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder(),
                            contentDescription = folder.name ?: "Folder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(popupPadding),
                        verticalArrangement = Arrangement.spacedBy(gridSpacing)
                    ) {
                        folderGuilds.chunked(gridColumns).forEach { rowGuilds ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gridSpacing)) {
                                rowGuilds.forEach { guild ->
                                    Box(Modifier.size(FolderIconSize), contentAlignment = Alignment.Center) {
                                        GuildIcon(
                                            guild = guild,
                                            isSelected = !navigationStore.isFavoritesSelected && navigationStore.selectedGuild?.id == guild.id,
                                            indicatorStyle = GuildIndicatorStyle.FLOATING,
                                            onClick = {
                                                navigationStore.selectGuild(guild) { gatewayManager.sendSubscription(it) }
                                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                onDismiss()
                                            }
                                        )
                                    }
                                }
                                repeat(gridColumns - rowGuilds.size) {
                                    Spacer(Modifier.size(FolderIconSize))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
