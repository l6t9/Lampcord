package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.core.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.lampu.lampcord.shared.settings.Settings
import kotlin.math.abs
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.utils.getPlatformName

enum class DiscordPanelValue {
    Start, Center, End
}

class DiscordPanelsState(
    initialValue: DiscordPanelValue = DiscordPanelValue.Center
) {
    var currentValue by mutableStateOf(initialValue)
    var offset by mutableFloatStateOf(0f)
    var progress by mutableFloatStateOf(0f)
    var startPanelWidthPx by mutableFloatStateOf(0f)
    var endPanelWidthPx by mutableFloatStateOf(0f)

    /** Incremented to jump to the current panel value without animating. */
    var snapRequest by mutableIntStateOf(0)
    var lastHandledSnap by mutableIntStateOf(0)

    fun openStart() {
        currentValue = DiscordPanelValue.Start
    }

    fun openEnd() {
        currentValue = DiscordPanelValue.End
    }

    fun close() {
        currentValue = DiscordPanelValue.Center
    }

    /** Closes the panel immediately, e.g. when a route must not slide with it. */
    fun snapClosed() {
        currentValue = DiscordPanelValue.Center
        offset = 0f
        snapRequest++
    }

    /** Jumps to a panel without animating, used when a route swap must be instant. */
    fun snapTo(value: DiscordPanelValue) {
        currentValue = value
        offset = 0f
        snapRequest++
    }
}

@Composable
fun rememberDiscordPanelsState(
    initialValue: DiscordPanelValue = DiscordPanelValue.Center
): DiscordPanelsState {
    return remember { DiscordPanelsState(initialValue) }
}

