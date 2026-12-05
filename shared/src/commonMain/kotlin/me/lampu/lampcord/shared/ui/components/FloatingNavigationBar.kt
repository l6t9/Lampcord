@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class FloatingNavItem<T>(
    val key: T,
    val label: String,
    val icon: @Composable (selected: Boolean) -> Unit,
    val modifier: Modifier = Modifier,
)

private val FloatingBarHeight = 64.dp
private val FloatingItemHeight = 48.dp
private val FloatingBarShadow = 6.dp

@Composable
fun <T> FloatingNavigation(
    items: List<FloatingNavItem<T>>,
    selectedKey: T?,
    onSelect: (T) -> Unit,
    navigationVisible: Boolean,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    separateKey: T? = null,
    onBarHeightChanged: (Dp) -> Unit = {},
) {
    val density = LocalDensity.current
    val pillItems = if (separateKey != null) items.filter { it.key != separateKey } else items
    val separateItem = if (separateKey != null) items.firstOrNull { it.key == separateKey } else null
    AnimatedVisibility(
        visible = navigationVisible,
        modifier = modifier,
        enter = expandVertically(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f), expandFrom = Alignment.Bottom),
        exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f), shrinkTowards = Alignment.Bottom),
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth()
                .windowInsetsPadding(ShortNavigationBarDefaults.windowInsets)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                .onSizeChanged { size -> onBarHeightChanged(with(density) { size.height.toDp() }) },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.wrapContentWidth().height(FloatingBarHeight),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = FloatingBarShadow,
            ) {
                Row(
                    modifier = Modifier.wrapContentWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    pillItems.forEach { item ->
                        FloatingNavigationItem(
                            item = item,
                            selected = item.key == selectedKey,
                            onClick = { onSelect(item.key) },
                            showLabel = showLabels,
                            modifier = item.modifier,
                        )
                    }
                }
            }

            if (separateItem != null) {
                val selected = separateItem.key == selectedKey
                val container by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    label = "floatingSeparateContainer",
                )
                val content by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    label = "floatingSeparateContent",
                )
                Surface(
                    onClick = { onSelect(separateItem.key) },
                    modifier = Modifier.size(FloatingBarHeight).then(separateItem.modifier),
                    shape = CircleShape,
                    color = container,
                    contentColor = content,
                    shadowElevation = FloatingBarShadow,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        separateItem.icon(selected)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> FloatingNavigationItem(
    item: FloatingNavItem<T>,
    selected: Boolean,
    onClick: () -> Unit,
    showLabel: Boolean,
    modifier: Modifier = Modifier,
) {
    val indicator by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f),
        label = "floatingItemIndicator",
    )
    val contentColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "floatingItemContent",
    )
    Row(
        modifier = modifier
            .height(FloatingItemHeight)
            .clip(CircleShape)
            .background(indicator)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { item.icon(selected) }
        AnimatedVisibility(
            visible = selected && showLabel,
            enter = fadeIn() + expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)),
            exit = fadeOut() + shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = item.label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
