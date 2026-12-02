package me.lampu.lampcord.shared.ui.components

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler as NavigationEventBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

@Composable
actual fun PlatformRootBackHandler(
    enabled: Boolean,
    onBack: () -> Boolean,
    onExit: () -> Unit,
) {
    val state = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationEventBackHandler(
        state = state,
        isBackEnabled = enabled,
    ) {
        if (!onBack()) onExit()
    }
}
