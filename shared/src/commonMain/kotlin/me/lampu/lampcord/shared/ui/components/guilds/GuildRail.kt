@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.components.guilds

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.home
import me.lampu.lampcord.shared.generated.resources.join_server_button_cta
import me.lampu.lampcord.shared.generated.resources.messages
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ReadStateStore
import me.lampu.lampcord.shared.state.RelationshipStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.baseplates.GuildIndicatorStyle
import me.lampu.lampcord.shared.ui.baseplates.RegularGuildItem
import me.lampu.lampcord.shared.ui.components.ExpressiveTooltip
import me.lampu.lampcord.shared.ui.components.tooltipText
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import me.lampu.lampcord.shared.model.Channel
import me.lampu.lampcord.shared.model.Guild
import me.lampu.lampcord.shared.model.GuildFolder
import me.lampu.lampcord.shared.model.UserSettings
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.theme.*
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import me.lampu.lampcord.shared.utils.getPlatformName

internal data class GuildRailEntry(
    val key: String,
    val guild: Guild? = null,
    val folder: GuildFolder? = null
)

internal fun GuildFolder.guildIds(): List<String> = guild_ids.mapNotNull { it.jsonPrimitive.contentOrNull }

internal fun buildGuildRailEntries(
    guilds: List<Guild>,
    folders: List<GuildFolder>
): List<GuildRailEntry> {
    val guildsById = guilds.distinctBy { it.id }.associateBy { it.id }
    val entries = if (folders.isNotEmpty()) {
        folders.mapIndexedNotNull { index, folder ->
            val guildIds = folder.guildIds()
            if (folder.id == null && guildIds.size == 1) {
                guildsById[guildIds.first()]?.let { guild ->
                    GuildRailEntry(key = "guild:${guild.id}", guild = guild)
                }
            } else {
                GuildRailEntry(key = folder.railKey(index), folder = folder)
            }
        }.toMutableList()
    } else {
        guilds.map { it.id }.distinct().mapNotNull { guildsById[it] }
            .map { guild -> GuildRailEntry(key = "guild:${guild.id}", guild = guild) }
            .toMutableList()
    }

    val representedGuildIds = folders.flatMap { it.guildIds() }.toSet()
    val missingGuilds = guilds.filter { guild ->
        guild.id !in representedGuildIds && entries.none { it.guild?.id == guild.id }
    }
    // Match requiem: servers not mentioned in settings follow the rest.
    missingGuilds.forEach { guild ->
        entries.add(GuildRailEntry(key = "guild:${guild.id}", guild = guild))
    }
    return entries
}

