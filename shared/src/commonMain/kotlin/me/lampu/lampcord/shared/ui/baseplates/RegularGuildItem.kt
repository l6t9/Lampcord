package me.lampu.lampcord.shared.ui.baseplates

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.ui.theme.RequiemColors

/**
 * How the selected/unread state of a guild item is drawn.
 *
 * [RAIL] is the Discord-style capsule pinned to the left edge of the vertical
 * server rail. [FLOATING] is the Material 3 Expressive treatment used by the
 * horizontal floating server bar: an animated cookie-shaped well behind the
 * icon plus a small unread dot underneath it.
 */
enum class GuildIndicatorStyle { RAIL, FLOATING }

@Composable
fun RegularGuildItem(
    isSelected: Boolean,
    isUnread: Boolean = false,
    isMuted: Boolean = false,
    isMonogram: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = Color.Transparent,
    unselectedColor: Color = Color.Transparent,
    monogramSelectedColor: Color = Color.Transparent,
    monogramUnselectedColor: Color = Color.Transparent,
    shape: androidx.compose.ui.graphics.Shape? = null,
    indicatorStyle: GuildIndicatorStyle = GuildIndicatorStyle.FLOATING,
    selectionSeed: String = "",
    unreadOnLeft: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val resolvedShape = shape ?: if (Settings.shared.guildIconShape == "circle") CircleShape else RoundedCornerShape(12.dp)
    val interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val showHoverIndicator = isHovered && !isSelected
    val reduceMotion = Settings.shared.reduceMotion

    val indicatorFraction by animateFloatAsState(
        targetValue = when {
            isSelected -> 0.8f
            showHoverIndicator -> 0.4f
            isUnread && !isMuted -> 0.15f
            else -> 0f
        },
        label = "indicatorFraction",
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
    )

    val indicatorAlpha by animateFloatAsState(
        targetValue = if (isSelected || (isUnread && !isMuted) || showHoverIndicator) 1f else 0f,
        label = "indicatorAlpha",
        animationSpec = if (reduceMotion) snap() else spring()
    )

    val backgroundColor by animateColorAsState(
        if (isSelected || isHovered) selectedColor else unselectedColor,
        label = "backgroundColor",
        animationSpec = if (reduceMotion) snap() else spring()
    )

    val monogramColor by animateColorAsState(
        if (isSelected || isHovered) monogramSelectedColor else monogramUnselectedColor,
        label = "monogramColor",
        animationSpec = if (reduceMotion) snap() else spring()
    )

    // Discord guild icons are rounded squares (radius = size/3, i.e. 16dp for 48dp). DMs can pass CircleShape.

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .hoverable(interactionSource)
            .clickableCursor(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {

            if (indicatorStyle == GuildIndicatorStyle.FLOATING) {
                // M3E well behind the icon; painted oversized via a graphics
                // layer so it frames the icon without affecting layout.
                FloatingGuildWell(
                    active = isSelected,
                    seed = selectionSeed,
                    modifier = Modifier.size(48.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(resolvedShape)
                    .background(backgroundColor),
                contentAlignment = Alignment.Center
            ) {
                if (isMonogram) {
                    CompositionLocalProvider(LocalContentColor provides monogramColor) {
                        content()
                    }
                } else {
                    content()
                }
            }

            if (indicatorStyle == GuildIndicatorStyle.RAIL) {
                // TSX GuildsBarAnimatedItemWrapper: unread = 8x8 dot, selected = 8x40
                // capsule (radius 4) at the rail's left edge. Drawn above the icon and
                // without an alpha animation so it can never be covered or vanish.
                val showIndicator = isSelected || (isUnread && !isMuted) || showHoverIndicator
                if (showIndicator) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            // TSX indicator is 8dp wide at left:-4, so only 4dp is
                            // visible at the rail edge (a slim pill/dot, not a fat
                            // circular pill).
                            .offset(x = (-4).dp)
                            .size(width = 8.dp, height = if (isSelected) 40.dp else 8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isSelected || showHoverIndicator) MaterialTheme.colorScheme.onSurface else RequiemColors.InteractiveMuted
                            )
                    )
                }
            } else if (isUnread && !isMuted && !isSelected) {
                if (unreadOnLeft) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (-4).dp)
                            .size(width = 8.dp, height = 8.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(RequiemColors.InteractiveMuted)
                    )
                } else {
                    FloatingGuildUnreadDot(
                        modifier = Modifier
                            .offset(y = 27.dp)
                            .graphicsLayer(clip = false)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingGuildWell(
    active: Boolean,
    seed: String = "",
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    modifier: Modifier = Modifier
) {
    val reduceMotion = Settings.shared.reduceMotion
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        label = "FloatingGuildWellProgress",
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    )
    if (progress <= 0.01f) return
    val wellShape = me.lampu.lampcord.shared.ui.utils.guildSelectionShape(
        seed.ifEmpty { "guild" }
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                // The well is painted larger than its measured 48dp cell so
                // it frames the icon without widening the bar's layout.
                val scale = (0.55f + 0.45f * progress) * 1.2f
                scaleX = scale
                scaleY = scale
                alpha = progress
            }
            .clip(wellShape)
            .background(color)
    )
}

@Composable
internal fun FloatingGuildUnreadDot(
    modifier: Modifier = Modifier,
    color: Color = RequiemColors.InteractiveMuted
) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}
