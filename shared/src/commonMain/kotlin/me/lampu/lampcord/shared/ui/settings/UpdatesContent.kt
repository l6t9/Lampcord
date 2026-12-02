@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.cancel
import me.lampu.lampcord.shared.generated.resources.close
import me.lampu.lampcord.shared.generated.resources.download
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_available_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_changelogs
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_check_for_updates
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_check_for_updates_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_check_releases_summary
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_checking
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_date
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_download_progress_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_downloading_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_general
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_install_restart
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_last_check
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_no_release_notes
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_release_notes_title_fmt
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_release_overview
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_update_error
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_update_notifications
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_update_notifications_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_up_to_date
import me.lampu.lampcord.shared.generated.resources.try_again
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.DiscordMarkdownText
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsGroup
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsItem
import me.lampu.lampcord.shared.ui.components.settings.switchSettingsItem
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.update.APP_VERSION
import me.lampu.lampcord.shared.update.GitHubRelease
import me.lampu.lampcord.shared.update.InstallResult
import me.lampu.lampcord.shared.update.NIGHTLY_BUILD
import me.lampu.lampcord.shared.update.UpdateChannel
import me.lampu.lampcord.shared.update.UpdateManager
import me.lampu.lampcord.shared.update.UpdateState
import me.lampu.lampcord.shared.update.bestAsset
import me.lampu.lampcord.shared.update.currentUpdateTarget
import me.lampu.lampcord.shared.update.installUpdate
import me.lampu.lampcord.shared.update.releaseNotes
import me.lampu.lampcord.shared.utils.DateTimeUtils
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun UpdatesContent(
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
    var installNote by remember { mutableStateOf<String?>(null) }
    var showDetails by remember { mutableStateOf(false) }

    LaunchedEffect(channel) {
        if (settingsStore.checkForUpdates) updateManager.check(channel)
    }

    val pending = pendingRelease(state, target)
    val busy = state is UpdateState.Checking || state is UpdateState.Downloading

    LaunchedEffect(pending) {
        if (pending != null) showDetails = true
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (showDetails && (pending != null || state is UpdateState.Checking || state is UpdateState.Failed || state is UpdateState.UpToDate)) {
            UpdateDetails(
                state = state,
                pending = pending,
                downloadProgress = downloadProgress,
                installNote = installNote,
                onBack = { showDetails = false },
                onPrimaryAction = {
                    when (val current = state) {
                        is UpdateState.Available -> scope.launch { updateManager.download() }
                        is UpdateState.ReadyToInstall -> {
                            val updateTarget = target
                            if (updateTarget != null) {
                                val result = installUpdate(updateTarget, current.file, current.version)
                                installNote = when (result) {
                                    is InstallResult.Unsupported -> result.reason
                                    is InstallResult.Failed -> result.reason
                                    InstallResult.Started -> null
                                }
                            }
                        }
                        is UpdateState.Failed -> scope.launch {
                            val next = updateManager.check(channel, force = true)
                            if (next is UpdateState.Available) updateManager.download()
                        }
                        is UpdateState.Downloading -> updateManager.cancelDownload()
                        else -> scope.launch { updateManager.check(channel, force = true) }
                    }
                },
            )
        }

        Material3SettingsGroup(
            items = listOf(
                Material3SettingsItem(
                    icon = {
                        when {
                            pending != null -> Icons.Rounded.Download()
                            state is UpdateState.Failed -> Icons.Rounded.Error()
                            state is UpdateState.UpToDate -> Icons.Rounded.CheckCircle()
                            else -> Icons.Rounded.Refresh()
                        }
                    },
                    iconTint = when {
                        pending != null -> MaterialTheme.colorScheme.tertiary
                        state is UpdateState.Failed -> MaterialTheme.colorScheme.error
                        state is UpdateState.Checking -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                    title = { Text("Updates") },
                    description = {
                        Text(
                            settingsPageSubtitle(
                                stringResource(Res.string.lampcord_settings_release_overview),
                                when {
                                    pending != null -> stringResource(Res.string.lampcord_settings_available_fmt, pending.version)
                                    state is UpdateState.Checking -> stringResource(Res.string.lampcord_settings_checking)
                                    state is UpdateState.Failed -> stringResource(Res.string.lampcord_settings_update_error)
                                    else -> stringResource(Res.string.lampcord_settings_up_to_date)
                                },
                            )
                        )
                    },
                    enabled = !busy,
                    onClick = {
                        if (pending != null || state is UpdateState.Failed) showDetails = true
                        else scope.launch { updateManager.check(channel, force = true) }
                    },
                )
            )
        )

        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_general),
            items = listOf(
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_check_for_updates),
                    checked = settingsStore.checkForUpdates,
                    onCheckedChange = {
                        settingsStore.checkForUpdates = it
                        if (it) scope.launch { updateManager.check(channel, force = true) }
                        else updateManager.reset()
                    }
                ),
                switchSettingsItem(
                    title = "Nightly builds",
                    description = "Follow nightly builds for the latest changes",
                    checked = nightlyBuilds,
                    onCheckedChange = { enabled ->
                        settingsStore.updateChannel = if (enabled) "nightly" else "stable"
                        scope.launch { updateManager.check(if (enabled) UpdateChannel.NIGHTLY else UpdateChannel.STABLE, force = true) }
                    }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_update_notifications),
                    checked = settingsStore.updateNotifications,
                    onCheckedChange = { settingsStore.updateNotifications = it }
                )
            )
        )

        if (releases.isNotEmpty()) {
            Material3SettingsGroup(
                title = stringResource(Res.string.lampcord_settings_changelogs),
                items = releases.map { release ->
                    Material3SettingsItem(
                        title = { Text(release.version) },
                        description = { Text(releaseDescription(release)) },
                        onClick = { expandedRelease = release },
                    )
                }
            )
        }
    }

    expandedRelease?.let { release ->
        ReleaseNotesSheet(release = release, onDismiss = { expandedRelease = null })
    }
}

