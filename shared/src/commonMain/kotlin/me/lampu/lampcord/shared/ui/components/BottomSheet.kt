package me.lampu.lampcord.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

@Stable
class BottomSheetState(
    private val coroutineScope: CoroutineScope,
    private val animatable: Animatable<Dp, AnimationVector1D>,
    val collapsedBound: Dp,
) {
    var expandedBound: Dp by mutableStateOf(collapsedBound)
        internal set

    val value by animatable.asState()

    val progress by derivedStateOf {
        if (expandedBound > collapsedBound) {
            ((value - collapsedBound) / (expandedBound - collapsedBound)).coerceIn(0f, 1f)
        } else 0f
    }

    val isCollapsed by derivedStateOf { abs(value.value - collapsedBound.value) < 0.5f }
    val isExpanded by derivedStateOf { abs(value.value - expandedBound.value) < 0.5f }

    private val spec: AnimationSpec<Dp> = spring(dampingRatio = 0.82f, stiffness = 450f)

    fun expand() {
        coroutineScope.launch { animatable.animateTo(expandedBound, spec) }
    }

    fun collapse() {
        coroutineScope.launch { animatable.animateTo(collapsedBound, spec) }
    }

    fun snapTo(target: Dp) {
        coroutineScope.launch { animatable.snapTo(target.coerceIn(collapsedBound, expandedBound)) }
    }

    fun performFling(velocity: Float) {
        if (velocity < -250f) expand() else if (velocity > 250f) collapse()
        else {
            val mid = collapsedBound + (expandedBound - collapsedBound) / 2
            if (value < mid) collapse() else expand()
        }
    }

    fun dispatchDragDelta(delta: Dp) {
        coroutineScope.launch {
            val newValue = (value - delta).coerceIn(collapsedBound, expandedBound)
            animatable.snapTo(newValue)
        }
    }
}

@Composable
fun rememberBottomSheetState(collapsedBound: Dp): BottomSheetState {
    val scope = rememberCoroutineScope()
    val animatable = remember { Animatable(collapsedBound, Dp.VectorConverter) }
    return remember(collapsedBound) { BottomSheetState(scope, animatable, collapsedBound) }
}

@Composable
fun BottomSheet(
    state: BottomSheetState,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    collapsedContent: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(state.value)
            .pointerInput(state) {
                val tracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onVerticalDrag = { change, dragAmount ->
                        tracker.addPointerInputChange(change)
                        change.consume()
                        val deltaDp = with(density) { dragAmount.toDp() }
                        state.dispatchDragDelta(deltaDp)
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().y
                        state.performFling(velocity)
                    },
                    onDragCancel = { state.performFling(0f) }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = state.progress }
        ) {
            if (state.progress > 0.01f) content()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(state.collapsedBound)
                .graphicsLayer { alpha = 1f - state.progress }
        ) {
            if (state.progress < 0.99f) collapsedContent()
        }
    }
}


