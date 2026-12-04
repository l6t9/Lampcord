package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.VoiceStore
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsGroup
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsItem
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.components.settings.switchSettingsItem
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.Logging
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject

@Composable
fun DevToolsSettingsScreen(onBack: () -> Unit) {
    var showDebugLogs by remember { mutableStateOf(false) }
    if (showDebugLogs) {
        DebugLogScreen(onBack = { showDebugLogs = false })
        return
    }
    SettingsSubScreen(title = "DevTools", onNavigateBack = onBack) {
        DevToolsSettingsContent(onOpenDebugLogs = { showDebugLogs = true })
    }
}

@Composable
fun DevToolsSettingsContent(
    onOpenDebugLogs: () -> Unit = {},
    voiceStore: VoiceStore = koinInject(),
) {
    var verboseLogging by remember { mutableStateOf(Settings.shared.verboseLogging) }
    val voiceStatus = voiceStore.connection

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Material3SettingsGroup(
            title = "Logging",
            items = listOf(
                switchSettingsItem(
                    title = "Verbose logging",
                    description = "Capture debug-level logs for troubleshooting",
                    checked = verboseLogging,
                    onCheckedChange = {
                        verboseLogging = it
                        Settings.shared.verboseLogging = it
                        Logging.debugEnabled = it
                    },
                ),
                Material3SettingsItem(
                    icon = { Icons.Rounded.Info() },
                    title = { Text("Debug logs") },
                    description = { Text("View, filter, and copy live application logs") },
                    onClick = onOpenDebugLogs,
                ),
            ),
        )

        Material3SettingsGroup(
            title = "Diagnostics",
            items = listOf(
                Material3SettingsItem(
                    icon = { Icons.Rounded.Info() },
                    title = { Text("Platform") },
                    description = { Text(getPlatformName()) },
                ),
                Material3SettingsItem(
                    icon = { Icons.Rounded.Info() },
                    title = { Text("Voice") },
                    description = {
                        Text(
                            buildString {
                                append(voiceStatus.phase.name)
                                voiceStatus.error?.let { append(" · ").append(it) }
                                voiceStatus.verificationCode.takeIf { it.isNotBlank() }?.let { append(" · code ").append(it) }
                            }
                        )
                    },
                ),
                Material3SettingsItem(
                    icon = { Icons.Rounded.ContentCopy() },
                    title = { Text("Copy diagnostics") },
                    description = { Text("Copy platform and runtime diagnostics to clipboard") },
                    onClick = {
                        val info = buildString {
                            appendLine("platform=${getPlatformName()}")
                            appendLine("voicePhase=${voiceStatus.phase}")
                            voiceStatus.channelId?.let { appendLine("voiceChannelId=$it") }
                            voiceStatus.error?.let { appendLine("voiceError=$it") }
                            appendLine("verboseLogging=${Settings.shared.verboseLogging}")
                            appendLine("logEntries=${Logging.logs.value.size}")
                        }
                        setClipboardText(info)
                    },
                ),
            ),
        )
    }
}
