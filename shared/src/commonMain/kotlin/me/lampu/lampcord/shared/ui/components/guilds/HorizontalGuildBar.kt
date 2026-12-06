@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.components.guilds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.model.UserSettings
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ReadStateStore
import me.lampu.lampcord.shared.state.RelationshipStore
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.baseplates.GuildIndicatorStyle
import me.lampu.lampcord.shared.utils.getPlatformName
import org.koin.compose.koinInject

private val HorizontalGuildBarHeight = 64.dp
private val HorizontalGuildBarShadow = 6.dp

/**
 * Mobile-only alternative to the vertical [GuildRail]: the guild list becomes a
 * horizontally scrollable floating pill. It is meant to be placed directly above
 * the bottom navigation bar. Folders never expand inline; they open the guild
 * list as an overlay anchored above the folder button.
 */
@Composable
fun FloatingGuildBar(
    guildStore: GuildStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    userStore: UserStore = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    gatewayManager: GatewayManager = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    relationshipStore: RelationshipStore = koinInject(),
    modifier: Modifier = Modifier,
    onAddServer: (() -> Unit)? = null,
    floating: Boolean = true,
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
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var expandedFolderKey by remember { mutableStateOf<String?>(null) }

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
    }

    fun cancelDrag() {
        draggingKey = null
        dragOffsetPx = 0f
    }

    val tooltipAnchor = if (floating) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below
    val indicatorStyle = GuildIndicatorStyle.FLOATING
    val rowModifier = if (floating) modifier.fillMaxWidth().padding(horizontal = 16.dp) else modifier.fillMaxWidth()
    Row(modifier = rowModifier) {
        Surface(
            modifier = if (floating) {
                Modifier.weight(1f, fill = false).height(HorizontalGuildBarHeight)
            } else {
                Modifier.fillMaxWidth().height(HorizontalGuildBarHeight)
            },
            shape = if (floating) CircleShape else androidx.compose.ui.graphics.RectangleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = if (floating) HorizontalGuildBarShadow else 0.dp
        ) {
            LazyRow(
                state = railScrollState,
                modifier = Modifier.fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!settingsStore.showNavDm) {
                    item(key = "rail-home") {
                        val favoritesVisible = me.lampu.lampcord.shared.settings.Settings.shared.favoritesServerEnabled
                        val isHomeSelected = navigationStore.selectedGuild == null &&
                            !(navigationStore.isFavoritesSelected && favoritesVisible)

                        RailHomeItem(
                            isSelected = isHomeSelected,
                            pendingRequestCount = pendingRequestCount,
                            onClick = {
                                navigationStore.selectHome()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            tooltipAnchor = tooltipAnchor,
                            indicatorStyle = GuildIndicatorStyle.FLOATING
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
                        },
                        tooltipAnchor = tooltipAnchor,
                        indicatorStyle = GuildIndicatorStyle.FLOATING
                    )
                }

                if (me.lampu.lampcord.shared.settings.Settings.shared.favoritesServerEnabled) {
                    item(key = "favorites-server") {
                        RailFavoritesItem(
                            isSelected = navigationStore.isFavoritesSelected,
                            onClick = {
                                navigationStore.selectFavorites()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            tooltipAnchor = tooltipAnchor,
                            indicatorStyle = GuildIndicatorStyle.FLOATING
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
                            onDragStart = { draggingKey = entry.key; dragOffsetPx = 0f },
                            onDrag = { dragOffsetPx += it },
                            onDragEnd = ::finishDrag,
                            onDragCancel = ::cancelDrag,
                            horizontalDrag = true,
                            tooltipAnchor = tooltipAnchor,
                            indicatorStyle = GuildIndicatorStyle.FLOATING,
                            unreadOnLeft = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                navigationStore.selectGuild(guild) { gatewayManager.sendSubscription(it) }
                            }
                        )
                    } else if (folder != null) {
                        val folderGuildIds = folder.guildIds()
                        if (folder.id == null && folderGuildIds.size == 1) {
                            val singletonGuild = guilds.firstOrNull { it.id == folderGuildIds.first() }
                            if (singletonGuild != null) {
                                GuildIcon(
                                    guild = singletonGuild,
                                    isSelected = !navigationStore.isFavoritesSelected && navigationStore.selectedGuild?.id == singletonGuild.id,
                                    horizontalDrag = true,
                                    tooltipAnchor = tooltipAnchor,
                                    indicatorStyle = GuildIndicatorStyle.FLOATING,
                                    unreadOnLeft = false,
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
                                onDragStart = { draggingKey = entry.key; dragOffsetPx = 0f },
                                onDrag = { dragOffsetPx += it },
                                onDragEnd = ::finishDrag,
                                onDragCancel = ::cancelDrag,
                                isDragging = draggingKey == entry.key,
                                dragOffset = dragOffsetPx,
                                expandAsOverlay = true,
                                overlayExpanded = expandedFolderKey == entry.key,
                                onOverlayExpandedChange = { open ->
                                    expandedFolderKey = if (open) entry.key else null
                                },
                                horizontalDrag = true,
                                tooltipAnchor = TooltipAnchorPosition.Above
                            )
                        }
                    }
                }

                item(key = "rail-add-server") {
                    RailAddServerItem(onClick = { onAddServer?.invoke() })
                }
            }
        }
    }
}
