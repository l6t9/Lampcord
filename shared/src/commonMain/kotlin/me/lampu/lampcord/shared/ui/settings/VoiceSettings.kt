package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.settings.VoiceInputMode
import me.lampu.lampcord.shared.settings.VoiceInputProfile
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsGroup
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.components.settings.expandableSettingsItem
import me.lampu.lampcord.shared.ui.components.settings.settingsSliderItem
import me.lampu.lampcord.shared.ui.components.settings.switchSettingsItem
import me.lampu.lampcord.shared.ui.icons.Icon
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.voice.VoiceDevice
import me.lampu.lampcord.shared.voice.listVoiceInputDevices
import me.lampu.lampcord.shared.voice.listVoiceOutputDevices
import kotlin.math.roundToInt

@Composable
fun VoiceSettings(
    onBack: () -> Unit
) {
    SettingsSubScreen(
        title = "Voice & Video",
        onNavigateBack = onBack
    ) {
        VoiceSettingsContent()
    }
}

@Composable
fun VoiceSettingsContent() {
    val inputDevices = remember { listVoiceInputDevices().ifEmpty { listOf(VoiceDevice("", "System default")) } }
    val outputDevices = remember { listVoiceOutputDevices().ifEmpty { listOf(VoiceDevice("", "System default")) } }
    var showInputs by remember { mutableStateOf(false) }
    var showOutputs by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showMode by remember { mutableStateOf(false) }

    val selectedInput = inputDevices.firstOrNull { it.id == Settings.shared.voiceInputDevice }
        ?: inputDevices.firstOrNull()
    val selectedOutput = outputDevices.firstOrNull { it.id == Settings.shared.voiceOutputDevice }
        ?: outputDevices.firstOrNull()

    val profile = Settings.shared.voiceInputProfile
    val mode = Settings.shared.voiceInputMode
    val profileLocks = profile != VoiceInputProfile.CUSTOM

    Column(modifier = Modifier.fillMaxWidth()) {
        Material3SettingsGroup(
            title = "Input",
            items = listOf(
                expandableSettingsItem(
                    title = "Input Device",
                    description = selectedInput?.name ?: "System default",
                    expanded = showInputs,
                    onToggle = { showInputs = !showInputs }
                ) {
                    Column {
                        inputDevices.forEach { device ->
                            DeviceChoice(
                                device = device,
                                selected = device.id == (selectedInput?.id ?: ""),
                                onSelect = {
                                    Settings.shared.voiceInputDevice = device.id
                                    showInputs = false
                                }
                            )
                        }
                    }
                },
                expandableSettingsItem(
                    title = "Input Profile",
                    description = profile.label(),
                    expanded = showProfile,
                    onToggle = { showProfile = !showProfile }
                ) {
                    Column {
                        VoiceInputProfile.entries.forEach { option ->
                            TextChoice(
                                label = option.label(),
                                selected = option == profile,
                                onSelect = {
                                    applyProfile(option)
                                    showProfile = false
                                }
                            )
                        }
                    }
                },
                expandableSettingsItem(
                    title = "Input Mode",
                    description = mode.label(),
                    expanded = showMode,
                    onToggle = { showMode = !showMode }
                ) {
                    Column {
                        VoiceInputMode.entries.forEach { option ->
                            TextChoice(
                                label = option.label(),
                                selected = option == mode,
                                onSelect = {
                                    Settings.shared.voiceInputMode = option
                                    showMode = false
                                }
                            )
                        }
                    }
                }
            )
        )

        Material3SettingsGroup(
            title = "Output",
            items = listOf(
                expandableSettingsItem(
                    title = "Output Device",
                    description = selectedOutput?.name ?: "System default",
                    expanded = showOutputs,
                    onToggle = { showOutputs = !showOutputs }
                ) {
                    Column {
                        outputDevices.forEach { device ->
                            DeviceChoice(
                                device = device,
                                selected = device.id == (selectedOutput?.id ?: ""),
                                onSelect = {
                                    Settings.shared.voiceOutputDevice = device.id
                                    showOutputs = false
                                }
                            )
                        }
                    }
                }
            )
        )

        Material3SettingsGroup(
            title = "Volume",
            items = listOf(
                settingsSliderItem(
                    title = "Input Volume",
                    value = Settings.shared.voiceInputVolume,
                    valueRange = 0f..2f,
                    valueLabel = "${(Settings.shared.voiceInputVolume * 100f).roundToInt()}%",
                    onValueChange = { Settings.shared.voiceInputVolume = it }
                ),
                settingsSliderItem(
                    title = "Output Volume",
                    value = Settings.shared.voiceOutputVolume,
                    valueRange = 0f..2f,
                    valueLabel = "${(Settings.shared.voiceOutputVolume * 100f).roundToInt()}%",
                    onValueChange = { Settings.shared.voiceOutputVolume = it }
                )
            )
        )

        Material3SettingsGroup(
            title = "Processing",
            items = buildList {
                add(
                    switchSettingsItem(
                        title = "Echo Cancellation",
                        description = "Reduce echo from your speakers.",
                        checked = Settings.shared.voiceEchoCancellation,
                        onCheckedChange = {
                            Settings.shared.voiceInputProfile = VoiceInputProfile.CUSTOM
                            Settings.shared.voiceEchoCancellation = it
                        },
                        enabled = !profileLocks
                    )
                )
                add(
                    switchSettingsItem(
                        title = "Noise Suppression",
                        description = "Reduce background noise before your microphone is sent.",
                        checked = Settings.shared.noiseCancellation,
                        onCheckedChange = {
                            Settings.shared.voiceInputProfile = VoiceInputProfile.CUSTOM
                            Settings.shared.noiseCancellation = it
                        }
                    )
                )
                add(
                    switchSettingsItem(
                        title = "Automatic Gain Control",
                        description = "Automatically adjust microphone volume.",
                        checked = Settings.shared.voiceAutomaticGainControl,
                        onCheckedChange = {
                            Settings.shared.voiceInputProfile = VoiceInputProfile.CUSTOM
                            Settings.shared.voiceAutomaticGainControl = it
                        },
                        enabled = !profileLocks
                    )
                )
                add(
                    switchSettingsItem(
                        title = "Advanced Voice Activity",
                        description = "Use advanced voice activity detection when available.",
                        checked = Settings.shared.voiceVadUseKrisp,
                        onCheckedChange = {
                            Settings.shared.voiceInputProfile = VoiceInputProfile.CUSTOM
                            Settings.shared.voiceVadUseKrisp = it
                        },
                        enabled = !profileLocks
                    )
                )
                add(
                    switchSettingsItem(
                        title = "Automatic Input Sensitivity",
                        description = "Automatically determine your input threshold.",
                        checked = Settings.shared.voiceVadAutoThreshold,
                        onCheckedChange = {
                            Settings.shared.voiceInputProfile = VoiceInputProfile.CUSTOM
                            Settings.shared.voiceVadAutoThreshold = it
                        },
                        enabled = !profileLocks
                    )
                )
                if (!Settings.shared.voiceVadAutoThreshold) {
                    add(
                        settingsSliderItem(
                            title = "Input Sensitivity",
                            value = Settings.shared.voiceVadThreshold,
                            valueRange = -100f..0f,
                            valueLabel = "${Settings.shared.voiceVadThreshold.roundToInt()} dB",
                            onValueChange = {
                                Settings.shared.voiceInputProfile = VoiceInputProfile.CUSTOM
                                Settings.shared.voiceVadThreshold = it
                            }
                        )
                    )
                }
            }
        )

        Material3SettingsGroup(
            title = "Attenuation",
            items = listOf(
                settingsSliderItem(
                    title = "Attenuation",
                    value = Settings.shared.voiceAttenuation.toFloat(),
                    valueRange = 0f..100f,
                    valueLabel = "${Settings.shared.voiceAttenuation}%",
                    onValueChange = { Settings.shared.voiceAttenuation = it.roundToInt() }
                ),
                switchSettingsItem(
                    title = "Attenuate While Speaking",
                    description = "Lower other sounds while you speak.",
                    checked = Settings.shared.voiceAttenuateWhileSpeakingSelf,
                    onCheckedChange = { Settings.shared.voiceAttenuateWhileSpeakingSelf = it }
                ),
                switchSettingsItem(
                    title = "Attenuate While Others Speak",
                    description = "Lower other sounds while others speak.",
                    checked = Settings.shared.voiceAttenuateWhileSpeakingOthers,
                    onCheckedChange = { Settings.shared.voiceAttenuateWhileSpeakingOthers = it }
                )
            )
        )
    }
}

