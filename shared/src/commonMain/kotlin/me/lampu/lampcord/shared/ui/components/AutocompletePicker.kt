package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.lampu.lampcord.shared.model.AutocompleteItem
import me.lampu.lampcord.shared.model.AutocompleteType
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.AutocompleteStore
import me.lampu.lampcord.shared.ui.icons.Icons
import org.koin.compose.koinInject
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import me.lampu.lampcord.shared.state.CommandStore
import me.lampu.lampcord.shared.state.NavigationStore

private data class CommandAppFilter(
    val id: String?,
    val label: String,
    val iconUrl: String? = null
)

@Composable
fun AutocompletePicker(
    type: AutocompleteType,
    query: String,
    selectedIndex: Int,
    isSearch: Boolean = false,
    autocompleteStore: AutocompleteStore = koinInject(),
    commandStore: CommandStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    modifier: Modifier = Modifier,
    onItemSelected: (AutocompleteItem) -> Unit
) {
    val baseItems = if (isSearch) autocompleteStore.searchAutocompleteItems else autocompleteStore.autocompleteItems
    val selectedCommandAppId = autocompleteStore.commandAppFilter
    val commandFilters = if (type == AutocompleteType.COMMAND) {
        val apps = commandStore.availableApplications
        val usedIds = (commandStore.availableCommands + commandStore.availableBuiltInCommands(navigationStore.selectedGuild, navigationStore.selectedChannel))
            .map { it.application_id }.toSet()
        buildList {
            add(CommandAppFilter(null, "All apps"))
            add(CommandAppFilter("__builtin__", "Lampcord"))
            apps.filter { it.id in usedIds }.forEach { app ->
                add(
                    CommandAppFilter(
                        id = app.id,
                        label = app.name ?: "App",
                        iconUrl = app.icon?.let { "https://cdn.discordapp.com/app-icons/${app.id}/$it.png?size=64" }
                    )
                )
            }
        }.distinctBy { it.id }
    } else emptyList()

    val items = baseItems

    if (items.isEmpty() && !(type == AutocompleteType.COMMAND && commandFilters.size > 1)) return

    val scrollState = rememberLazyListState()
    
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0 && selectedIndex < items.size) {
            if (!Settings.shared.reduceMotion) scrollState.animateScrollToItem(selectedIndex) else scrollState.scrollToItem(selectedIndex)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
    ) {
        Column {
            if (type != AutocompleteType.COMMAND) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val headerTitle = when(type) {
                        AutocompleteType.MENTION -> "Members & Roles"
                        AutocompleteType.USER -> "Members"
                        AutocompleteType.CHANNEL -> "Channels"
                        AutocompleteType.EMOJI -> "Emojis"
                        else -> ""
                    }

                    Text(
                        text = headerTitle.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )

                    if (query.isNotEmpty()) {
                        Text(
                            text = "Matching \"$query\"",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
            }

            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val isSelected = index == selectedIndex
                    val underlineColor = MaterialTheme.colorScheme.primary
                    Surface(
                        onClick = { onItemSelected(item) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .drawBehind {
                                    if (isSelected) {
                                        val stroke = 2.dp.toPx()
                                        val y = size.height
                                        drawLine(
                                            color = underlineColor,
                                            start = androidx.compose.ui.geometry.Offset(0f, y),
                                            end = androidx.compose.ui.geometry.Offset(size.width, y),
                                            strokeWidth = stroke
                                        )
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val avatarSize = if (type == AutocompleteType.EMOJI) 32.dp else 28.dp
                            Box(modifier = Modifier.size(avatarSize)) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.icon != null) {
                                        val imageShape = when(type) {
                                            AutocompleteType.MENTION, AutocompleteType.USER -> CircleShape
                                            AutocompleteType.EMOJI -> RoundedCornerShape(8.dp)
                                            else -> RoundedCornerShape(8.dp)
                                        }
                                        AsyncImage(
                                            model = item.icon,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize().clip(imageShape),
                                            contentScale = if (type == AutocompleteType.EMOJI) ContentScale.Fit else ContentScale.Crop
                                        )
                                    } else if (item.iconType != null) {
                                        Icon(
                                            imageVector = item.iconType(),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp),
                                            tint = item.color ?: MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(item.title.take(1).uppercase(), style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }

                                if (item.status != null) {
                                    StatusIndicator(
                                        status = item.status,
                                        size = 10.dp,
                                        borderColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                    )
                                }
                            }
                            
                            Spacer(Modifier.width(12.dp))
                            
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    UsernameView(
                                        name = item.title,
                                        style = null,
                                        baseStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = item.color ?: MaterialTheme.colorScheme.onSurface,
                                        roleGradient = item.gradient,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (item.isBot) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "BOT",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (item.subtitle != null) {
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val isParamMode = type == AutocompleteType.COMMAND && items.firstOrNull()?.id?.startsWith("opt:") == true
            if (type == AutocompleteType.COMMAND && commandFilters.size > 1 && query.isBlank() && !isParamMode) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(commandFilters, key = { it.id ?: "all" }) { filter ->
                        val selected = selectedCommandAppId == filter.id
                        Surface(
                            onClick = {
                                autocompleteStore.setCommandAppFilter(
                                    filter.id,
                                    navigationStore.selectedGuild,
                                    navigationStore.selectedChannel
                                )
                            },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        ) {
                            Box(
                                modifier = Modifier.size(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (filter.iconUrl != null) {
                                    AsyncImage(
                                        model = filter.iconUrl,
                                        contentDescription = filter.label,
                                        modifier = Modifier.size(24.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (filter.id == "__builtin__") Icons.Filled.Terminal()
                                        else Icons.Filled.Group(),
                                        contentDescription = filter.label,
                                        modifier = Modifier.size(20.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant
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