@Composable
fun GuildRail(
    guildStore: GuildStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    userStore: UserStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    gatewayManager: GatewayManager = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    relationshipStore: RelationshipStore = koinInject(),
    modifier: Modifier = Modifier,
    onAddServer: (() -> Unit)? = null
) {
    val railScrollState = rememberLazyListState()
    val guilds by guildStore.guilds.collectAsState()
    val privateChannels by guildStore.privateChannels.collectAsState()
    val readStates by readStateStore.readStates.collectAsState()
    val unreadDms = remember(privateChannels, readStates) {
        privateChannels.mapNotNull { channel ->
            if (channel.is_message_request == true) return@mapNotNull null
            val count = readStates[channel.id]?.mention_count ?: 0
            if (count > 0) channel to count else null
        }
    }
    val relationships by relationshipStore.relationships.collectAsState()
    val pendingRequestCount = remember(relationships, privateChannels) {
        relationships.count { it.type == 3 } +
            privateChannels.count { it.is_message_request == true && it.is_spam != true }
    }
    val userSettings = settingsStore.userSettings

    val haptic = LocalHapticFeedback.current
    val folders = userSettings?.guild_folders ?: emptyList()
    val canArrange = getPlatformName() == "android"
    var arrangeMode by remember { mutableStateOf(false) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    val railEntries = remember(guilds, folders) { buildGuildRailEntries(guilds, folders) }

    fun finishDrag() {
        if (canArrange) {
            commitRailDrag(railEntries, railScrollState, draggingKey, dragOffsetPx) { folderList ->
                val partial = UserSettings.Partial(guild_folders = folderList)
                settingsStore.handlePartialUpdate(partial)
                settingsStore.updateUserSettings(partial)
            }
        }
        draggingKey = null
        dragOffsetPx = 0f
        arrangeMode = false
    }

    fun cancelDrag() {
        draggingKey = null
        dragOffsetPx = 0f
    }

    val bottomSpace = guildRailBottomSpace(settingsStore.useYouBar)
    val folderColumnMode = me.lampu.lampcord.shared.settings.Settings.shared.guildFolderColumns

    LazyColumn(
        state = railScrollState,
        modifier = modifier
            .width(72.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainer),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomSpace)
    ) {
        if (!settingsStore.showNavDm) {
            item {
                val favoritesVisible = me.lampu.lampcord.shared.settings.Settings.shared.favoritesServerEnabled
                val isHomeSelected = navigationStore.selectedGuild == null &&
                    !(navigationStore.isFavoritesSelected && favoritesVisible)

                RailHomeItem(
                    isSelected = isHomeSelected,
                    pendingRequestCount = pendingRequestCount,
                    onClick = {
                        navigationStore.selectHome()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                )
            }
        }

        items(unreadDms, key = { "dm:${it.first.id}" }) { (channel, count) ->
            UnreadDmRailItem(
                channel = channel,
                mentionCount = count,
                isSelected = navigationStore.selectedChannel?.id == channel.id,
                userStore = userStore,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    me.lampu.lampcord.shared.settings.Settings.shared.setLastChannel("home", channel.id)
                    navigationStore.selectHome()
                    navigationStore.selectChannel(channel, explicitlySelected = true)
                }
            )
        }

        if (me.lampu.lampcord.shared.settings.Settings.shared.favoritesServerEnabled) {
            item(key = "favorites-server") {
                RailFavoritesItem(
                    isSelected = navigationStore.isFavoritesSelected,
                    onClick = {
                        navigationStore.selectFavorites()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                )
            }
        }

        items(railEntries, key = { it.key }) { entry ->
            val folder = entry.folder
            val guild = entry.guild
            if (guild != null) {
                GuildIcon(
                    guild = guild,
                    isSelected = !navigationStore.isFavoritesSelected && navigationStore.selectedGuild?.id == guild.id,
                    arrangeMode = canArrange,
                    isDragging = draggingKey == entry.key,
                    dragOffset = dragOffsetPx,
                    onArrangeMode = { arrangeMode = true },
                    onDragStart = { draggingKey = entry.key; dragOffsetPx = 0f },
                    onDrag = { dragOffsetPx += it },
                    onDragEnd = ::finishDrag,
                    onDragCancel = ::cancelDrag,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        navigationStore.selectGuild(guild) { gatewayManager.sendSubscription(it) }
                    }
                )
            } else if (folder != null) {
                val guildIds = folder.guildIds()
                if (folder.id == null && guildIds.size == 1) {
                    val singletonGuild = guilds.firstOrNull { it.id == guildIds.first() }
                    if (singletonGuild != null) {
                        GuildIcon(
                            guild = singletonGuild,
                            isSelected = !navigationStore.isFavoritesSelected && navigationStore.selectedGuild?.id == singletonGuild.id,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                navigationStore.selectGuild(singletonGuild) { gatewayManager.sendSubscription(it) }
                            }
                        )
                    }
                } else {
                    GuildFolderItem(
                        folder = folder,
                        arrangeMode = canArrange,
                        onArrangeMode = { arrangeMode = true },
                        onDragStart = { draggingKey = entry.key; dragOffsetPx = 0f },
                        onDrag = { dragOffsetPx += it },
                        onDragEnd = ::finishDrag,
                        onDragCancel = ::cancelDrag
                        , isDragging = draggingKey == entry.key
                        , dragOffset = dragOffsetPx
                        , expandAsColumn = folderColumnMode
                    )
                }
            }
        }

        item(key = "rail-add-server") {
            RailAddServerItem(onClick = { onAddServer?.invoke() })
        }
    }
}

