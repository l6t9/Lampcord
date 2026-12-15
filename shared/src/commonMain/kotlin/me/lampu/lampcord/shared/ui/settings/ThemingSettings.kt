package me.lampu.lampcord.shared.ui.settings

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.add
import me.lampu.lampcord.shared.generated.resources.cancel
import me.lampu.lampcord.shared.generated.resources.delete
import me.lampu.lampcord.shared.generated.resources.edit
import me.lampu.lampcord.shared.generated.resources.save
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import me.lampu.lampcord.shared.model.LampcordTheme
import me.lampu.lampcord.shared.model.UserSettings
import me.lampu.lampcord.shared.model.ThemeManifest
import me.lampu.lampcord.shared.settings.DiscordThemeVariant
import me.lampu.lampcord.shared.settings.ThemeMode
import me.lampu.lampcord.shared.settings.ThemePaletteStyle
import me.lampu.lampcord.shared.settings.TransparencyMode
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.state.ThemeStore
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.ExpressiveSwitch
import me.lampu.lampcord.shared.ui.components.settings.*
import me.lampu.lampcord.shared.ui.components.HsvColorPicker
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.FilePicker
import me.lampu.lampcord.shared.utils.setClipboardText
import org.koin.compose.koinInject
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.ui.kit.handCursor

internal val themeJsonFormat = Json { prettyPrint = true; ignoreUnknownKeys = true }

@Composable
fun ThemeSettings(
    onNavigateToEditor: (String) -> Unit,
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
    themeStore: ThemeStore = koinInject()
) {
    var showImportPicker by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSubScreen(
            title = "Theme",
            onNavigateBack = onBack
        ) {
            ThemeSettingsContent(
                onNavigateToEditor = onNavigateToEditor,
                settingsStore = settingsStore,
                themeStore = themeStore,
                showAddMenu = { showAddMenu = it },
                openImportPicker = { showImportPicker = true }
            )
        }

        FloatingActionButtonMenu(
            expanded = showAddMenu,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .navigationBarsPadding(),
            button = {
                ToggleFloatingActionButton(
                    checked = showAddMenu,
                    onCheckedChange = { showAddMenu = it }
                ) {
                    Icon(
                        imageVector = if (showAddMenu) Icons.Rounded.Close() else Icons.Rounded.Add(),
                        contentDescription = if (showAddMenu) "Close" else "Add theme"
                    )
                }
            }
        ) {
            FloatingActionButtonMenuItem(
                onClick = {
                    showAddMenu = false
                    showImportPicker = true
                },
                text = { Text("Import theme") },
                icon = { Icon(Icons.Rounded.FolderOpen(), null) }
            )
            FloatingActionButtonMenuItem(
                onClick = {
                    showAddMenu = false
                    val newTheme = LampcordTheme(
                        manifest = ThemeManifest(name = "New Theme", author = "Me")
                    )
                    val json = Json.encodeToString(newTheme)
                    themeStore.installTheme(json)
                    onNavigateToEditor(json)
                },
                text = { Text("New theme") },
                icon = { Icon(Icons.Rounded.Add(), null) }
            )
        }

        FilePicker(
            show = showImportPicker,
            onFileSelected = { files ->
                files.firstOrNull()?.let { (_, data) ->
                    try {
                        themeStore.installTheme(data.decodeToString())
                    } catch (e: Exception) {
                        me.lampu.lampcord.shared.utils.Logging.e("Theme", "Error reading file: ${e.message}")
                    }
                }
                showImportPicker = false
            },
            onDismiss = { showImportPicker = false }
        )
    }
}

/**
 * Desktop/tablet theme pane: scrollable content plus the M3E add-theme FAB menu
 * (the mobile route hosts the same menu over SettingsSubScreen).
 */
