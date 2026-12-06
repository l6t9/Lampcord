package me.lampu.lampcord.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.getPlatformName

class DesktopWindowChromeActions(
    val minimize: () -> Unit,
    val toggleMaximize: () -> Unit,
    val close: () -> Unit,
    val isMaximized: Boolean,
    val isFullscreen: Boolean,
)

val LocalDesktopWindowChrome = staticCompositionLocalOf<DesktopWindowChromeActions?> { null }
val LocalDesktopWindowDragModifier = staticCompositionLocalOf<Modifier> { Modifier }

@Composable
fun DesktopWindowTitleBarControls(modifier: Modifier = Modifier) {
    val chrome = LocalDesktopWindowChrome.current
    val hidden = chrome == null || chrome.isFullscreen || Settings.shared.enableSystemWindowFrame || getPlatformName() == "macos"
    if (hidden) {
        androidx.compose.foundation.layout.Spacer(modifier = modifier.size(width = 120.dp, height = 40.dp))
        return
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = chrome.minimize,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Rounded.Remove(),
                contentDescription = "Minimize",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(
            onClick = chrome.toggleMaximize,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Rounded.CropSquare(),
                contentDescription = if (chrome.isMaximized) "Restore" else "Maximize",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }
        IconButton(
            onClick = chrome.close,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Rounded.Close(),
                contentDescription = "Close",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
