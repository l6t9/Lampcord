package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.state.BadgeStore
import me.lampu.lampcord.shared.utils.ResourceLoader
import me.lampu.lampcord.shared.utils.showToast
import org.koin.compose.koinInject
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.kit.handCursor
import me.lampu.lampcord.shared.ui.rememberLinkOpener
import me.lampu.lampcord.shared.utils.getPlatformName

/** One badge in a [ConnectedBadgeStrip]. */
data class BadgeEntry(
    val label: String,
    val iconModel: Any?,
    val link: String? = null
)

private const val BADGE_VISIBLE_LIMIT = 6
private val BadgeOuterRadius = 16.dp
private val BadgeInnerRadius = 5.dp

private fun badgeSegmentShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(BadgeOuterRadius)
    index == 0 -> RoundedCornerShape(
        topStart = BadgeOuterRadius,
        bottomStart = BadgeOuterRadius,
        topEnd = BadgeInnerRadius,
        bottomEnd = BadgeInnerRadius
    )
    index == count - 1 -> RoundedCornerShape(
        topStart = BadgeInnerRadius,
        bottomStart = BadgeInnerRadius,
        topEnd = BadgeOuterRadius,
        bottomEnd = BadgeOuterRadius
    )
    else -> RoundedCornerShape(BadgeInnerRadius)
}

/**
 * Badges as one row of connected Material 3 Expressive segments instead of a
 * plain dark pill. Only [BADGE_VISIBLE_LIMIT] badges are shown at first; when
 * there are more, a split button at the end expands the row or opens a menu
 * with the remaining badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectedBadgeStrip(
    badges: List<BadgeEntry>,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 20.dp,
    visibleLimit: Int = BADGE_VISIBLE_LIMIT,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    if (badges.isEmpty()) return

    val openLink = rememberLinkOpener()
    val isTouchPlatform = getPlatformName() == "android" || getPlatformName() == "ios"
    var menuOpen by remember { mutableStateOf(false) }
    val overflow = badges.size > visibleLimit
    // The first limit-1 badges are plain segments. When there are more, the
    // last visible badge becomes the main half of a split button and its
    // chevron half lists the remaining badges, so no "+N" counter is needed.
    val plainBadges = if (overflow) badges.take(visibleLimit - 1) else badges
    val splitBadge = if (overflow) badges[visibleLimit - 1] else null
    val extraBadges = if (overflow) badges.drop(visibleLimit) else emptyList()
    val segmentCount = plainBadges.size + if (splitBadge != null) 2 else 0

    fun openBadge(badge: BadgeEntry) {
        badge.link?.let(openLink) ?: showToast(badge.label)
    }

    @Composable
    fun BadgeSegment(badge: BadgeEntry, index: Int) {
        ExpressiveTooltip(
            anchorPosition = TooltipAnchorPosition.Above,
            content = tooltipText(badge.label),
            anchor = {
                Surface(
                    onClick = { openBadge(badge) },
                    shape = badgeSegmentShape(index, segmentCount),
                    color = containerColor,
                    contentColor = contentColor,
                    modifier = Modifier.size(32.dp).handCursor()
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = badge.iconModel,
                            contentDescription = badge.label,
                            modifier = Modifier.size(badgeSize)
                        )
                    }
                }
            }
        )
    }

    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        plainBadges.forEachIndexed { index, badge ->
            BadgeSegment(badge, index)
        }

        if (splitBadge != null) {
            BadgeSegment(splitBadge, segmentCount - 2)
            Box {
                Surface(
                    onClick = { menuOpen = true },
                    shape = badgeSegmentShape(segmentCount - 1, segmentCount),
                    color = containerColor,
                    contentColor = contentColor.copy(alpha = 0.8f),
                    modifier = Modifier.size(width = 26.dp, height = 32.dp).handCursor()
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown(),
                            contentDescription = "More badges",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (isTouchPlatform && menuOpen) {
                    DiscordBottomSheet(
                        onDismissRequest = { menuOpen = false },
                        sheetState = rememberDiscordSheetState(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        dragHandle = { BottomSheetDefaults.DragHandle() }
                    ) {
                        ContextMenuSheetContent(
                            items = extraBadges.map { badge ->
                                ContextMenuItem(
                                    label = badge.label,
                                    leadingContent = {
                                        AsyncImage(
                                            model = badge.iconModel,
                                            contentDescription = badge.label,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    onClick = { openBadge(badge) }
                                )
                            },
                            header = null,
                            reactions = null,
                            onDismiss = { menuOpen = false },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuOpen && !isTouchPlatform,
                    onDismissRequest = { menuOpen = false },
                    shape = RoundedCornerShape(28.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp
                ) {
                    ContextMenuDropdownContent(
                        items = extraBadges.map { badge ->
                            ContextMenuItem(
                                label = badge.label,
                                leadingContent = {
                                    AsyncImage(
                                        model = badge.iconModel,
                                        contentDescription = badge.label,
                                        modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                                    )
                                },
                                onClick = { openBadge(badge) }
                            )
                        },
                        header = null,
                        reactions = null,
                        onDismiss = { menuOpen = false }
                    )
                }
            }
        }
    }
}

internal fun customBadgeIconModel(icon: String): Any? =
    if (icon.startsWith("http://") || icon.startsWith("https://") ||
        icon.startsWith("file://") || icon.startsWith("content://")
    ) {
        icon
    } else {
        ResourceLoader.readBytes(icon)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomBadgesView(
    userId: String,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 20.dp,
    @Suppress("UNUSED_PARAMETER") spacing: Dp = 4.dp,
    @Suppress("UNUSED_PARAMETER") showBackground: Boolean = true,
    roleIds: Collection<String> = emptyList(),
    badgeStore: BadgeStore = koinInject()
) {
    val lampcordBadges by badgeStore.lampcordBadges.collectAsState()

    val badges = remember(userId, roleIds, lampcordBadges) {
        badgeStore.getUserBadges(userId, roleIds)
    }

    if (badges.isEmpty()) return

    val entries = remember(badges) {
        badges.mapNotNull { badge ->
            badge.icon?.let { icon ->
                BadgeEntry(
                    label = badge.name,
                    iconModel = customBadgeIconModel(icon)
                )
            }
        }
    }

    ConnectedBadgeStrip(
        badges = entries,
        badgeSize = badgeSize,
        modifier = modifier
    )
}