private fun applyProfile(profile: VoiceInputProfile) {
    val s = Settings.shared
    s.voiceInputProfile = profile
    when (profile) {
        VoiceInputProfile.VOICE_ISOLATION -> {
            s.voiceVadAutoThreshold = true
            s.voiceVadUseKrisp = true
            s.voiceEchoCancellation = true
            s.voiceNoiseSuppression = false
            s.voiceAutomaticGainControl = true
            s.noiseCancellation = true
        }
        VoiceInputProfile.STUDIO -> {
            s.voiceInputMode = VoiceInputMode.VOICE_ACTIVITY
            s.voiceVadThreshold = -84f
            s.voiceVadAutoThreshold = false
            s.voiceVadUseKrisp = false
            s.voiceEchoCancellation = false
            s.voiceNoiseSuppression = false
            s.voiceAutomaticGainControl = false
            s.noiseCancellation = false
        }
        VoiceInputProfile.CUSTOM -> Unit
    }
}

private fun VoiceInputProfile.label() = when (this) {
    VoiceInputProfile.VOICE_ISOLATION -> "Voice Isolation"
    VoiceInputProfile.STUDIO -> "Studio"
    VoiceInputProfile.CUSTOM -> "Custom"
}

private fun VoiceInputMode.label() = when (this) {
    VoiceInputMode.VOICE_ACTIVITY -> "Voice Activity"
    VoiceInputMode.PUSH_TO_TALK -> "Push to Talk"
}

@Composable
private fun TextChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableCursor(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Check(),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DeviceChoice(
    device: VoiceDevice,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableCursor(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = device.name,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Check(),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
