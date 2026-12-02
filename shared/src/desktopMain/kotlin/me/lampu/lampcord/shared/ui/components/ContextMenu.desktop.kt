package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import me.lampu.lampcord.shared.ui.kit.handCursor

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
actual fun ContextMenu(
    items: List<ContextMenuItem>,
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    header: (@Composable () -> Unit)?,
    reactions: (@Composable (onDismiss: () -> Unit) -> Unit)?,
    enabled: Boolean,
    respectChildGestures: Boolean,
    openRequest: Int,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var offset by remember { mutableStateOf(DpOffset.Zero) }
    val density = LocalDensity.current

    LaunchedEffect(openRequest) {
        if (openRequest > 0) expanded = true
    }

    Box(
        modifier = modifier
            .pointerInput(items, enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val down = event.changes.find { it.changedToDown() } ?: continue

                        if (event.buttons.isSecondaryPressed) {
                            if (down.isConsumed) continue
                            offset = with(density) { DpOffset(down.position.x.toDp(), down.position.y.toDp()) }
                            expanded = true
                            down.consume()
                            continue
                        }
                        if (down.type == PointerType.Mouse) continue

                        val longPressed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val nextEvent = awaitPointerEvent(PointerEventPass.Main)
                                val change = nextEvent.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) return@withTimeoutOrNull false
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    return@withTimeoutOrNull false
                                }
                            }
                            false
                        } ?: true

                        if (!longPressed) continue

                        offset = with(density) { DpOffset(down.position.x.toDp(), down.position.y.toDp()) }
                        expanded = true
                        down.consume()
                    }
                }
            }
            .clip(shape)
    ) {
        content()
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = offset,
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 8.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .widthIn(min = 220.dp, max = 380.dp)
        ) {
            ContextMenuDropdownContent(
                items = items,
                header = header,
                reactions = reactions,
                onDismiss = { expanded = false }
            )
        }
    }
}