@Composable
fun DiscordPanels(
    state: DiscordPanelsState,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    swipeToStartEnabled: Boolean = swipeEnabled,
    swipeToEndEnabled: Boolean = swipeEnabled,
    startPanel: @Composable BoxScope.() -> Unit,
    endPanel: @Composable BoxScope.() -> Unit,
    centerPanel: @Composable BoxScope.() -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.currentValue) {
        if (getPlatformName() == "android" && state.currentValue != DiscordPanelValue.Center) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenWidth = maxWidth
        val isOverlapping = true

        val startPanelWidth = screenWidth
        val endPanelWidth = screenWidth

        val startPanelWidthPx = with(density) { startPanelWidth.toPx() }
        val endPanelWidthPx = with(density) { endPanelWidth.toPx() }

        state.startPanelWidthPx = startPanelWidthPx
        state.endPanelWidthPx = endPanelWidthPx

        val reduceMotion = Settings.shared.reduceMotion

        val targetOffset = when (state.currentValue) {
            DiscordPanelValue.Start -> startPanelWidthPx
            DiscordPanelValue.Center -> 0f
            DiscordPanelValue.End -> -endPanelWidthPx
        }

        // TSX PanelsConfig (ANDROID): open = 250ms, close = 200ms, standard
        // easing (decelerated when settling a swipe).
        val panelSpec = tween<Float>(
            durationMillis = if (state.currentValue == DiscordPanelValue.Center) 200 else 250,
            easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        )

        // Drag must be 1:1 with the finger (TSX updates the shared value
        // directly); only the settle after release is animated.
        val offsetAnim = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(state.currentValue, state.offset, state.snapRequest) {
            if (state.offset != 0f) {
                offsetAnim.snapTo(targetOffset + state.offset)
            } else if (state.snapRequest != state.lastHandledSnap) {
                state.lastHandledSnap = state.snapRequest
                offsetAnim.snapTo(targetOffset)
            } else {
                offsetAnim.animateTo(targetOffset, if (reduceMotion) snap() else panelSpec)
            }
        }
        val animatedOffset = offsetAnim.value

        val progress = if (animatedOffset >= 0) {
            (animatedOffset / startPanelWidthPx).coerceIn(0f, 1f)
        } else {
            (animatedOffset / endPanelWidthPx).coerceIn(-1f, 0f)
        }
        state.progress = progress
        val absProgress = abs(progress)

        val effectiveSwipeEnabled = swipeEnabled || swipeToStartEnabled || swipeToEndEnabled

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (effectiveSwipeEnabled) {
                        Modifier.draggable(
                            orientation = Orientation.Horizontal,
                            state = rememberDraggableState { delta ->
                                val canDrag = when (state.currentValue) {
                                    DiscordPanelValue.Center -> {
                                        if (delta > 0f) swipeToStartEnabled
                                        else if (delta < 0f) swipeToEndEnabled
                                        else true
                                    }
                                    DiscordPanelValue.Start -> delta < 0f || state.offset < 0f || swipeToStartEnabled
                                    DiscordPanelValue.End -> delta > 0f || state.offset > 0f || swipeToEndEnabled
                                }
                                if (canDrag || state.offset != 0f) {
                                    val newOffset = state.offset + delta
                                    val minAllowed = if (swipeToEndEnabled || state.currentValue == DiscordPanelValue.End) -endPanelWidthPx else 0f
                                    val maxAllowed = if (swipeToStartEnabled || state.currentValue == DiscordPanelValue.Start) startPanelWidthPx else 0f
                                    state.offset = (targetOffset + newOffset).coerceIn(minAllowed, maxAllowed) - targetOffset
                                }
                            },
                            onDragStopped = { velocity ->
                                val currentTotalOffset = targetOffset + state.offset
                                val minFlingVelocity = with(density) { 400.dp.toPx() }
                                val isFling = abs(velocity) > minFlingVelocity
                                val isRightSwipe = velocity > 0f

                                state.currentValue = when {
                                    isFling -> {
                                        if (isRightSwipe) {
                                            when (state.currentValue) {
                                                DiscordPanelValue.End -> DiscordPanelValue.Center
                                                else -> if (swipeToStartEnabled) DiscordPanelValue.Start else DiscordPanelValue.Center
                                            }
                                        } else {
                                            when (state.currentValue) {
                                                DiscordPanelValue.Start -> DiscordPanelValue.Center
                                                else -> if (swipeToEndEnabled) DiscordPanelValue.End else DiscordPanelValue.Center
                                            }
                                        }
                                    }
                                    currentTotalOffset > startPanelWidthPx * 0.45f -> if (swipeToStartEnabled) DiscordPanelValue.Start else DiscordPanelValue.Center
                                    currentTotalOffset < -endPanelWidthPx * 0.45f -> if (swipeToEndEnabled) DiscordPanelValue.End else DiscordPanelValue.Center
                                    else -> DiscordPanelValue.Center
                                }
                                state.offset = 0f
                            }
                        )
                    } else Modifier
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(startPanelWidth)
                    .graphicsLayer {
                        val isEffectivelyVisible = progress > 0.001f || state.currentValue == DiscordPanelValue.Start
                        alpha = if (isEffectivelyVisible) 1f else 0f
                        clip = false
                        shadowElevation = 0f
                        transformOrigin = TransformOrigin(0.5f, 0f)

                        translationX = 0f
                        scaleX = 1f
                        scaleY = 1f
                    }
                    .zIndex(if (progress > 0) 1f else 0f)
            ) {
                startPanel()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .graphicsLayer {
                        translationX = if (isOverlapping) {
                            if (animatedOffset > 0) animatedOffset else 0f
                        } else {
                            animatedOffset
                        }

                        shape = RoundedCornerShape(0.dp)
                        clip = false

                        transformOrigin = when {
                            reduceMotion -> TransformOrigin(0.5f, 0f)
                            progress > 0f -> TransformOrigin(1f, 0f)
                            progress < 0f -> TransformOrigin(0f, 0f)
                            else -> TransformOrigin(0.5f, 0f)
                        }

                        // The panel that is being overlapped must stay static.
                        scaleX = 1f
                        scaleY = 1f
                        shadowElevation = 0f
                    }
            ) {
                centerPanel()

                if (absProgress > 0.01f) {
                    val scrimColor = MaterialTheme.colorScheme.scrim
                    val scrimAlpha = absProgress * scrimColor.alpha

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = scrimAlpha))
                            .clickableCursor(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                state.close()
                            }
                    )
                }
            }

            val endSheetVisible = progress < -0.001f || state.currentValue == DiscordPanelValue.End
            if (endSheetVisible) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(endPanelWidth)
                        .align(Alignment.CenterEnd)
                        .zIndex(3f)
                        .graphicsLayer {
                            val isEffectivelyVisible = progress < -0.001f || state.currentValue == DiscordPanelValue.End
                            alpha = if (isEffectivelyVisible) 1f else 0f
                            transformOrigin = TransformOrigin(0.5f, 0f)

                            translationX = if (progress < 0) endPanelWidthPx * (1f + progress) else endPanelWidthPx
                            shadowElevation = 0f
                            scaleX = 1f
                            scaleY = 1f
                            shape = RoundedCornerShape(0.dp)
                            clip = false
                        },
                    shape = RoundedCornerShape(0.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        endPanel()
                    }
                }
            }
        }
    }
}