@Composable
internal fun RailHomeItem(
    isSelected: Boolean,
    pendingRequestCount: Int,
    onClick: () -> Unit,
    tooltipAnchor: TooltipAnchorPosition = TooltipAnchorPosition.End,
    indicatorStyle: GuildIndicatorStyle = GuildIndicatorStyle.FLOATING,
    unreadOnLeft: Boolean = true
) {
    ExpressiveTooltip(
        anchorPosition = tooltipAnchor,
        content = tooltipText("Direct Messages"),
        anchor = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.graphicsLayer(clip = false)) {
                RegularGuildItem(
                    isSelected = isSelected,
                    isMonogram = true,
                    onClick = onClick,
                    indicatorStyle = indicatorStyle,
                    selectionSeed = "home",
                    unreadOnLeft = unreadOnLeft,
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    monogramSelectedColor = MaterialTheme.colorScheme.onPrimary,
                    monogramUnselectedColor = MaterialTheme.colorScheme.onSurface
                ) {
                    val platform = me.lampu.lampcord.shared.utils.getPlatformName()
                    if (platform == "android" || platform == "ios") {
                        me.lampu.lampcord.shared.ui.icons.PackIcon(
                            assetName = "ChatIcon",
                            fallback = Icons.Filled.Chat(),
                            contentDescription = stringResource(Res.string.messages),
                            tint = androidx.compose.material3.LocalContentColor.current,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Brand.Discord(),
                            contentDescription = stringResource(Res.string.messages),
                            tint = androidx.compose.material3.LocalContentColor.current,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                if (pendingRequestCount > 0) {
                    Box(modifier = Modifier.size(48.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 3.dp, y = 3.dp)
                                .height(20.dp)
                                .widthIn(min = 20.dp),
                            shadowElevation = 2.dp,
                            border = if (isSelected) null else androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.surface)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 5.dp)
                            ) {
                                Text(
                                    text = if (pendingRequestCount > 99) "99+" else pendingRequestCount.toString(),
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
            }
        }
    )
}

@Composable
internal fun RailFavoritesItem(
    isSelected: Boolean,
    onClick: () -> Unit,
    tooltipAnchor: TooltipAnchorPosition = TooltipAnchorPosition.End,
    indicatorStyle: GuildIndicatorStyle = GuildIndicatorStyle.FLOATING,
    unreadOnLeft: Boolean = true
) {
    ExpressiveTooltip(
        anchorPosition = tooltipAnchor,
        content = tooltipText("Favorites"),
        anchor = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.graphicsLayer(clip = false)) {
                RegularGuildItem(
                    isSelected = isSelected,
                    isMonogram = true,
                    onClick = onClick,
                    indicatorStyle = indicatorStyle,
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.surfaceVariant,
                    monogramSelectedColor = MaterialTheme.colorScheme.onPrimary,
                    monogramUnselectedColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star(),
                        contentDescription = "Favorites",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    )
}

@Composable
internal fun RailAddServerItem(onClick: () -> Unit) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        RegularGuildItem(
            isSelected = false,
            isMonogram = true,
            onClick = onClick,
            selectedColor = MaterialTheme.colorScheme.primary,
            unselectedColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            monogramSelectedColor = MaterialTheme.colorScheme.onPrimary,
            monogramUnselectedColor = MaterialTheme.colorScheme.onSurface
        ) {
            me.lampu.lampcord.shared.ui.icons.PackIcon(
                assetName = "PlusLargeIcon",
                fallback = me.lampu.lampcord.shared.ui.icons.Icons.Rounded.Add(),
                contentDescription = stringResource(Res.string.join_server_button_cta),
                tint = androidx.compose.material3.LocalContentColor.current,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

internal fun commitRailDrag(
    entries: List<GuildRailEntry>,
    railScrollState: androidx.compose.foundation.lazy.LazyListState,
    draggingKey: String?,
    dragOffsetPx: Float,
    onCommit: (List<GuildFolder>) -> Unit
) {
    val sourceKey = draggingKey ?: return
    val sourceInfo = railScrollState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == sourceKey }
    val targetKey = sourceInfo?.let { info ->
        val draggedCenter = info.offset + dragOffsetPx + info.size / 2
        railScrollState.layoutInfo.visibleItemsInfo
            .filter { it.key != sourceKey && (it.key.toString().startsWith("guild:") || it.key.toString().startsWith("folder:")) }
            .minByOrNull { abs(it.offset + it.size / 2 - draggedCenter) }
            ?.key as? String
    }
    if (targetKey != null && targetKey != sourceKey) {
        onCommit(rearrangeGuildFolders(entries, sourceKey, targetKey))
    }
}

internal fun rearrangeGuildFolders(
    entries: List<GuildRailEntry>,
    sourceKey: String,
    targetKey: String
): List<GuildFolder> {
    val current = entries.map { entry ->
        entry.folder ?: GuildFolder(guild_ids = listOf(JsonPrimitive(entry.guild!!.id)))
    }.toMutableList()
    val sourceIndex = entries.indexOfFirst { it.key == sourceKey }
    val targetIndex = entries.indexOfFirst { it.key == targetKey }
    if (sourceIndex < 0 || targetIndex < 0) return current

    val sourceFolder = entries[sourceIndex].folder
    if (sourceFolder != null) {
        val moved = current.removeAt(sourceIndex)
        current.add((if (sourceIndex < targetIndex) targetIndex - 1 else targetIndex).coerceIn(0, current.size), moved)
        return current
    }

    val guildId = entries[sourceIndex].guild?.id ?: return current
    current.indices.forEach { index ->
        current[index] = current[index].copy(
            guild_ids = current[index].guild_ids.filterNot { it.jsonPrimitive.contentOrNull == guildId }
        )
    }
    current.removeAll { it.guild_ids.isEmpty() }

    val targetFolder = entries[targetIndex].folder
    if (targetFolder != null) {
        val actualTarget = current.indexOfFirst { it.id == targetFolder.id }
        if (actualTarget >= 0) {
            current[actualTarget] = current[actualTarget].copy(
                guild_ids = current[actualTarget].guild_ids + JsonPrimitive(guildId)
            )
        }
    } else {
        val targetGuildId = entries[targetIndex].guild?.id
        val insertionIndex = current.indexOfFirst { folder ->
            folder.id == null && folder.guild_ids.any { it.jsonPrimitive.contentOrNull == targetGuildId }
        }.takeIf { it >= 0 } ?: current.size
        current.add(insertionIndex, GuildFolder(guild_ids = listOf(JsonPrimitive(guildId))))
    }
    return current.filter { it.guild_ids.isNotEmpty() }
}

internal fun GuildFolder.railKey(index: Int): String = id?.let { "folder:$it" } ?: "folder:$index:${guildIds().joinToString(",")}"

/**
 * Bottom padding shared by the vertical server rail and folder columns so the
 * last items clear the mobile bottom navigation bar / profile bar.
 */
@Composable
internal fun guildRailBottomSpace(useYouBar: Boolean): androidx.compose.ui.unit.Dp {
    val isMobile = getPlatformName() == "android" || getPlatformName() == "ios"
    if (!isMobile) return 8.dp
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return if (useYouBar) {
        56.dp + maxOf(16.dp, inset) + 8.dp
    } else {
        80.dp + inset + 8.dp
    }
}

/**
 * Extra bottom padding for channel lists living under the mobile bottom
 * chrome, needed when the horizontal guild bar floats above the nav bar
 * (guild bar 64dp + 8dp gap) so the last rows stay reachable.
 */
@Composable
internal fun horizontalGuildBarOverlayPadding(
    settingsStore: SettingsStore = koinInject()
): androidx.compose.ui.unit.Dp =
    if ((getPlatformName() == "android" || getPlatformName() == "ios") && settingsStore.horizontalGuildBar) {
        72.dp
    } else {
        0.dp
    }

@Composable
internal fun UnreadDmRailItem(
    channel: Channel,
    mentionCount: Int,
    isSelected: Boolean,
    userStore: UserStore,
    onClick: () -> Unit,
    tooltipAnchor: TooltipAnchorPosition = TooltipAnchorPosition.End,
    indicatorStyle: GuildIndicatorStyle = GuildIndicatorStyle.FLOATING,
    unreadOnLeft: Boolean = true
) {
    val currentUserId = userStore.currentUser.collectAsState().value?.id
    val recipient by remember(channel.recipients, channel.recipient_ids, currentUserId) {
        derivedStateOf {
            val ids = channel.recipients?.map { it.id }.orEmpty().ifEmpty { channel.recipient_ids.orEmpty() }
            val fallback = channel.recipients?.associateBy { it.id }.orEmpty()
            ids.firstOrNull { it != currentUserId }?.let { id -> userStore.userState(id).value ?: fallback[id] }
        }
    }
    val isGroupDm = channel.type == 3
    val avatarUrl = remember(channel.id, channel.icon, recipient?.id, recipient?.avatar) {
        if (isGroupDm) channel.icon?.let { CdnUrls.getChannelIconUrl(channel.id, it, 96) }
        else recipient?.let { CdnUrls.getUserAvatarUrl(it.id, it.avatar, 96) }
    }
    val name = if (isGroupDm) channel.name?.takeIf { it.isNotBlank() } ?: "Group DM"
    else recipient?.let { it.global_name ?: it.username } ?: "Direct Message"

    ExpressiveTooltip(
        anchorPosition = tooltipAnchor,
        content = tooltipText(name),
        anchor = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.graphicsLayer(clip = false)) {
                RegularGuildItem(
                    isSelected = isSelected,
                    isUnread = true,
                    unreadOnLeft = true,
                    isMonogram = avatarUrl == null,
                    onClick = onClick,
                    indicatorStyle = indicatorStyle,
                    selectedColor = if (avatarUrl == null) MaterialTheme.colorScheme.primary else Color.Transparent,
                    unselectedColor = if (avatarUrl == null) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    monogramSelectedColor = if (avatarUrl == null) MaterialTheme.colorScheme.onPrimary else Color.Transparent,
                    monogramUnselectedColor = if (avatarUrl == null) MaterialTheme.colorScheme.primary else Color.Transparent
                ) {
                    if (avatarUrl != null) {
                        AsyncImage(model = avatarUrl, contentDescription = name, modifier = Modifier.fillMaxSize())
                    } else {
                        Text(text = name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }

                Box(modifier = Modifier.size(48.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.error,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 3.dp, y = 3.dp)
                            .height(20.dp)
                            .widthIn(min = 20.dp),
                        shadowElevation = 2.dp,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.surface)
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
        }
    )
}
