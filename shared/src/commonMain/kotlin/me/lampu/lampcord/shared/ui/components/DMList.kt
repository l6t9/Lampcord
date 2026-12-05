package me.lampu.lampcord.shared.ui.components

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.friends
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.DmCategoriesStore
import me.lampu.lampcord.shared.state.GuildStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.ReadStateStore
import me.lampu.lampcord.shared.state.RelationshipStore
import me.lampu.lampcord.shared.state.UserGuildSettingsStore
import me.lampu.lampcord.shared.ui.components.guilds.horizontalGuildBarOverlayPadding
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

@Composable
fun DMList(
    guildStore: GuildStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    dmCategoriesStore: DmCategoriesStore = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    userGuildSettingsStore: UserGuildSettingsStore = koinInject(),
    relationshipStore: RelationshipStore = koinInject()
) {
    val scrollState = rememberLazyListState()
    var isHovered by remember { mutableStateOf(false) }
    // The Metrolist-style top bar replaces the "Messages" header on mobile.
    val hideHeader = me.lampu.lampcord.shared.settings.Settings.shared.mobileTopBar
    val privateChannels by guildStore.privateChannels.collectAsState()
    val categories = dmCategoriesStore.categories
    val relationships by relationshipStore.relationships.collectAsState()
    val pendingRequestCount = remember(relationships, privateChannels) {
        relationships.count { it.type == 3 } +
            privateChannels.count { it.is_message_request == true && it.is_spam != true }
    }

    Column(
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
        if (!hideHeader) Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Messages",
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            ButtonGroup(
                modifier = Modifier.height(40.dp),
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalAlignment = Alignment.CenterVertically
            ) {
                customItem(
                    buttonGroupContent = {
                        FilledTonalButton(
                            onClick = { navigationStore.requestGlobalSearch = true },
                            modifier = Modifier.width(44.dp).height(40.dp),
                            shapes = ButtonDefaults.shapes(
                                shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape
                            ),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(
                                imageVector = me.lampu.lampcord.shared.ui.icons.Icons.Filled.Search(),
                                contentDescription = "Search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("Search") },
                            leadingIcon = { Icon(me.lampu.lampcord.shared.ui.icons.Icons.Filled.Search(), null) },
                            onClick = {
                                navigationStore.requestGlobalSearch = true
                                menuState.dismiss()
                            }
                        )
                    }
                )
                customItem(
                    buttonGroupContent = {
                        Box {
                            Button(
                                onClick = { navigationStore.selectFriends() },
                                modifier = Modifier.width(44.dp).height(40.dp),
                                shapes = ButtonDefaults.shapes(
                                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                    pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                                ),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(
                                    imageVector = me.lampu.lampcord.shared.ui.icons.Icons.Rounded.Group(),
                                    contentDescription = "Friends",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (pendingRequestCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 4.dp, y = (-4).dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.error)
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (pendingRequestCount > 99) "99+" else pendingRequestCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = MaterialTheme.colorScheme.onError,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("Friends") },
                            leadingIcon = { Icon(me.lampu.lampcord.shared.ui.icons.Icons.Rounded.Group(), null) },
                            onClick = {
                                navigationStore.selectFriends()
                                menuState.dismiss()
                            }
                        )
                    }
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = scrollState,
                modifier = Modifier
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp + horizontalGuildBarOverlayPadding())
            ) {
                if (privateChannels.isEmpty()) {
                    items(10) {
                        DMSkeleton()
                    }
                } else {
                    val distinctChannels = privateChannels.distinctBy { it.id }
                    val pinnedChannels = distinctChannels.filter { it.isPinned() }
                    val pinnedIds = pinnedChannels.map { it.id }.toSet()
                    val categorizedIds = categories.flatMap { it.channelIds }.toSet()
                    val uncategorized = distinctChannels.filter { it.id !in categorizedIds && it.id !in pinnedIds }

                    if (pinnedChannels.isNotEmpty()) {
                        item(key = "dm_category_pinned") {
                            DmCategoryHeader(
                                name = "Pinned",
                                collapsed = false,
                                count = pinnedChannels.size,
                                onToggle = {},
                                onDelete = null
                            )
                        }
                        items(pinnedChannels, key = { "dm_category_pinned_${it.id}" }) { channel ->
                            DMItem(channel)
                        }
                    }

                    categories.forEach { category ->
                        val categoryChannels = category.channelIds
                            .mapNotNull { id -> distinctChannels.firstOrNull { it.id == id } }
                            .filter { it.id !in pinnedIds }
                        if (Settings.shared.dmCategoriesHideEmpty && categoryChannels.isEmpty()) return@forEach

                        item(key = "dm_category_${category.id}") {
                            DmCategoryHeader(
                                name = category.name,
                                collapsed = category.collapsed,
                                count = categoryChannels.size,
                                onToggle = { dmCategoriesStore.toggleCollapsed(category.id) },
                                onDelete = { dmCategoriesStore.removeCategory(category.id) }
                            )
                        }

                        val visibleChannels = if (category.collapsed) {
                            categoryChannels.filter { channel ->
                                val isSelected = navigationStore.selectedChannel?.id == channel.id
                                val unread = readStateStore.isUnread(channel)
                                val mentionCount = readStateStore.getMentionCount(channel.id)
                                val muted = userGuildSettingsStore.isChannelMuted(null, channel.id)
                                (Settings.shared.dmCategoriesShowSelected && isSelected) ||
                                    (Settings.shared.dmCategoriesShowUnread && unread && mentionCount > 0 && !muted)
                            }
                        } else categoryChannels

                        items(visibleChannels, key = { "dm_category_${category.id}_${it.id}" }) { channel ->
                            DMItem(channel, dmCategoryId = category.id)
                        }
                    }

                    // No separator between DM categories and uncategorized DMs.

                    items(uncategorized, key = { it.id }) { channel ->
                        DMItem(channel)
                    }
                }
            }

            val platform = me.lampu.lampcord.shared.utils.getPlatformName()
            if (platform != "android" && platform != "ios") {
                VerticalScrollbar(
                    state = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    isVisible = isHovered
                )
            }
        }
    }

}

@Composable
private fun DmCategoryHeader(
    name: String,
    collapsed: Boolean,
    count: Int,
    onToggle: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (collapsed) Icons.Filled.ChevronRight() else Icons.Filled.ExpandMore(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (collapsed) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close(),
                    contentDescription = "Remove category",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun DMSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShimmerBox(
            modifier = Modifier.size(32.dp),
            shape = androidx.compose.foundation.shape.CircleShape
        )
        Spacer(modifier = Modifier.width(12.dp))
        ShimmerBox(
            modifier = Modifier
                .width(100.dp)
                .height(14.dp),
            shape = RoundedCornerShape(7.dp)
        )
    }
}
