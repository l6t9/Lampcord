@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalUriHandler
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
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_update_size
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
    val uriHandler = LocalUriHandler.current
    val channel = if (NIGHTLY_BUILD > 0) UpdateChannel.NIGHTLY else UpdateChannel.STABLE
    val target = remember { currentUpdateTarget() }
    var expandedRelease by remember { mutableStateOf<GitHubRelease?>(null) }
    var installNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(channel) {
        if (settingsStore.checkForUpdates) updateManager.check(channel)
    }

    val pending = when (val current = state) {
        is UpdateState.Available -> current.release
        is UpdateState.Downloading -> current.release
        is UpdateState.ReadyToInstall -> current.release
        is UpdateState.Failed -> current.release?.takeIf { release ->
            target != null && release.bestAsset(target) != null
        }
        else -> null
    }
    val busy = state is UpdateState.Checking || state is UpdateState.Downloading

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Material3SettingsGroup(
            items = buildList {
                add(
                    Material3SettingsItem(
                        icon = { Icons.Rounded.Refresh() },
                        title = { Text(checkRowTitle(state, pending)) },
                        description = { Text(stringResource(Res.string.lampcord_settings_check_releases_summary)) },
                        enabled = !busy,
                        onClick = { scope.launch { updateManager.check(channel, force = true) } },
                    )
                )
                pending?.let { release ->
                    add(
                        Material3SettingsItem(
                            icon = { Icons.Rounded.Article() },
                            title = {
                                Text(stringResource(Res.string.lampcord_settings_available_fmt, release.version))
                            },
                            description = { Text(stringResource(Res.string.lampcord_settings_release_overview)) },
                            onClick = { expandedRelease = release },
                        )
                    )
                    add(
                        Material3SettingsItem(
                            icon = { Icons.Rounded.RocketLaunch() },
                            title = { Text(installRowTitle(state)) },
                            description = when (val current = state) {
                                is UpdateState.Failed -> {
                                    { Text(current.reason, color = MaterialTheme.colorScheme.error) }
                                }
                                else -> installNote?.let { message ->
                                    { Text(message, color = MaterialTheme.colorScheme.error) }
                                }
                            },
                            enabled = !busy,
                            onClick = {
                                when (val current = state) {
                                    is UpdateState.Available -> scope.launch { updateManager.download() }
                                    is UpdateState.ReadyToInstall -> {
                                        val updateTarget = target
                                        if (updateTarget != null) {
                                            val result = installUpdate(
                                                target = updateTarget,
                                                downloadedFile = current.file,
                                                version = current.version,
                                            )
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
                                    else -> scope.launch { updateManager.check(channel, force = true) }
                                }
                            },
                        )
                    )
                }
            }
        )

        if (state is UpdateState.Checking || state is UpdateState.Downloading) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val progress = downloadProgress
                if (state is UpdateState.Downloading && progress != null) {
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(
                            Res.string.lampcord_settings_download_progress_fmt,
                            (progress * 100).roundToInt(),
                        )
                    )
                } else {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (state is UpdateState.Downloading) {
                    TextButton(onClick = { updateManager.cancelDownload() }) {
                        Text(stringResource(Res.string.cancel))
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            UpdateInfo(
                version = APP_VERSION,
                details = listOf(
                    stringResource(Res.string.lampcord_settings_last_check) to
                        Settings.shared.lastUpdateCheckTimestamp
                            .takeIf { it > 0 }
                            ?.let { DateTimeUtils.formatDiscordTimestamp(it / 1000, "f") }
                            .orEmpty()
                ),
            )
        }

        Material3SettingsGroup(
            title = stringResource(Res.string.lampcord_settings_general),
            items = listOf(
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_check_for_updates),
                    description = stringResource(Res.string.lampcord_settings_check_for_updates_desc),
                    checked = settingsStore.checkForUpdates,
                    onCheckedChange = {
                        settingsStore.checkForUpdates = it
                        if (it) {
                            scope.launch { updateManager.check(channel, force = true) }
                        } else {
                            updateManager.reset()
                        }
                    }
                ),
                switchSettingsItem(
                    title = stringResource(Res.string.lampcord_settings_update_notifications),
                    description = stringResource(Res.string.lampcord_settings_update_notifications_desc),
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
        AlertDialog(
            onDismissRequest = { expandedRelease = null },
            title = {
                Text(stringResource(Res.string.lampcord_settings_release_notes_title_fmt, release.version))
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val size = if (release == pending) {
                        when (val current = state) {
                            is UpdateState.Available -> current.asset.size
                            is UpdateState.ReadyToInstall -> target?.let { current.release.bestAsset(it)?.size }
                            else -> target?.let { release.bestAsset(it)?.size }
                        }
                    } else {
                        null
                    }
                    UpdateInfo(
                        version = release.version,
                        details = buildList {
                            release.publishedAt?.substringBefore('T')
                                ?.takeIf { it.isNotBlank() }
                                ?.let { add(stringResource(Res.string.lampcord_settings_date) to it) }
                            size?.takeIf { it > 0 }?.let {
                                add(stringResource(Res.string.lampcord_settings_update_size) to formatFileSize(it))
                            }
                        },
                    )
                    val notes = release.releaseNotes()
                    if (notes.isBlank()) {
                        Text(
                            stringResource(Res.string.lampcord_settings_no_release_notes),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        DiscordMarkdownText(
                            content = notes,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { expandedRelease = null }) {
                    Text(stringResource(Res.string.close))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (release.htmlUrl.isNotBlank()) uriHandler.openUri(release.htmlUrl)
                }) {
                    Text(stringResource(Res.string.download))
                }
            },
        )
    }
}

@Composable
private fun checkRowTitle(state: UpdateState, pending: GitHubRelease?): String = when {
    state is UpdateState.Checking -> stringResource(Res.string.lampcord_settings_checking)
    state is UpdateState.Failed && pending == null -> stringResource(Res.string.lampcord_settings_update_error)
    state is UpdateState.UpToDate -> stringResource(Res.string.lampcord_settings_up_to_date)
    else -> stringResource(Res.string.lampcord_settings_check_for_updates)
}

@Composable
private fun installRowTitle(state: UpdateState): String = when (state) {
    is UpdateState.Downloading -> stringResource(Res.string.lampcord_settings_downloading_fmt, state.version)
    is UpdateState.ReadyToInstall -> stringResource(Res.string.lampcord_settings_install_restart)
    is UpdateState.Failed -> stringResource(Res.string.try_again)
    else -> stringResource(Res.string.download)
}

@Composable
private fun releaseDescription(release: GitHubRelease): String {
    val overview = stringResource(Res.string.lampcord_settings_release_overview)
    val date = release.publishedAt?.substringBefore('T')?.takeIf { it.isNotBlank() }
    return if (date == null) overview else "$overview · $date"
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val kib = bytes / 1024
    if (kib < 1024) return "$kib KB"
    val tenths = bytes * 10 / (1024 * 1024)
    return "${tenths / 10}.${tenths % 10} MB"
}