@Composable
fun ThemeSettingsPanel(
    onNavigateToEditor: (String) -> Unit,
    modifier: Modifier = Modifier,
    settingsStore: SettingsStore = koinInject(),
    themeStore: ThemeStore = koinInject()
) {
    var showImportPicker by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp)
        ) {
            ThemeSettingsContent(
                onNavigateToEditor = onNavigateToEditor,
                settingsStore = settingsStore,
                themeStore = themeStore
            )
            Spacer(Modifier.height(88.dp))
        }

        FloatingActionButtonMenu(
            expanded = showAddMenu,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp),
            button = {
                ToggleFloatingActionButton(
                    checked = showAddMenu,
                    onCheckedChange = { showAddMenu = it }
                ) {
                    Icon(
                        imageVector = if (showAddMenu) Icons.Rounded.Close() else Icons.Rounded.Add(),
                        contentDescription = if (showAddMenu) "Close" else "Add theme"
                    )
                }
            }
        ) {
            FloatingActionButtonMenuItem(
                onClick = {
                    showAddMenu = false
                    showImportPicker = true
                },
                text = { Text("Import theme") },
                icon = { Icon(Icons.Rounded.FolderOpen(), null) }
            )
            FloatingActionButtonMenuItem(
                onClick = {
                    showAddMenu = false
                    val newTheme = LampcordTheme(
                        manifest = ThemeManifest(name = "New Theme", author = "Me")
                    )
                    val json = Json.encodeToString(newTheme)
                    themeStore.installTheme(json)
                    onNavigateToEditor(json)
                },
                text = { Text("New theme") },
                icon = { Icon(Icons.Rounded.Add(), null) }
            )
        }

        FilePicker(
            show = showImportPicker,
            onFileSelected = { files ->
                files.firstOrNull()?.let { (_, data) ->
                    try {
                        themeStore.installTheme(data.decodeToString())
                    } catch (e: Exception) {
                        me.lampu.lampcord.shared.utils.Logging.e("Theme", "Error reading file: ${e.message}")
                    }
                }
                showImportPicker = false
            },
            onDismiss = { showImportPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ThemeSettingsContent(
    onNavigateToEditor: (String) -> Unit,
    settingsStore: SettingsStore = koinInject(),
    themeStore: ThemeStore = koinInject(),
    showAddMenu: (Boolean) -> Unit = {},
    openImportPicker: () -> Unit = {}
) {
    val settings = me.lampu.lampcord.shared.settings.Settings.shared

    fun updateTheme(theme: String) {
        settingsStore.updateUserSettings(UserSettings.Partial(theme = theme))
    }

    fun syncTheme() {
        if (settingsStore.syncAppearance) {
            updateTheme(
                SettingsStore.discordThemeRawValue(
                    settingsStore.themeMode,
                    settingsStore.pureBlack,
                    settingsStore.discordThemeVariant
                )
            )
        }
    }

    var showAccentPicker by remember { mutableStateOf(false) }
    var accentHexInput by remember(settingsStore.accentColor) { mutableStateOf(settingsStore.accentColor) }

    if (showAccentPicker) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showAccentPicker = false }) {
            HsvColorPicker(
                initialColor = try { Color(settingsStore.accentColor.removePrefix("#").toLong(16) or 0xFF000000) } catch (_: Exception) { Color(0xFF6750A4) },
                onColorSelected = { color ->
                    val rgb = ((color.red * 255).toInt() shl 16) or ((color.green * 255).toInt() shl 8) or (color.blue * 255).toInt()
                    val hex = "#${rgb.toUInt().toString(16).padStart(6, '0').uppercase()}"
                    settingsStore.accentColor = hex
                    accentHexInput = hex
                    showAccentPicker = false
                },
                onDismiss = { showAccentPicker = false }
            )
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Material3SettingsGroup(
            title = "Color",
            items = buildList {
                add(
                    choiceSettingsItem(
                        title = "Color source",
                        description = if (settingsStore.materialYou) "Uses dynamic colors." else "Uses a custom accent color.",
                        selected = if (settingsStore.materialYou) "dynamic" else "manual",
                        options = listOf("dynamic", "manual"),
                        label = { if (it == "dynamic") "Dynamic" else "Manual" },
                        onSelected = { settingsStore.materialYou = (it == "dynamic") }
                    )
                )
                if (!settingsStore.materialYou) {
                    add(
                        Material3SettingsItem(
                            title = { Text("Accent color") },
                            description = {
                                OutlinedTextField(
                                    value = accentHexInput,
                                    onValueChange = { value ->
                                        accentHexInput = value
                                        val cleaned = value.trim().removePrefix("#")
                                        if (cleaned.length == 6 && cleaned.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                                            settingsStore.accentColor = "#${cleaned.uppercase()}"
                                        }
                                    },
                                    label = { Text("Hex color") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            trailingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(try { Color(settingsStore.accentColor.removePrefix("#").toLong(16) or 0xFF000000) } catch (_: Exception) { MaterialTheme.colorScheme.primary })
                                        .clickable { showAccentPicker = true }
                                )
                            },
                            onClick = { showAccentPicker = true }
                        )
                    )
                }
            }
        )

        Spacer(Modifier.height(16.dp))

        Material3SettingsGroup(
            title = "Theme",
            items = listOf(
                choiceSettingsItem(
                    title = "Theme mode",
                    selected = settingsStore.discordThemeVariant,
                    options = DiscordThemeVariant.entries.toList(),
                    label = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
                    icon = { variant, isSelected ->
                        when (variant) {
                            DiscordThemeVariant.LIGHT -> if (isSelected) Icons.Filled.LightMode() else Icons.Rounded.LightMode()
                            DiscordThemeVariant.ASH -> if (isSelected) Icons.Filled.Brightness4() else Icons.Rounded.Brightness4()
                            DiscordThemeVariant.DARK -> if (isSelected) Icons.Filled.DarkMode() else Icons.Rounded.DarkMode()
                            DiscordThemeVariant.ONYX -> if (isSelected) Icons.Filled.Bedtime() else Icons.Rounded.Bedtime()
                        }
                    },
                    onSelected = { variant ->
                        settingsStore.discordThemeVariant = variant
                        settingsStore.pureBlack = variant == DiscordThemeVariant.ONYX
                        settingsStore.themeMode = when (variant) {
                            DiscordThemeVariant.LIGHT -> ThemeMode.LIGHT
                            else -> ThemeMode.DARK
                        }
                        syncTheme()
                    }
                )
            )
        )

        Material3SettingsGroup(
            title = "Color palette",
            items = buildList {
                add(
                    choiceSettingsItem(
                        title = "Material palette",
                        selected = settingsStore.themePaletteStyle,
                        options = ThemePaletteStyle.entries.toList(),
                        label = { it.name.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() } },
                        icon = { style, isSelected ->
                            when (style) {
                                ThemePaletteStyle.EXPRESSIVE -> if (isSelected) Icons.Filled.FormatPaint() else Icons.Rounded.FormatPaint()
                                ThemePaletteStyle.VIBRANT -> if (isSelected) Icons.Filled.AutoAwesome() else Icons.Rounded.AutoAwesome()
                                ThemePaletteStyle.RAINBOW -> if (isSelected) Icons.Filled.Texture() else Icons.Rounded.Texture()
                                ThemePaletteStyle.MONOCHROME -> if (isSelected) Icons.Filled.Rectangle() else Icons.Rounded.Rectangle()
                                ThemePaletteStyle.FRUIT_SALAD -> if (isSelected) Icons.Filled.Fastfood() else Icons.Rounded.Fastfood()
                                else -> if (isSelected) Icons.Filled.Palette() else Icons.Rounded.Palette()
                            }
                        },
                        onSelected = { settingsStore.themePaletteStyle = it }
                    )
                )
                add(
                    switchSettingsItem(
                        title = "Sync across clients",
                        description = "Sync your theme selection across all Discord clients.",
                        checked = settingsStore.syncAppearance,
                        onCheckedChange = { settingsStore.syncAppearance = it }
                    )
                )
            }
        )

        Material3SettingsGroup(
            title = "Wallpaper",
            items = listOf(
                Material3SettingsItem(
                    title = { Text("Chat background") },
                    description = {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 8.dp)) {
                            AppearancePreview(settingsStore)
                            WallpaperControls(settingsStore)
                        }
                    }
                )
            )
        )

        Material3SettingsGroup(
            title = "Installed Themes",
            content = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (themeStore.availableThemes.isEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("No themes installed", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    themeStore.availableThemes.forEachIndexed { index, theme ->
                        ThemeSettingsItem(
                            theme = theme,
                            isFirst = index == 0,
                            isLast = index == themeStore.availableThemes.lastIndex,
                            isActive = theme.manifest.name in themeStore.enabledThemeNames,
                            onToggle = { themeStore.toggleTheme(theme, it) },
                            onEdit = { onNavigateToEditor(themeJsonFormat.encodeToString(theme)) },
                            onDelete = { themeStore.deleteTheme(theme) }
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun AppearancePreview(settingsStore: SettingsStore) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (settingsStore.chatBackground.isNotEmpty()) {
            AsyncImage(
                model = settingsStore.chatBackground,
                contentDescription = "Chat Background Preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.Image(),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(Modifier.height(8.dp))
                Text("No background set", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
@Composable
private fun WallpaperControls(settingsStore: SettingsStore) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var showBackgroundPicker by remember { mutableStateOf(false) }

        FilePicker(
            show = showBackgroundPicker,
            onFileSelected = { files ->
                files.firstOrNull()?.let { (_, data) ->
                    val base64 = Base64.encode(data)
                    settingsStore.chatBackground = "data:image/png;base64,$base64"
                }
                showBackgroundPicker = false
            },
            onDismiss = { showBackgroundPicker = false }
        )

        Button(
            onClick = { showBackgroundPicker = true },
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(12.dp)
        ) {
            Icon(Icons.Rounded.Image(), null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text("Choose background")
        }

        if (settingsStore.chatBackground.isNotEmpty()) {
            OutlinedButton(
                onClick = { settingsStore.chatBackground = "" },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(12.dp)
            ) {
                Icon(Icons.Rounded.Close(), null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(12.dp))
                Text("Remove background", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ThemeSettingsItem(
    theme: LampcordTheme,
    isFirst: Boolean,
    isLast: Boolean,
    isActive: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Material3SettingsItemRow(
        isFirst = isFirst,
        isLast = isLast,
        item = Material3SettingsItem(
            icon = null,
            title = { Text(theme.manifest.name) },
            description = {
                Column {
                    theme.manifest.author?.let { 
                        Text("by $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) 
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    ButtonGroup(
                        modifier = Modifier.height(36.dp),
                        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                    ) {
                        customItem(
                            buttonGroupContent = {
                                Button(
                                    onClick = onEdit,
                                    shapes = ButtonDefaults.shapes(
                                        shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                        pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape
                                    ),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.fillMaxHeight(),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit(), null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(Res.string.edit), style = MaterialTheme.typography.labelMedium)
                                }
                            },
                            menuContent = { menuState ->
                                DropdownMenuItem(
                                    modifier = Modifier.handCursor(),
                                    text = { Text(stringResource(Res.string.edit)) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit(), null) },
                                    onClick = { onEdit(); menuState.dismiss() }
                                )
                            }
                        )
                        customItem(
                            buttonGroupContent = {
                                Button(
                                    onClick = onDelete,
                                    shapes = ButtonDefaults.shapes(
                                        shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                        pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                                    ),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier.fillMaxHeight(),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete(), null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(Res.string.delete), style = MaterialTheme.typography.labelMedium)
                                }
                            },
                            menuContent = { menuState ->
                                DropdownMenuItem(
                                    modifier = Modifier.handCursor(),
                                    text = { Text(stringResource(Res.string.delete)) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete(), null) },
                                    onClick = { onDelete(); menuState.dismiss() }
                                )
                            }
                        )
                    }
                }
            },
            trailingContent = {
                ExpressiveSwitch(checked = isActive, onCheckedChange = onToggle)
            },
            onClick = null
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeEditorScreen(
    themeJson: String,
    onBack: () -> Unit,
    themeStore: ThemeStore = koinInject()
) {
    var theme by remember { mutableStateOf(Json.decodeFromString<LampcordTheme>(themeJson)) }
    var activeTab by remember { mutableStateOf(0) }
    
    val tabs = listOf("Manifest", "Colors", "Simple Colors", "Drawables", "Background", "Fonts")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Theme Editor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(theme.manifest.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack(), "Back")
                    }
                },
                actions = {
                    TextButton(onClick = {
                        themeStore.updateTheme(theme)
                        onBack()
                    }) {
                        Text(stringResource(Res.string.save), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            PrimaryScrollableTabRow(
                selectedTabIndex = activeTab,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                divider = {}
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = activeTab == index,
                        onClick = { activeTab = index },
                        text = { Text(title) }
                    )
                }
            }
            
            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    0 -> ManifestEditor(theme) { theme = theme.copy(manifest = it) }
                    1 -> ColorMapEditor("Colors", theme.colors) { theme = theme.copy(colors = it) }
                    2 -> ColorMapEditor("Simple Colors", theme.simple_colors) { theme = theme.copy(simple_colors = it) }
                    3 -> ColorMapEditor("Drawable Tints", theme.drawable_tints) { theme = theme.copy(drawable_tints = it) }
                    4 -> BackgroundEditor(theme.background) { theme = theme.copy(background = it) }
                    5 -> FontEditor(theme.fonts) { theme = theme.copy(fonts = it) }
                }
            }
        }
    }
}

@Composable
fun ManifestEditor(manifest: LampcordTheme, onUpdate: (ThemeManifest) -> Unit) {
    Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        var name by remember { mutableStateOf(manifest.manifest.name) }
        var author by remember { mutableStateOf(manifest.manifest.author ?: "") }
        
        TextField(
            value = name,
            onValueChange = { name = it; onUpdate(manifest.manifest.copy(name = it)) },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth()
        )
        TextField(
            value = author,
            onValueChange = { author = it; onUpdate(manifest.manifest.copy(author = it)) },
            label = { Text("Author") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ColorMapEditor(title: String, colors: Map<String, JsonElement>, onUpdate: (Map<String, JsonElement>) -> Unit) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredKeys = remember(colors, searchQuery) {
        colors.keys.filter { it.contains(searchQuery, ignoreCase = true) }.sorted()
    }

    var editingKey by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    
    Column(modifier = Modifier.fillMaxSize()) {
        TextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search keys...") },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            leadingIcon = { Icon(Icons.Rounded.Search(), null) },
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
        )
        
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredKeys) { key ->
                val element = colors[key]
                val colorValue = if (element is JsonPrimitive) element.content else element.toString()
                
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(key, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(colorValue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(parseColorSafe(colorValue))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape)
                                .clickableCursor { editingKey = key }
                        )
                        
                        IconButton(onClick = {
                            val newColors = colors.toMutableMap()
                            newColors.remove(key)
                            onUpdate(newColors)
                        }) {
                            Icon(Icons.Rounded.Close(), null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            
            item {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Add(), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Override")
                }
            }
        }
    }

    if (editingKey != null) {
        val key = editingKey!!
        val element = colors[key]
        val colorValue = if (element is JsonPrimitive) element.content else element.toString()
        val initialColor = parseColorSafe(colorValue)

        ColorPickerDialog(
            title = "Edit $key",
            initialColor = initialColor,
            onColorSelected = {
                val newColors = colors.toMutableMap()
                val hex = "#${(it.toArgb().toUInt().toString(16).padStart(8, '0'))}"
                newColors[key] = JsonPrimitive(hex)
                onUpdate(newColors)
                editingKey = null
            },
            onDismiss = { editingKey = null }
        )
    }

    if (showAddDialog) {
        var newKey by remember { mutableStateOf("") }
        androidx.compose.ui.window.Dialog(onDismissRequest = { showAddDialog = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Add Override", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    TextField(
                        value = newKey,
                        onValueChange = { newKey = it },
                        label = { Text("Key") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showAddDialog = false }) { Text(stringResource(Res.string.cancel)) }
                        Button(
                            onClick = {
                                if (newKey.isNotBlank()) {
                                    val newColors = colors.toMutableMap()
                                    newColors[newKey] = JsonPrimitive("#ffffffff")
                                    onUpdate(newColors)
                                    showAddDialog = false
                                    editingKey = newKey
                                }
                            },
                            enabled = newKey.isNotBlank(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(stringResource(Res.string.add))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ColorPickerDialog(
    title: String,
    initialColor: Color,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                me.lampu.lampcord.shared.ui.components.HsvColorPicker(
                    initialColor = initialColor,
                    onColorSelected = onColorSelected,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
fun BackgroundEditor(background: Map<String, JsonElement>, onUpdate: (Map<String, JsonElement>) -> Unit) {
    Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val url = (background["url"] as? JsonPrimitive)?.content ?: ""
        val alpha = (background["overlay_alpha"] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: 1.0f
        
        TextField(
            value = url,
            onValueChange = { onUpdate(background + ("url" to JsonPrimitive(it))) },
            label = { Text("Background URL") },
            modifier = Modifier.fillMaxWidth()
        )
        
        Column {
            Text("Overlay Alpha: ${(alpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = alpha,
                onValueChange = { onUpdate(background + ("overlay_alpha" to JsonPrimitive(it))) },
                valueRange = 0f..1f
            )
        }
    }
}

@Composable
fun FontEditor(fonts: Map<String, JsonElement>, onUpdate: (Map<String, JsonElement>) -> Unit) {
    Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val url = (fonts["*"] as? JsonPrimitive)?.content ?: ""
        
        TextField(
            value = url,
            onValueChange = { onUpdate(fonts + ("*" to JsonPrimitive(it))) },
            label = { Text("Font URL (*)") },
            modifier = Modifier.fillMaxWidth()
        )
        Text("Aliucord themes typically use a global font URL under the '*' key.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun parseColorSafe(value: String): Color {
    return try {
        if (value.startsWith("#")) {
            val hex = value.removePrefix("#")
            if (hex.length == 6) Color(hex.toLong(16) or 0xFF000000)
            else Color(hex.toLong(16))
        } else {
            Color(value.toInt())
        }
    } catch (e: Exception) {
        Color.Transparent
    }
}
