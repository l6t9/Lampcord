@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.cancel
import me.lampu.lampcord.shared.generated.resources.download
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_available_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_changelogs
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_check_for_updates
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_checking
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_date
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_download_progress_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_general
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_install_restart
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_last_check
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_no_release_notes
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_release_notes_title_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_release_overview
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_update_error
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_update_notifications
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_up_to_date
import me.lampu.lampcord.shared.generated.resources.try_again
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.DiscordMarkdownText
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsGroup
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsItem
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.components.settings.switchSettingsItem
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.update.APP_VERSION
import me.lampu.lampcord.shared.update.GitHubRelease
import me.lampu.lampcord.shared.update.InstallResult
import me.lampu.lampcord.shared.update.UpdateChannel
import me.lampu.lampcord.shared.update.UpdateManager
import me.lampu.lampcord.shared.update.UpdateState
import me.lampu.lampcord.shared.update.bestAsset
import me.lampu.lampcord.shared.update.currentUpdateTarget
import me.lampu.lampcord.shared.update.followsNightlyUpdates
import me.lampu.lampcord.shared.update.installUpdate
import me.lampu.lampcord.shared.update.releaseNotes
import me.lampu.lampcord.shared.update.selectUpdateInstallMethod
import me.lampu.lampcord.shared.utils.DateTimeUtils
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.showToast
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun UpdatesSettingsScreen(
    onBack: () -> Unit,
    onOpenDetails: () -> Unit,
    updateManager: UpdateManager = koinInject(),
    settingsStore: SettingsStore = koinInject(),
) {
    SettingsSubScreen(title = "Updates", onNavigateBack = onBack) {
        UpdatesContent(
            onOpenDetails = onOpenDetails,
            updateManager = updateManager,
            settingsStore = settingsStore,
        )
    }
}

@Composable
fun UpdatesContent(
    onOpenDetails: () -> Unit = {},
    updateManager: UpdateManager = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    modifier: Modifier = Modifier,
) {
    val state by updateManager.state.collectAsState()
    val releases by updateManager.releases.collectAsState()
    val downloadProgress by updateManager.downloadProgress.collectAsState()
    val scope = rememberCoroutineScope()
    val nightlyBuilds = followsNightlyUpdates(settingsStore.updateChannel)
    val channel = if (nightlyBuilds) UpdateChannel.NIGHTLY else UpdateChannel.STABLE
    val target = remember { currentUpdateTarget() }
    var expandedRelease by remember { mutableStateOf<GitHubRelease?>(null) }
    var showInstallMethodDialog by remember { mutableStateOf(false) }

    LaunchedEffect(channel) {
        if (settingsStore.checkForUpdates) updateManager.check(channel)
    }

    val pending = pendingRelease(state, target)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Material3SettingsGroup(
            items = listOf(
                Material3SettingsItem(
                    icon = {
                        when {
                            pending != null -> Icons.Filled.Error()
                            state is UpdateState.Failed -> Icons.Filled.Error()
                            state is UpdateState.Checking -> Icons.Rounded.Refresh()
                            else -> Icons.Filled.CheckCircle()
                        }
                    },
                    iconTint = when {
                        pending != null -> MaterialTheme.colorScheme.tertiary
                        state is UpdateState.Failed -> MaterialTheme.colorScheme.error
                        state is UpdateState.Checking -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                    title = { Text(stringResource(Res.string.lampcord_settings_check_for_updates)) },
                    description = {
                        Text(
                            when {
                                pending != null -> stringResource(Res.string.lampcord_settings_available_fmt, pending.version)
                                state is UpdateState.Checking -> stringResource(Res.string.lampcord_settings_checking)
                                state is UpdateState.Failed -> stringResource(Res.string.lampcord_settings_update_error)
                                else -> stringResource(Res.string.lampcord_settings_up_to_date)
                            }
                        )
                    },
                    onClick = onOpenDetails,
                )
            )
        )

        if (state is UpdateState.Downloading) {
            val progress = downloadProgress ?: (state as UpdateState.Downloading).progress
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (progress != null) {
                    LinearWavyProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    progress?.let { stringResource(Res.string.lampcord_settings_download_progress_fmt, (it * 100).roundToInt()) } ?: "Downloading…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { updateManager.cancelDownload() },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            }
        }

        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_general),
            items = buildList {
                add(
                    switchSettingsItem(
                        title = stringResource(Res.string.lampcord_settings_check_for_updates),
                        checked = settingsStore.checkForUpdates,
                        onCheckedChange = {
                            settingsStore.checkForUpdates = it
                            if (it) scope.launch { updateManager.check(channel, force = true) }
                            else updateManager.reset()
                        }
                    )
                )
                add(
                    switchSettingsItem(
                        title = "Nightly builds",
                        description = "Get a new build after every change. Nightly builds may be unstable.",
                        checked = nightlyBuilds,
                        onCheckedChange = { enabled ->
                            settingsStore.updateChannel = if (enabled) "nightly" else "stable"
                            scope.launch { updateManager.check(if (enabled) UpdateChannel.NIGHTLY else UpdateChannel.STABLE, force = true) }
                        }
                    )
                )
                if (getPlatformName() == "android") {
                    add(
                        Material3SettingsItem(
                            title = { Text("Install method") },
                            description = { Text(installMethodLabel(settingsStore.updateInstallMethod)) },
                            onClick = { showInstallMethodDialog = true },
                        )
                    )
                }
                add(
                    switchSettingsItem(
                        title = "Auto-install updates",
                        description = "Downloads updates and installs them after you stop playback or when safe.",
                        checked = settingsStore.autoInstallUpdates,
                        onCheckedChange = { settingsStore.autoInstallUpdates = it }
                    )
                )
                add(
                    switchSettingsItem(
                        title = stringResource(Res.string.lampcord_settings_update_notifications),
                        checked = settingsStore.updateNotifications,
                        onCheckedChange = { settingsStore.updateNotifications = it }
                    )
                )
            }
        )

        if (releases.isNotEmpty()) {
            Material3SettingsGroup(
                title = stringResource(Res.string.lampcord_settings_changelogs),
                items = releases.map { release ->
                    Material3SettingsItem(
                        title = { Text(release.version) },
                        description = {
                            Text(release.publishedAt?.substringBefore('T') ?: stringResource(Res.string.lampcord_settings_release_overview))
                        },
                        onClick = { expandedRelease = release },
                    )
                }
            )
        }
    }

    expandedRelease?.let { release ->
        ReleaseNotesDialog(release = release, onDismiss = { expandedRelease = null })
    }

    if (showInstallMethodDialog) {
        InstallMethodDialog(
            current = settingsStore.updateInstallMethod,
            onDismiss = { showInstallMethodDialog = false },
            onSelect = { method ->
                showInstallMethodDialog = false
                scope.launch {
                    val result = selectUpdateInstallMethod(method)
                    when {
                        result == "OK" -> settingsStore.updateInstallMethod = method
                        result.startsWith("DENIED") -> showToast("Install method unavailable: ${result.removePrefix("DENIED:")}")
                        result == "UNSUPPORTED" -> settingsStore.updateInstallMethod = method
                        else -> showToast(result)
                    }
                }
            }
        )
    }
}

