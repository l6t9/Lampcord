package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.settings.EmojiPack
import me.lampu.lampcord.shared.settings.FontOption
import me.lampu.lampcord.shared.settings.IconPack
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.settings.*
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.FilePicker
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_download
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_downloaded
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_offline_emoji_pack
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_offline_emoji_pack_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_offline_icon_pack
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_offline_icon_pack_desc
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_remove
import me.lampu.lampcord.shared.generated.resources.lampcord_appearance_retry
import me.lampu.lampcord.shared.generated.resources.lampcord_settings_guild_list
import org.jetbrains.compose.resources.stringResource
import me.lampu.lampcord.shared.utils.importCustomFont
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun AppearanceSettings(
    onNavigateToTheming: () -> Unit,
    onNavigateToNavigation: () -> Unit,
    onNavigateToGuildList: () -> Unit,
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject()
) {
    SettingsSubScreen(
        title = "Appearance",
        onNavigateBack = onBack
    ) {
        AppearanceSettingsContent(
            onNavigateToTheming = onNavigateToTheming,
            onNavigateToNavigation = onNavigateToNavigation,
            onNavigateToGuildList = onNavigateToGuildList,
            settingsStore = settingsStore
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSettingsContent(
    onNavigateToTheming: () -> Unit,
    onNavigateToNavigation: () -> Unit,
    onNavigateToGuildList: () -> Unit,
    settingsStore: SettingsStore = koinInject()
) {
    val platform = remember { me.lampu.lampcord.shared.utils.getPlatformName() }
    val isDesktop = platform != "android" && platform != "ios"
    val isMobile = !isDesktop
    var useSystemWindowFrame by remember { mutableStateOf(me.lampu.lampcord.shared.settings.Settings.shared.enableSystemWindowFrame) }
    var minimizeToTrayOnClose by remember { mutableStateOf(me.lampu.lampcord.shared.settings.Settings.shared.minimizeToTrayOnClose) }
    var desktopTrayToggleOnClick by remember { mutableStateOf(me.lampu.lampcord.shared.settings.Settings.shared.desktopTrayToggleOnClick) }
    var showGuildList by remember { mutableStateOf(false) }

    if (showGuildList && isDesktop) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { showGuildList = false }) {
                Icon(Icons.Rounded.ChevronLeft(), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Appearance")
            }
            GuildListSettingsContent(settingsStore)
        }
        return
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Material3SettingsGroup(
            title = "Theme",
            items = listOf(
                navigationSettingsItem(
                    icon = { Icons.Rounded.Palette() },
                    title = "Theme",
                    onClick = onNavigateToTheming
                )
            )
        )

        Material3SettingsGroup(
            title = "Icons",
            items = buildList {
                add(
                    choiceSettingsItem(
                        title = "Icon Pack",
                        selected = settingsStore.iconPack,
                        options = IconPack.entries.toList(),
                        label = { pack ->
                            when (pack) {
                                IconPack.DISCORD -> "Discord"
                                IconPack.SOLAR -> "Solar"
                                IconPack.SOLAR_DUOTONE -> "Solar Duotone"
                                IconPack.SOLAR_BROKEN -> "Solar Broken"
                                IconPack.ICONSAX -> "Iconsax"
                                IconPack.ICONSAX_BULK -> "Iconsax Bulk"
                                IconPack.PLUMPY -> "Plumpy"
                                IconPack.MATERIAL_TWO_TONE -> "Material Two Tone"
                                IconPack.MD3_LEGACY -> "MD3 Legacy"
                                IconPack.MD3_ROUNDED -> "MD3 Rounded"
                                IconPack.MATERIAL -> "Material"
                            }
                        },
                        icon = { pack, isSelected ->
                            if (pack == IconPack.MATERIAL) {
                                if (isSelected) Icons.Filled.Palette() else Icons.Rounded.Palette()
                            } else {
                                Icons.Brand.Discord()
                            }
                        },
                        onSelected = { settingsStore.iconPack = it }
                    )
                )
                if (me.lampu.lampcord.shared.ui.icons.ThemePacks.forPack(settingsStore.iconPack) != null) {
                    add(
                        Material3SettingsItem(
                            title = { Text(stringResource(Res.string.lampcord_appearance_offline_icon_pack)) },
                            description = {
                                val pack = settingsStore.iconPack
                                val bundleState by me.lampu.lampcord.shared.utils.IconPackBundleManager.state(pack).collectAsState()
                                val scope = rememberCoroutineScope()
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        stringResource(Res.string.lampcord_appearance_offline_icon_pack_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    when (val s = bundleState) {
                                        is me.lampu.lampcord.shared.utils.IconPackBundleState.NotInstalled -> {
                                            Button(onClick = { scope.launch { me.lampu.lampcord.shared.utils.IconPackBundleManager.install(pack) } }) { Text(stringResource(Res.string.lampcord_appearance_download)) }
                                        }
                                        is me.lampu.lampcord.shared.utils.IconPackBundleState.Downloading -> {
                                            LinearProgressIndicator(progress = { if (s.total > 0) s.done.toFloat() / s.total else 0f }, modifier = Modifier.fillMaxWidth())
                                            Text("${s.done}/${s.total}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        is me.lampu.lampcord.shared.utils.IconPackBundleState.Installed -> {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(stringResource(Res.string.lampcord_appearance_downloaded), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                                                OutlinedButton(onClick = { me.lampu.lampcord.shared.utils.IconPackBundleManager.remove(pack) }) { Text(stringResource(Res.string.lampcord_appearance_remove)) }
                                            }
                                        }
                                        is me.lampu.lampcord.shared.utils.IconPackBundleState.Failed -> {
                                            Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                            Button(onClick = { scope.launch { me.lampu.lampcord.shared.utils.IconPackBundleManager.install(pack) } }) { Text(stringResource(Res.string.lampcord_appearance_retry)) }
                                        }
                                    }
                                }
                            }
                        )
                    )
                }
            }
        )

        Material3SettingsGroup(
            title = "Display",
            items = buildList {
                add(
                    choiceSettingsItem(
                        title = "UI Density",
                        selected = settingsStore.messageSpacingMode,
                        options = me.lampu.lampcord.shared.settings.MessageSpacingMode.entries.toList(),
                        label = {
                            when (it) {
                                me.lampu.lampcord.shared.settings.MessageSpacingMode.COMPACT -> "Compact"
                                me.lampu.lampcord.shared.settings.MessageSpacingMode.DEFAULT -> "Default"
                                me.lampu.lampcord.shared.settings.MessageSpacingMode.SPACIOUS -> "Spacious"
                            }
                        },
                        onSelected = { settingsStore.messageSpacingMode = it }
                    )
                )
                if (isMobile) {
                    add(
                        navigationSettingsItem(
                            icon = { Icons.Filled.BottomAppBar() },
                            title = "Navigation Tabs",
                            onClick = { onNavigateToNavigation() }
                        )
                    )
                }
                add(
                    navigationSettingsItem(
                        icon = { Icons.Filled.Home() },
                        title = stringResource(Res.string.lampcord_settings_guild_list),
                        onClick = {
                            if (isMobile) onNavigateToGuildList() else showGuildList = true
                        }
                    )
                )
            }
        )

        if (isDesktop) {
            Material3SettingsGroup(
                title = "Window",
                items = listOf(
                    switchSettingsItem(
                        title = "Use system window frame",
                        description = "Use the operating system title bar and window controls. Requires an app restart.",
                        checked = useSystemWindowFrame,
                        onCheckedChange = {
                            useSystemWindowFrame = it
                            me.lampu.lampcord.shared.settings.Settings.shared.enableSystemWindowFrame = it
                        }
                    ),
                    switchSettingsItem(
                        title = "Minimize to tray on close",
                        description = "Closing the window keeps Lampcord running in the system tray.",
                        checked = minimizeToTrayOnClose,
                        onCheckedChange = {
                            minimizeToTrayOnClose = it
                            me.lampu.lampcord.shared.settings.Settings.shared.minimizeToTrayOnClose = it
                        }
                    ),
                    switchSettingsItem(
                        title = "Toggle window on tray click",
                        description = "Clicking the tray icon hides or restores Lampcord.",
                        checked = desktopTrayToggleOnClick,
                        onCheckedChange = {
                            desktopTrayToggleOnClick = it
                            me.lampu.lampcord.shared.settings.Settings.shared.desktopTrayToggleOnClick = it
                        }
                    )
                )
            )
        }

        Material3SettingsGroup(
            title = "Typography",
            items = buildList {
                add(
                    choiceSettingsItem(
                        title = "App Font",
                        selected = settingsStore.appFont,
                        options = FontOption.entries.toList(),
                        label = {
                            when (it) {
                                FontOption.SYSTEM -> "System"
                                FontOption.GG_SANS -> "gg sans"
                                FontOption.GOOGLE_SANS_FLEX -> "Google Sans Flex"
                                FontOption.CUSTOM -> "Custom"
                            }
                        },
                        onSelected = { settingsStore.appFont = it }
                    )
                )

                if (settingsStore.appFont == FontOption.CUSTOM) {
                    add(
                        Material3SettingsItem(
                            title = { Text("Custom font file") },
                            description = {
                                var showFontPicker by remember { mutableStateOf(false) }

                                FilePicker(
                                    show = showFontPicker,
                                    onFileSelected = { files ->
                                        files.firstOrNull()?.let { (name, bytes) ->
                                            settingsStore.customFontPath = importCustomFont(name, bytes)
                                            settingsStore.customFontName = name
                                        }
                                        showFontPicker = false
                                    },
                                    onDismiss = { showFontPicker = false }
                                )

                                Surface(
                                    onClick = { showFontPicker = true },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen(), null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                if (settingsStore.customFontPath.isEmpty()) {
                                                    "Choose font file"
                                                } else {
                                                    settingsStore.customFontName.ifEmpty {
                                                        settingsStore.customFontPath.split("/").last()
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (settingsStore.customFontPath.isNotEmpty()) {
                                                Text(
                                                    settingsStore.customFontPath,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (settingsStore.customFontPath.isNotEmpty()) {
                                            IconButton(onClick = {
                                                settingsStore.customFontPath = ""
                                                settingsStore.customFontName = ""
                                            }) {
                                                Icon(Icons.Rounded.Close(), null)
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    )
                }

                add(
                    Material3SettingsItem(
                        title = { Text("Font Scale: ${(settingsStore.fontScale * 100).toInt()}%") },
                        description = {
                            Slider(
                                value = settingsStore.fontScale,
                                onValueChange = { settingsStore.fontScale = it },
                                valueRange = 0.5f..2.0f,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                        }
                    )
                )
            }
        )

        Material3SettingsGroup(
            title = "Emoji",
            items = buildList {
                add(
                    choiceSettingsItem(
                        title = "Emoji pack",
                        selected = settingsStore.emojiPack,
                        options = EmojiPack.entries.toList(),
                        label = { it.label },
                        onSelected = { settingsStore.emojiPack = it }
                    )
                )

                if (settingsStore.emojiPack == EmojiPack.CUSTOM) {
                    add(
                        Material3SettingsItem(
                            title = { Text("Custom emoji font") },
                            description = {
                                var showEmojiPicker by remember { mutableStateOf(false) }

                                FilePicker(
                                    show = showEmojiPicker,
                                    onFileSelected = { files ->
                                        files.firstOrNull()?.let { (name, bytes) ->
                                            settingsStore.customEmojiPackPath = me.lampu.lampcord.shared.utils.importCustomEmojiFont(name, bytes)
                                            settingsStore.customEmojiPackName = name
                                        }
                                        showEmojiPicker = false
                                    },
                                    onDismiss = { showEmojiPicker = false }
                                )

                                Surface(
                                    onClick = { showEmojiPicker = true },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen(), null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                if (settingsStore.customEmojiPackPath.isEmpty()) {
                                                    "Choose emoji font file"
                                                } else {
                                                    settingsStore.customEmojiPackName.ifEmpty {
                                                        settingsStore.customEmojiPackPath.split("/").last()
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (settingsStore.customEmojiPackPath.isNotEmpty()) {
                                                Text(
                                                    settingsStore.customEmojiPackPath,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (settingsStore.customEmojiPackPath.isNotEmpty()) {
                                            IconButton(onClick = {
                                                settingsStore.customEmojiPackPath = ""
                                                settingsStore.customEmojiPackName = ""
                                            }) {
                                                Icon(Icons.Rounded.Close(), null)
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    )
                }

                if (settingsStore.emojiPack == EmojiPack.TWEMOJI || settingsStore.emojiPack == EmojiPack.NOTO_3D) {
                    add(
                        Material3SettingsItem(
                            title = { Text(stringResource(Res.string.lampcord_appearance_offline_emoji_pack)) },
                            description = {
                                val pack = settingsStore.emojiPack
                                val bundleState by me.lampu.lampcord.shared.utils.EmojiBundleManager.state(pack).collectAsState()
                                val scope = rememberCoroutineScope()
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        stringResource(Res.string.lampcord_appearance_offline_emoji_pack_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    when (val s = bundleState) {
                                        is me.lampu.lampcord.shared.utils.EmojiBundleState.NotInstalled -> {
                                            Button(onClick = { scope.launch { me.lampu.lampcord.shared.utils.EmojiBundleManager.install(pack) } }) { Text(stringResource(Res.string.lampcord_appearance_download)) }
                                        }
                                        is me.lampu.lampcord.shared.utils.EmojiBundleState.Downloading -> {
                                            LinearProgressIndicator(
                                                progress = { if (s.total > 0) s.done.toFloat() / s.total else 0f },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text("${s.done}/${s.total}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        is me.lampu.lampcord.shared.utils.EmojiBundleState.Installed -> {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(stringResource(Res.string.lampcord_appearance_downloaded), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                                                OutlinedButton(onClick = { me.lampu.lampcord.shared.utils.EmojiBundleManager.remove(pack) }) { Text(stringResource(Res.string.lampcord_appearance_remove)) }
                                            }
                                        }
                                        is me.lampu.lampcord.shared.utils.EmojiBundleState.Failed -> {
                                            Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                            Button(onClick = { scope.launch { me.lampu.lampcord.shared.utils.EmojiBundleManager.install(pack) } }) { Text(stringResource(Res.string.lampcord_appearance_retry)) }
                                        }
                                    }
                                }
                            }
                        )
                    )
                }
            }
        )
    }
}
