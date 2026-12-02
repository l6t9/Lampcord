package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    var showSheet by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(openRequest) {
        if (openRequest > 0) showSheet = true
    }

    Box(
        modifier = modifier.pointerInput(items, enabled, respectChildGestures) {
            if (!enabled) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val pass = if (respectChildGestures) PointerEventPass.Final else PointerEventPass.Initial
                    val down = awaitFirstDown(pass = pass, requireUnconsumed = false)
                    if (respectChildGestures && down.isConsumed) continue

                    val longPressTriggered = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent(pass)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || respectChildGestures && change.isConsumed) {
                                return@withTimeoutOrNull false
                            }
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                return@withTimeoutOrNull false
                            }
                        }
                    } == null

                    if (longPressTriggered) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showSheet = true
                        
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change != null) {
                                change.consume()
                                if (!change.pressed) break
                            } else {
                                break
                            }
                        }
                    }
                }
            }
        }
    ) {
        content()
    }

    if (showSheet) {
        DiscordBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            dragHandle = null
        ) {
            ContextMenuSheetContent(
                items = items,
                header = header,
                reactions = reactions,
                onDismiss = { showSheet = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp)
            )
        }
    }
}