@Composable
fun UpdateDetailsScreen(
    onBack: () -> Unit,
    updateManager: UpdateManager = koinInject(),
    settingsStore: SettingsStore = koinInject(),
) {
    SettingsSubScreen(title = "Update details", onNavigateBack = onBack) {
        UpdateDetailsContent(
            updateManager = updateManager,
            settingsStore = settingsStore,
        )
    }
}

@Composable
fun UpdateDetailsContent(
    updateManager: UpdateManager = koinInject(),
    settingsStore: SettingsStore = koinInject(),
) {
    val state by updateManager.state.collectAsState()
    val downloadProgress by updateManager.downloadProgress.collectAsState()
    val scope = rememberCoroutineScope()
    val nightlyBuilds = followsNightlyUpdates(settingsStore.updateChannel)
    val channel = if (nightlyBuilds) UpdateChannel.NIGHTLY else UpdateChannel.STABLE
    val target = remember { currentUpdateTarget() }
    var installNote by remember { mutableStateOf<String?>(null) }
    var autoInstallAttemptedFor by remember { mutableStateOf<String?>(null) }
    val pending = pendingRelease(state, target)

    LaunchedEffect(state, settingsStore.autoInstallUpdates) {
        val ready = state as? UpdateState.ReadyToInstall ?: return@LaunchedEffect
        if (!settingsStore.autoInstallUpdates) return@LaunchedEffect
        if (autoInstallAttemptedFor == ready.file) return@LaunchedEffect
        val updateTarget = target ?: return@LaunchedEffect
        autoInstallAttemptedFor = ready.file
        val result = installUpdate(updateTarget, ready.file, ready.version)
        installNote = when (result) {
            is InstallResult.Unsupported -> result.reason
            is InstallResult.Failed -> result.reason
            InstallResult.Started -> null
        }
    }

    val installing = state is UpdateState.Downloading
    val title = when {
        state is UpdateState.Failed -> stringResource(Res.string.lampcord_settings_update_error)
        installing -> "Downloading update"
        pending != null -> stringResource(Res.string.lampcord_settings_available_fmt, pending.version)
        state is UpdateState.Checking -> stringResource(Res.string.lampcord_settings_checking)
        else -> stringResource(Res.string.lampcord_settings_up_to_date)
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        if (state is UpdateState.Checking || installing) {
            val progress = downloadProgress ?: (state as? UpdateState.Downloading)?.progress
            if (installing) {
                if (progress != null) {
                    LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    progress?.let { stringResource(Res.string.lampcord_settings_download_progress_fmt, (it * 100).roundToInt()) } ?: "Downloading…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        val errorText = (state as? UpdateState.Failed)?.reason ?: installNote
        if (errorText != null) {
            Text(errorText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }

        if (pending == null) {
            UpdateInfo(
                version = APP_VERSION,
                details = listOf(
                    stringResource(Res.string.lampcord_settings_last_check) to
                        Settings.shared.lastUpdateCheckTimestamp
                            .takeIf { it > 0 }
                            ?.let { DateTimeUtils.formatDiscordTimestamp(it / 1000, "f") }
                            .orEmpty(),
                ),
            )
        } else {
            UpdateInfo(
                version = pending.version,
                details = buildList {
                    pending.publishedAt?.substringBefore('T')?.takeIf { it.isNotBlank() }?.let {
                        add(stringResource(Res.string.lampcord_settings_date) to it)
                    }
                },
            )
            Text(stringResource(Res.string.lampcord_settings_changelogs), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val notes = pending.releaseNotes()
            if (notes.isBlank()) {
                Text(stringResource(Res.string.lampcord_settings_no_release_notes), style = MaterialTheme.typography.bodyMedium)
            } else {
                DiscordMarkdownText(content = notes, style = MaterialTheme.typography.bodyMedium)
            }
        }

        val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        when (val current = state) {
            is UpdateState.Downloading -> {
                OutlinedButton(onClick = { updateManager.cancelDownload() }, modifier = buttonModifier, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.cancel))
                }
            }
            is UpdateState.ReadyToInstall -> {
                Button(
                    onClick = {
                        val updateTarget = target ?: return@Button
                        val result = installUpdate(updateTarget, current.file, current.version)
                        installNote = when (result) {
                            is InstallResult.Unsupported -> result.reason
                            is InstallResult.Failed -> result.reason
                            InstallResult.Started -> null
                        }
                    },
                    modifier = buttonModifier,
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(Res.string.lampcord_settings_install_restart))
                }
            }
            is UpdateState.Available -> {
                Button(
                    onClick = {
                        installNote = null
                        scope.launch { updateManager.download() }
                    },
                    modifier = buttonModifier,
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(Res.string.download))
                }
            }
            is UpdateState.Failed -> {
                Button(
                    onClick = {
                        installNote = null
                        scope.launch {
                            val next = updateManager.check(channel, force = true)
                            if (next is UpdateState.Available) updateManager.download()
                        }
                    },
                    modifier = buttonModifier,
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(Res.string.try_again))
                }
            }
            is UpdateState.Checking -> {
                Button(onClick = {}, enabled = false, modifier = buttonModifier, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.lampcord_settings_checking))
                }
            }
            else -> {
                Button(
                    onClick = { scope.launch { updateManager.check(channel, force = true) } },
                    modifier = buttonModifier,
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(Res.string.lampcord_settings_check_for_updates))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ReleaseNotesDialog(release: GitHubRelease, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.lampcord_settings_release_notes_title_fmt, release.version)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val notes = release.releaseNotes()
                if (notes.isBlank()) {
                    Text(stringResource(Res.string.lampcord_settings_no_release_notes))
                } else {
                    DiscordMarkdownText(content = notes, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun installMethodLabel(value: String): String = when (value.uppercase()) {
    "ROOT" -> "Root"
    "SHIZUKU" -> "Shizuku"
    else -> "System (default)"
}

@Composable
private fun InstallMethodDialog(
    current: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val options = listOf("SYSTEM" to "System (default)", "ROOT" to "Root", "SHIZUKU" to "Shizuku")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Install method") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (value, label) ->
                    androidx.compose.material3.Surface(
                        onClick = { onSelect(value) },
                        shape = MaterialTheme.shapes.medium,
                        color = androidx.compose.ui.graphics.Color.Transparent
                    ) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            RadioButton(selected = current.uppercase() == value, onClick = { onSelect(value) })
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun pendingRelease(state: UpdateState, target: me.lampu.lampcord.shared.update.UpdateTarget?): GitHubRelease? = when (state) {
    is UpdateState.Available -> state.release
    is UpdateState.Downloading -> state.release
    is UpdateState.ReadyToInstall -> state.release
    is UpdateState.Failed -> state.release?.takeIf { release -> target != null && release.bestAsset(target) != null }
    else -> null
}
