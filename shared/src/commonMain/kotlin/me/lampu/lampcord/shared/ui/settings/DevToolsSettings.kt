package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject

@Composable
fun DevToolsSettingsScreen(
    onBack: () -> Unit,
    onOpenDebugLogs: () -> Unit = {},
) {
    val gatewayManager: GatewayManager = koinInject()
    val voiceStore: VoiceStore = koinInject()
    val verboseLoggingState = remember { mutableStateOf(Settings.shared.verboseLogging) }
    val voiceStatus = voiceStore.connection

    SettingsSubScreen(title = "DevTools", onNavigateBack = onBack) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
            Text(
                "Voice: ${voiceStatus.phase}" +
                    (voiceStatus.error?.let { " · $it" } ?: "") +
                    (voiceStatus.verificationCode.takeIf { it.isNotBlank() }?.let { " · code $it" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Platform: ${getPlatformName()}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("Logging", style = MaterialTheme.typography.titleMedium)
            TextButton(
                onClick = {
                    
                    val next = !verboseLoggingState.value
                    verboseLoggingState.value = next
                    Settings.shared.verboseLogging = next
                    Logging.debugEnabled = next
                },
                shapes = ButtonDefaults.shapes()
            ) {
                Text(if (verboseLoggingState.value) "Disable verbose logging" else "Enable verbose logging")
            }
            TextButton(onClick = onOpenDebugLogs, shapes = ButtonDefaults.shapes()) { Text("Open debug logs") }
            TextButton(
                onClick = {
                    val info = buildString {
                        appendLine("platform=${getPlatformName()}")
                        appendLine("voice=${voiceStatus.phase}")
                        voiceStatus.error?.let { appendLine("voiceError=$it") }
                        appendLine("verboseLogging=${Settings.shared.verboseLogging}")
                    }
                    setClipboardText(info)
                },
                shapes = ButtonDefaults.shapes()
            ) { Text("Copy diagnostics") }
        }
    }
}
