@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.kit.handCursor

/**
 * Groups context actions the way Metrolist builds its menus: one connected
 * group per [ContextMenuItem.group], in first-seen order, empty groups removed.
 */
internal fun groupContextMenuItems(items: List<ContextMenuItem>): List<Pair<String?, List<ContextMenuItem>>> {
    val groups = linkedMapOf<String?, MutableList<ContextMenuItem>>()
    items.forEach { item ->
        groups.getOrPut(item.group) { mutableListOf() }.add(item)
    }
    return groups.entries.map { it.key to it.value.toList() }
}

/**
 * Copies the group's outer corner radii onto the first/last item shapes, so
 * the item cards fill the group's rounded outer corners exactly. Without this
 * the default item shape (smaller outer radius) lets the group surface peek
 * through at the corners, which reads as "less rounded until hovered".
 */
internal fun matchMenuGroupCorners(item: Shape, group: Shape, index: Int, count: Int): Shape {
    val itemShape = item as? CornerBasedShape ?: return item
    val groupShape = group as? CornerBasedShape ?: return item
    return itemShape.copy(
        topStart = if (index == 0) groupShape.topStart else itemShape.topStart,
        topEnd = if (index == 0) groupShape.topEnd else itemShape.topEnd,
        bottomStart = if (index == count - 1) groupShape.bottomStart else itemShape.bottomStart,
        bottomEnd = if (index == count - 1) groupShape.bottomEnd else itemShape.bottomEnd
    )
}

/**
 * Desktop/popup variant of the context menu. Each group is a Material 3
 * Expressive menu group, so items connect with round outer corners and small
 * inner corners like Metrolist's desktop menus: separated card groups with
 * side insets instead of flat rows and dividers.
 */
@Composable
internal fun ContextMenuDropdownContent(
    items: List<ContextMenuItem>,
    header: (@Composable () -> Unit)?,
    reactions: (@Composable (onDismiss: () -> Unit) -> Unit)?,
    onDismiss: () -> Unit
) {
    val groups = remember(items) { groupContextMenuItems(items) }

    Column(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        header?.let {
            Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                it()
            }
        }

        reactions?.let {
            Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                it(onDismiss)
            }
        }

        groups.forEachIndexed { groupIndex, (_, groupItems) ->
            // Keep the connected corners in the resting state too: the default
            // inactive shape is less rounded, so the group would visually
            // shrink after a hover instead of staying consistent.
            val groupShapes = MenuDefaults.groupShape(groupIndex, groups.size)
            DropdownMenuGroup(
                shapes = groupShapes.copy(inactiveShape = groupShapes.shape),
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                groupItems.forEachIndexed { index, item ->
                    DropdownMenuItem(
                        modifier = Modifier.handCursor(),
                        onClick = {
                            onDismiss()
                            item.onClick()
                        },
                        text = {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = item.color ?: Color.Unspecified
                            )
                        },
                        supportingText = item.description?.let { description ->
                            {
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        leadingIcon = item.leadingContent ?: item.icon?.let { icon ->
                            {
                                Icon(
                                    imageVector = icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                                    tint = item.color ?: MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        shape = matchMenuGroupCorners(
                            MenuDefaults.itemShape(index, groupItems.size).shape,
                            groupShapes.shape,
                            index,
                            groupItems.size
                        )
                    )
                }
            }
        }
    }
}

/**
 * Bottom-sheet variant of the context menu. Keeps Lampcord's sheet container
 * but presents actions as Metrolist-style grouped cards: medium-height rows on
 * a high surface, rounded group edges and tight inner spacing.
 */
@Composable
internal fun ContextMenuSheetContent(
    items: List<ContextMenuItem>,
    header: (@Composable () -> Unit)?,
    reactions: (@Composable (onDismiss: () -> Unit) -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val groups = remember(items) { groupContextMenuItems(items) }
    val haptic = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth()) {
        if (header != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(28.dp)
            ) {
                Box(modifier = Modifier.padding(20.dp)) {
                    header()
                }
            }
        }

        if (reactions != null) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                reactions(onDismiss)
            }
        }

        groups.forEachIndexed { groupIndex, (_, groupItems) ->
            Spacer(Modifier.height(if (groupIndex == 0) 4.dp else 12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                groupItems.forEachIndexed { index, item ->
                    val isFirst = index == 0
                    val isLast = index == groupItems.lastIndex
                    val shape = RoundedCornerShape(
                        topStart = if (isFirst) 28.dp else 6.dp,
                        topEnd = if (isFirst) 28.dp else 6.dp,
                        bottomStart = if (isLast) 28.dp else 6.dp,
                        bottomEnd = if (isLast) 28.dp else 6.dp
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDismiss()
                                item.onClick()
                            },
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.leadingContent != null) {
                                item.leadingContent.invoke()
                                Spacer(Modifier.width(16.dp))
                            } else {
                                item.icon?.let { icon ->
                                    Icon(
                                        imageVector = icon(),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        tint = item.color ?: MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(16.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = item.color ?: Color.Unspecified,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                item.description?.let { description ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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
