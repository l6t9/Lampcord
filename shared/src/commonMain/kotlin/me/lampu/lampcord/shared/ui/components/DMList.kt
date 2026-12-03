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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import me.lampu.lampcord.shared.state.UserGuildSettingsStore
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject

@Composable
fun DMList(
    guildStore: GuildStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    dmCategoriesStore: DmCategoriesStore = koinInject(),
    readStateStore: ReadStateStore = koinInject(),
    userGuildSettingsStore: UserGuildSettingsStore = koinInject()
) {
    val scrollState = rememberLazyListState()
    var isHovered by remember { mutableStateOf(false) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    val privateChannels by guildStore.privateChannels.collectAsState()
    val categories = dmCategoriesStore.categories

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
        Row(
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
            IconButton(onClick = { showCreateCategoryDialog = true }) {
                Icon(
                    imageVector = Icons.Filled.Add(),
                    contentDescription = "Create DM category",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
                        Button(
                            onClick = { navigationStore.isQuickSwitcherVisible = true },
                            modifier = Modifier.width(44.dp).height(40.dp),
                            shapes = ButtonDefaults.shapes(
                                shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                            ),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(
                                imageVector = me.lampu.lampcord.shared.ui.icons.Icons.Filled.Add(),
                                contentDescription = "New DM",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text("New DM") },
                            leadingIcon = { Icon(me.lampu.lampcord.shared.ui.icons.Icons.Filled.Add(), null) },
                            onClick = {
                                navigationStore.isQuickSwitcherVisible = true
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
                contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
            ) {
                if (privateChannels.isEmpty()) {
                    items(10) {
                        DMSkeleton()
                    }
                } else {
                    val distinctChannels = privateChannels.distinctBy { it.id }
                    val categorizedIds = categories.flatMap { it.channelIds }.toSet()
                    val uncategorized = distinctChannels.filter { it.id !in categorizedIds }

                    categories.forEach { category ->
                        val categoryChannels = category.channelIds.mapNotNull { id -> distinctChannels.firstOrNull { it.id == id } }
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

                    if (categories.isNotEmpty()) {
                        item(key = "dm_category_divider") {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            )
                        }
                    }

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

    if (showCreateCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCreateCategoryDialog = false; newCategoryName = "" },
            title = { Text("Create DM category") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newCategoryName.trim()
                        if (name.isNotBlank()) {
                            dmCategoriesStore.addCategory(name)
                            showCreateCategoryDialog = false
                            newCategoryName = ""
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCategoryDialog = false; newCategoryName = "" }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DmCategoryHeader(
    name: String,
    collapsed: Boolean,
    count: Int,
    onToggle: () -> Unit,
    onDelete: () -> Unit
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
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = name.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
