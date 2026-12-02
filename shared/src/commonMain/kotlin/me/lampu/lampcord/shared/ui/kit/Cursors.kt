package me.lampu.lampcord.shared.ui.kit

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon

/** Left-right resize cursor used by the pane drag handles. */
@OptIn(ExperimentalComposeUiApi::class)
expect val HorizontalResizePointerIcon: PointerIcon

@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.resizeCursor(): Modifier = pointerHoverIcon(HorizontalResizePointerIcon)
