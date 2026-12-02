package me.lampu.lampcord.shared.ui.kit

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerIcon

@OptIn(ExperimentalComposeUiApi::class)
actual val HorizontalResizePointerIcon: PointerIcon =
    PointerIcon(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.E_RESIZE_CURSOR))
