package me.lampu.lampcord.shared.utils

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import me.lampu.lampcord.shared.settings.Settings

fun HapticFeedback.performIfEnabled(type: HapticFeedbackType) {
    if (Settings.shared.hapticFeedback) {
        runCatching { performHapticFeedback(type) }
    }
}
