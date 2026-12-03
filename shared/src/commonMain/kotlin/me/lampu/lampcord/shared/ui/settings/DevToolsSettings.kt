@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
fun DevToolsSettingsScreen(
    onBack: () -> Unit,
    onOpenDebugLogs: () -> Unit = {},
) {
    SettingsSubScreen(title = "DevTools", onNavigateBack = onBack) {
        DevToolsSettingsContent(onOpenDebugLogs = onOpenDebugLogs, onDisable = onBack)
    }
}

@Composable
fun DevToolsSettingsContent(
    onOpenDebugLogs: () -> Unit = {},
    onDisable: () -> Unit = {},
) {
    val voiceStore: VoiceStore = koinInject()
    var verboseLogging by remember { mutableStateOf(Settings.shared.verboseLogging) }
    var devtoolsUnlocked by remember { mutableStateOf(Settings.shared.devtoolsUnlocked) }
    val voiceStatus = voiceStore.connection

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Material3SettingsGroup(
            items = listOf(
                Material3SettingsItem(
                    icon = { Icons.Rounded.Settings() },
                    title = { Text("DevTools") },
                    description = { Text("Turn off DevTools to hide developer options.") },
                    trailingContent = {
                        androidx.compose.material3.Switch(
                            checked = devtoolsUnlocked,
                            onCheckedChange = {
                                devtoolsUnlocked = it
                                Settings.shared.devtoolsUnlocked = it
                                if (!it) {
                                    verboseLogging = false
                                    Settings.shared.verboseLogging = false
                                    Logging.debugEnabled = false
                                    onDisable()
                                }
                            }
                        )
                    },
                    onClick = {
                        val next = !devtoolsUnlocked
                        devtoolsUnlocked = next
                        Settings.shared.devtoolsUnlocked = next
                        if (!next) {
                            verboseLogging = false
                            Settings.shared.verboseLogging = false
                            Logging.debugEnabled = false
                            onDisable()
                        }
                    }
                )
            )
        )

        Material3SettingsGroup(
            title = "Logging",
            items = listOf(
                switchSettingsItem(
                    title = "Verbose logging",
                    description = "Enable extra debug output for troubleshooting.",
                    checked = verboseLogging,
                    onCheckedChange = {
                        verboseLogging = it
                        Settings.shared.verboseLogging = it
                        Logging.debugEnabled = it
                    }
                ),
                Material3SettingsItem(
                    icon = { Icons.Rounded.Info() },
                    title = { Text("Debug logs") },
                    description = { Text("View in-app debug logs.") },
                    onClick = onOpenDebugLogs
                ),
            )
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
                                append(voiceStatus.phase)
                                voiceStatus.error?.let { append(" · ").append(it) }
                                voiceStatus.verificationCode.takeIf { it.isNotBlank() }?.let { append(" · code ").append(it) }
                            }
                        )
                    },
                ),
                Material3SettingsItem(
                    icon = { Icons.Rounded.ContentCopy() },
                    title = { Text("Copy diagnostics") },
                    description = { Text("Copy platform and voice diagnostics to clipboard.") },
                    onClick = {
                        val info = buildString {
                            appendLine("platform=${getPlatformName()}")
                            appendLine("voice=${voiceStatus.phase}")
                            voiceStatus.error?.let { appendLine("voiceError=$it") }
                            appendLine("verboseLogging=${Settings.shared.verboseLogging}")
                            appendLine("devtoolsUnlocked=${Settings.shared.devtoolsUnlocked}")
                        }
                        setClipboardText(info)
                    }
                ),
            )
        )
    }
}