@Composable
private fun UpdateDetails(
    state: UpdateState,
    pending: GitHubRelease?,
    downloadProgress: Float?,
    installNote: String?,
    onBack: () -> Unit,
    onPrimaryAction: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
        TextButton(onClick = onBack, shapes = ButtonDefaults.shapes()) {
            Icon(Icons.Rounded.ArrowBack(), null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.close))
        }
        Text(
            text = when {
                state is UpdateState.Failed && pending == null -> stringResource(Res.string.lampcord_settings_update_error)
                state is UpdateState.Downloading -> "Downloading update"
                state is UpdateState.ReadyToInstall -> "Update ready to install"
                pending != null -> stringResource(Res.string.lampcord_settings_available_fmt, pending.version)
                state is UpdateState.Checking -> stringResource(Res.string.lampcord_settings_checking)
                else -> stringResource(Res.string.lampcord_settings_up_to_date)
            },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )

        if (state is UpdateState.Checking || state is UpdateState.Downloading) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state is UpdateState.Downloading && downloadProgress != null) {
                    LinearWavyProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state is UpdateState.Downloading) {
                    Text(
                        stringResource(Res.string.lampcord_settings_download_progress_fmt, ((downloadProgress ?: 0f) * 100).roundToInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        val error = (state as? UpdateState.Failed)?.reason ?: installNote
        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        UpdateInfo(
            version = pending?.version ?: APP_VERSION,
            details = buildList {
                add(stringResource(Res.string.lampcord_settings_last_check) to
                    Settings.shared.lastUpdateCheckTimestamp.takeIf { it > 0 }
                        ?.let { DateTimeUtils.formatDiscordTimestamp(it / 1000, "f") }.orEmpty())
                pending?.publishedAt?.substringBefore('T')?.takeIf { it.isNotBlank() }?.let {
                    add(stringResource(Res.string.lampcord_settings_date) to it)
                }
            },
        )

        if (pending != null) {
            val notes = pending.releaseNotes()
            if (notes.isNotBlank()) {
                Text("Changelog", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                DiscordMarkdownText(content = notes, style = MaterialTheme.typography.bodyMedium)
            }
        }

        val primaryLabel = when (state) {
            is UpdateState.Downloading -> stringResource(Res.string.cancel)
            is UpdateState.ReadyToInstall -> stringResource(Res.string.lampcord_settings_install_restart)
            is UpdateState.Available -> stringResource(Res.string.download)
            is UpdateState.Failed -> stringResource(Res.string.try_again)
            is UpdateState.Checking -> stringResource(Res.string.lampcord_settings_checking)
            else -> stringResource(Res.string.lampcord_settings_check_for_updates)
        }
        val primaryEnabled = state !is UpdateState.Checking

        if (state is UpdateState.Downloading) {
            OutlinedButton(
                onClick = onPrimaryAction,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shapes = ButtonDefaults.shapes(),
            ) { Text(primaryLabel) }
        } else {
            Button(
                onClick = onPrimaryAction,
                enabled = primaryEnabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                if (state is UpdateState.Available) {
                    Icon(Icons.Rounded.Download(), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(primaryLabel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseNotesSheet(release: GitHubRelease, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(Res.string.lampcord_settings_release_notes_title_fmt, release.version),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            val notes = release.releaseNotes()
            if (notes.isBlank()) {
                Text(stringResource(Res.string.lampcord_settings_no_release_notes), style = MaterialTheme.typography.bodyMedium)
            } else {
                DiscordMarkdownText(content = notes, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.close))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun pendingRelease(state: UpdateState, target: me.lampu.lampcord.shared.update.UpdateTarget?): GitHubRelease? = when (state) {
    is UpdateState.Available -> state.release
    is UpdateState.Downloading -> state.release
    is UpdateState.ReadyToInstall -> state.release
    is UpdateState.Failed -> state.release?.takeIf { release -> target != null && release.bestAsset(target) != null }
    else -> null
}

private fun followsNightlyUpdates(channel: String): Boolean = when (channel) {
    "nightly" -> true
    "stable" -> false
    else -> NIGHTLY_BUILD > 0 || APP_VERSION.substringAfter("+", "").length >= 7
}

private fun settingsPageSubtitle(overview: String, detail: String?): String =
    if (detail.isNullOrBlank()) overview else "$overview · $detail"

@Composable
private fun releaseDescription(release: GitHubRelease): String {
    val overview = stringResource(Res.string.lampcord_settings_release_overview)
    val date = release.publishedAt?.substringBefore('T')?.takeIf { it.isNotBlank() }
    return settingsPageSubtitle(overview, date)
}
