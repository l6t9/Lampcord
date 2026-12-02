@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, kotlin.ExperimentalStdlibApi::class)
package me.lampu.lampcord.shared.ui.components

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.emoji
import me.lampu.lampcord.shared.generated.resources.expression_picker_gif
import me.lampu.lampcord.shared.api.CdnUrls
import me.lampu.lampcord.shared.generated.resources.expression_picker_sticker
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import me.lampu.lampcord.shared.ui.icons.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.zIndex
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.api.MediaApi
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.Emoji
import me.lampu.lampcord.shared.model.Gif
import me.lampu.lampcord.shared.model.customEmojiCdnUrl
import me.lampu.lampcord.shared.model.getDisplayUrl
import me.lampu.lampcord.shared.model.isUnicodeEmoji
import me.lampu.lampcord.shared.state.*
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.setClipboardText
import me.lampu.lampcord.shared.utils.showToast
import me.lampu.lampcord.shared.model.EmbedImage
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.EmojiIndex
import me.lampu.lampcord.shared.model.toUnicodeEmojiUrl
import org.koin.compose.koinInject
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import kotlinx.serialization.json.Json
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.ui.kit.clickableCursor

@Composable
fun EmojiPicker(
    userStore: UserStore = koinInject(),
    guildStore: GuildStore = koinInject(),
    navigationStore: NavigationStore = koinInject(),
    emojiStore: EmojiStore = koinInject(),
    messageStore: MessageStore = koinInject(),
    mediaApi: MediaApi = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    userApi: UserApi = koinInject(),
    modifier: Modifier = Modifier,
    /** Discord returns to the system keyboard after sending a GIF or sticker. */
    onSwitchToKeyboard: (() -> Unit)? = null,

    fillAvailableHeight: Boolean = false,

    /** Disabled at a sheet's peek detent so dragging controls the sheet, not the list. */
    scrollEnabled: Boolean = true,

    /** Phoenix expands the custom keyboard sheet when its search field is tapped. */
    onSearchFocused: (() -> Unit)? = null,

    emojisOnly: Boolean = false,
    onEmojiSelected: (Emoji) -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    val reduceMotion = Settings.shared.reduceMotion
    val currentUser by userStore.currentUser.collectAsState()
    val nitro = (currentUser?.premium_type ?: 0) > 0 || Settings.shared.freeNitroEmojis

    var categorizedEmojis: Map<String, List<Emoji>> by remember { mutableStateOf(emptyMap<String, List<Emoji>>()) }
    LaunchedEffect(Unit) {
        categorizedEmojis = EmojiLoader.getCategorizedEmojis()
    }

    val guilds by guildStore.guilds.collectAsState()
    val selectedGuild = navigationStore.selectedGuild
    val emojiGroups: List<EmojiGroup> = remember(selectedGuild, guilds, nitro, categorizedEmojis, emojiStore.frequentEmojis) {
        val groups = mutableListOf<EmojiGroup>()
        val customEmojisById = guilds.flatMap { it.emojis }.associateBy { it.id }
        fun emojiFromKey(key: String): Emoji? {
            val trimmed = key.trim()

            val fromCode = trimmed.startsWith("<a:")
            val normalized = trimmed.removePrefix("<a:").removePrefix("<:").removeSuffix(">")
            val hasAPrefix = normalized.startsWith("a:") && normalized.drop(2).contains(":")
            val isAnimatedKey = fromCode || hasAPrefix
            val body = if (hasAPrefix) normalized.drop(2) else normalized
            val parts = body.split(":")
            val id = parts.lastOrNull()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                ?: body.takeIf { it.length in 15..22 && it.all(Char::isDigit) }
            return if (id != null) {
                customEmojisById[id] ?: parts.dropLast(1).joinToString(":")
                    .takeIf { it.isNotBlank() }
                    ?.let { name -> Emoji(name = name, id = id, animated = isAnimatedKey) }
            } else {
                val emojiName = body.removeSurrounding(":")
                val unicode = EmojiIndex.getCharForName(emojiName) ?: emojiName
                if (isUnicodeEmoji(unicode)) {
                    Emoji(name = unicode, url = unicode.toUnicodeEmojiUrl())
                } else null
            }
        }
        val favoriteKeys = try {
            val json = Settings.shared.favoriteEmojisJson
            Json.decodeFromString<List<String>>(json)
        } catch (e: Exception) {
            emptyList()
        }
        if (favoriteKeys.isNotEmpty()) {
            val favEmojis = favoriteKeys.mapNotNull(::emojiFromKey)
            if (favEmojis.isNotEmpty()) groups.add(EmojiGroup("favorites", "Favorites", favEmojis, null))
        }

        val frequentEmojis = emojiStore.frequentEmojis.mapNotNull(::emojiFromKey)
        if (frequentEmojis.isNotEmpty()) {
            groups.add(EmojiGroup("frequent", "Frequently Used", frequentEmojis, null))
        }

        if (nitro) {
            val orderedGuilds = run {
                val settings = settingsStore.userSettings
                if (settings?.guild_folders.isNullOrEmpty()) {
                    guilds
                } else {
                    val out = mutableListOf<me.lampu.lampcord.shared.model.Guild>()
                    val seen = mutableSetOf<String>()
                    settings.guild_folders.forEach { folder ->
                        val guildIds = folder.guild_ids.mapNotNull { el -> el.jsonPrimitive.contentOrNull }
                        if (folder.id == null && guildIds.size == 1) {
                            val g = guilds.find { it.id == guildIds.first() }
                            if (g != null) {
                                out.add(g)
                                seen.add(g.id)
                            }
                        } else {
                            guildIds.forEach { id ->
                                val g = guilds.find { it.id == id }
                                if (g != null) {
                                    out.add(g)
                                    seen.add(id)
                                }
                            }
                        }
                    }
                    out.addAll(guilds.filter { it.id !in seen })
                    out
                }
            }

            groups.addAll(
                orderedGuilds
                    .map { guild ->
                        EmojiGroup(guild.id, guild.name, guild.emojis, guild.icon?.let { CdnUrls.getGuildIconUrl(guild.id, guild.icon, 64) })
                    }.filter { it.emojis.isNotEmpty() }
            )
        } else {
            selectedGuild?.let { guild ->
                groups.add(EmojiGroup(guild.id, guild.name, guild.emojis, guild.icon?.let { CdnUrls.getGuildIconUrl(guild.id, guild.icon, 64) }))
            }
        }

        categorizedEmojis.forEach { (category, emojis) ->
            val displayName = when (category) {
                "people" -> "Smileys & People"
                "nature" -> "Animals & Nature"
                "food" -> "Food & Drink"
                "activity" -> "Activities"
                "travel" -> "Travel & Places"
                "objects" -> "Objects"
                "symbols" -> "Symbols"
                "flags" -> "Flags"
                else -> category.replaceFirstChar { it.uppercase() }
            }
            groups.add(EmojiGroup("standard_$category", displayName, emojis, null))
        }

        groups
    }

    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    var cloneImageUrl by remember { mutableStateOf<String?>(null) }
    var showCloneModal by remember { mutableStateOf(false) }
    val isMobile = getPlatformName() == "android" || getPlatformName() == "ios"
    val searchFocusRequester = remember { FocusRequester() }

    val imeHeight = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val keyboardHeight = remember(imeHeight) {
        if (imeHeight > 0.dp) imeHeight else 360.dp
    }

    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(navigationStore.isEmojiPickerVisible) {
        if (navigationStore.isEmojiPickerVisible && !isMobile) {
            searchFocusRequester.requestFocus()
        }
    }

    val filteredGroups = remember(searchQuery, emojiGroups) {
        if (searchQuery.isBlank()) emojiGroups
        else {
            emojiGroups.map { group ->
                group.copy(emojis = group.emojis.filter { emoji ->
                    val nameMatch = emoji.name?.contains(searchQuery, ignoreCase = true) == true
                    val aliasesMatch = emoji.name?.let { EmojiIndex.getNamesForChar(it) }?.any { it.contains(searchQuery, ignoreCase = true) } == true
                    nameMatch || aliasesMatch
                })
            }.filter { it.emojis.isNotEmpty() }
        }
    }

    val groupOffsets = remember(filteredGroups) {
        val offsets = mutableListOf<Int>()
        var acc = 0
        filteredGroups.forEach { group ->
            offsets.add(acc)
            acc += 1 + group.emojis.size
        }
        offsets
    }

    var selectedGroupIndex by remember(filteredGroups) { mutableStateOf(0) }

    val favoriteKeys = remember {
        try {
            Json.decodeFromString<List<String>>(Settings.shared.favoriteEmojisJson)
        } catch (e: Exception) { emptyList() }
    }

    fun groupForIndex(index: Int): Int {
        for (i in groupOffsets.indices) {
            val end = if (i + 1 < groupOffsets.size) groupOffsets[i + 1] else Int.MAX_VALUE
            if (index < end) return i
        }
        return 0
    }

    LaunchedEffect(gridState, groupOffsets) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { index ->
            val group = groupForIndex(index)
            if (group != selectedGroupIndex) selectedGroupIndex = group
        }
    }

    Surface(
        modifier = if (isMobile && fillAvailableHeight) {

            modifier.fillMaxSize().navigationBarsPadding()
        } else if (isMobile) {
            modifier
                .fillMaxWidth()
                .height(keyboardHeight.coerceAtMost(600.dp))
        } else {
            modifier.width(400.dp).height(500.dp)
        },
        shape = if (isMobile) RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) else RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = if (isMobile) 0.dp else 16.dp
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f)) {
                if (!emojisOnly) {
                    // Profile-style pill tabs: one rounded track, the selected
                    // tab grows into a filled primary pill with icon + label.
                    val tabLabels = listOf(
                        stringResource(Res.string.emoji),
                        stringResource(Res.string.expression_picker_gif),
                        stringResource(Res.string.expression_picker_sticker)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(40.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(40.dp))
                            .height(48.dp),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressionTab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icons.Rounded.EmojiEmotions() },
                            label = tabLabels[0],
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        ExpressionTab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icons.Rounded.Gif() },
                            label = tabLabels[1],
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        ExpressionTab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { me.lampu.lampcord.shared.ui.icons.IconsDiscord.Sticker() },
                            label = tabLabels[2],
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }

                // Material 3 Expressive search field, matching the search screen.
                val searchTextStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = SearchBarDefaults.inputFieldShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clickable { searchFocusRequester.requestFocus() }
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Search(),
                            null,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(16.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .wrapContentHeight(Alignment.CenterVertically)
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    when (selectedTab) {
                                        0 -> "Find the perfect emoji"
                                        1 -> "Search GIFs (Klipy)"
                                        else -> "Search stickers"
                                    },
                                    style = searchTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                                    .onFocusChanged { if (it.isFocused) onSearchFocused?.invoke() },
                                singleLine = true,
                                maxLines = 1,
                                textStyle = searchTextStyle,
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Filled.Close(),
                                    "Clear search",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            if (reduceMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                                fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        label = "EmojiPickerTabTransition"
                    ) { targetTab ->
                        when (targetTab) {
                            0 -> Column {
                                EmojiGrid(
                                    groups = filteredGroups,
                                    state = gridState,
                                    emojiStore = emojiStore,
                                    navigationStore = navigationStore,
                                    coroutineScope = coroutineScope,
                                    userScrollEnabled = scrollEnabled,
                                    onCloneRequested = { url ->
                                        cloneImageUrl = url
                                        showCloneModal = true
                                    },
                                    onEmojiSelected = onEmojiSelected,
                                    favorites = favoriteKeys,
                                    onToggleFavorite = { key ->
                                        val current = try {
                                            Json.decodeFromString<List<String>>(Settings.shared.favoriteEmojisJson).toMutableList()
                                        } catch (e: Exception) { mutableListOf() }
                                        if (current.contains(key)) current.remove(key) else current.add(0, key)
                                        Settings.shared.favoriteEmojisJson = Json.encodeToString(current)
                                        coroutineScope.launch {
                                            val payload = me.lampu.lampcord.shared.model.encodeFrecencyUserSettings(
                                                favoriteEmojis = current,
                                                favoriteStickers = emojiStore.favoriteStickers
                                            )
                                            userApi.updateFrecencySettingsProto(payload)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (filteredGroups.size > 1 && searchQuery.isEmpty()) {
                                    EmojiServerBar(
                                        groups = filteredGroups,
                                        selectedIndex = selectedGroupIndex,
                                        onSelect = { index ->
                                            selectedGroupIndex = index
                                            coroutineScope.launch {
                                                if (!reduceMotion) gridState.animateScrollToItem(groupOffsets[index]) else gridState.scrollToItem(groupOffsets[index])
                                            }
                                        }
                                    )
                                }
                            }
                            1 -> GifPicker(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                mediaApi = mediaApi,
                                scrollEnabled = scrollEnabled,
                                onGifSelected = { gif ->

                                    messageStore.sendMessageDraft(
                                        gif.url.takeIf { it.isNotBlank() }
                                            ?: gif.src.takeIf { it.isNotBlank() }
                                            ?: gif.gifSrc.orEmpty()
                                    )
                                    if (onSwitchToKeyboard != null) onSwitchToKeyboard()
                                    else navigationStore.isEmojiPickerVisible = false
                                }
                            )
                            2 -> StickerPicker(
                                query = searchQuery,
                                mediaApi = mediaApi,
                                scrollEnabled = scrollEnabled,
                                onStickerSelected = { sticker ->
                                    val replacement = me.lampu.lampcord.shared.utils.FreeNitroEmojis.getStickerReplacement(
                                        sticker,
                                        currentUser,
                                        navigationStore.selectedGuild?.id
                                    )
                                    if (replacement != null) {
                                        messageStore.sendMessageDraft(replacement)
                                    } else {
                                        messageStore.sendMessageDraft("", stickerIds = listOf(sticker.id))
                                    }
                                    if (onSwitchToKeyboard != null) onSwitchToKeyboard()
                                    else navigationStore.isEmojiPickerVisible = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCloneModal && cloneImageUrl != null) {
        CloneToServerModal(imageUrl = cloneImageUrl!!, defaultName = "emoji", onDismiss = { showCloneModal = false })
    }
}

@Composable
private fun ExpressionTab(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (Settings.shared.reduceMotion) {
            androidx.compose.animation.core.snap()
        } else {
            androidx.compose.animation.core.tween(durationMillis = 200)
        },
        label = "ExpressionTabIndicator"
    )
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(40.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.32f + 0.68f * progress
                }
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(40.dp))
        )
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor
            )
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

data class EmojiGroup(val id: String?, val guildName: String?, val emojis: List<Emoji>, val iconUrl: String?)

@Composable
fun EmojiGrid(
    groups: List<EmojiGroup>,
    state: LazyGridState,
    emojiStore: EmojiStore,
    navigationStore: NavigationStore,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    onCloneRequested: (String) -> Unit,
    onEmojiSelected: (Emoji) -> Unit,
    favorites: List<String> = emptyList(),
    onToggleFavorite: (String) -> Unit = {},
    userScrollEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    if (groups.all { it.emojis.isEmpty() }) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No custom emojis available", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(40.dp),
            state = state,
            userScrollEnabled = userScrollEnabled,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            groups.forEach { group ->
                if (group.emojis.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = group.guildName ?: "Unknown Server",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp, start = 4.dp)
                        )
                    }
                    items(group.emojis) { emoji ->
                        val url = emoji.getDisplayUrl()
                        val isAnimated = emoji.animated == true
                        val displayUrl = if (Settings.shared.reduceMotion &&
                            isAnimated && emoji.id != null
                        ) {
                            customEmojiCdnUrl(emoji.id, animated = false, size = 48)
                        } else {
                            url
                        }
                        val key = if (emoji.id != null) "${if (isAnimated) "a:" else ""}${emoji.name}:${emoji.id}" else (emoji.name ?: "")
                        val isFav = favorites.contains(key)

                        val menuItems = mutableListOf<ContextMenuItem>()
                        if (url != null) {
                            val u = url
                            menuItems.add(ContextMenuItem("Copy Link", { Icons.Filled.Link() }, onClick = {
                                setClipboardText(u)
                                showToast("Copied to clipboard")
                            }))
                            menuItems.add(ContextMenuItem("View Image", { Icons.Filled.OpenInNew() }, onClick = {
                                val img = EmbedImage(url = u, proxy_url = u)
                                navigationStore.openAttachmentViewer(listOf(img))
                            }))
                        }

                        menuItems.add(ContextMenuItem("Copy Emoji Code", { Icons.Filled.ContentCopy() }, onClick = {
                            val code = if (emoji.id != null) "<${if (emoji.animated == true) "a" else ""}:${emoji.name}:${emoji.id}>" else ":${emoji.name}:"
                            setClipboardText(code)
                            showToast("Copied to clipboard")
                        }))

                        if (url != null) {
                            val u = url
                            menuItems.add(ContextMenuItem("Save Image", { Icons.Filled.Download() }, onClick = {
                                uriHandler.openUri(u)
                            }))
                            menuItems.add(ContextMenuItem("Clone to other server", { Icons.Filled.Upload() }, onClick = {
                                onCloneRequested(url)
                            }))
                        }

                        menuItems.add(
                            ContextMenuItem(
                                if (isFav) "Remove from Favorites" else "Add to Favorites",
                                if (isFav) ({ Icons.Filled.Favorite() }) else ({ Icons.Rounded.FavoriteBorder() }),
                                onClick = { onToggleFavorite(key) }
                            )
                        )

                        ContextMenu(items = menuItems) {
                            Box(modifier = Modifier.size(40.dp)) {
                                if (displayUrl != null) {
                                    AsyncImage(
                                        model = displayUrl,
                                        contentDescription = emoji.name,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickableCursor {
                                                val emojiStr = if (emoji.id != null) "${if (isAnimated) "a:" else ""}${emoji.name}:${emoji.id}" else ":${emoji.name}:"
                                                emojiStore.onEmojiUsed(emojiStr)
                                                onEmojiSelected(emoji)
                                            }
                                            .padding(4.dp),
                                        filterQuality = FilterQuality.Medium,
                                        allowAnimation = isAnimated && !Settings.shared.reduceMotion
                                    )
                                } else if (emoji.name != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickableCursor {
                                                val emojiName = emoji.name
                                                val emojiStr = if (emoji.id != null) "${if (isAnimated) "a:" else ""}${emojiName}:${emoji.id}" else ":${emojiName}:"
                                                emojiStore.onEmojiUsed(emojiStr)
                                                onEmojiSelected(emoji)
                                            }
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val customEmojiFont = remember(Settings.shared.emojiPack, Settings.shared.customEmojiPackPath) {
                                            if (Settings.shared.emojiPack == me.lampu.lampcord.shared.settings.EmojiPack.CUSTOM)
                                                me.lampu.lampcord.shared.utils.customEmojiFontFamily(Settings.shared.customEmojiPackPath)
                                            else null
                                        }
                                        Text(
                                            text = emoji.name,
                                            fontSize = 24.sp,
                                            fontFamily = customEmojiFont
                                        )
                                    }
                                }

                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiServerBar(
    groups: List<EmojiGroup>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(groups) { index, group ->
                val selected = selectedIndex == index
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp, bottom = 4.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                            .clickableCursor { onSelect(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (group.iconUrl != null) {
                            AsyncImage(
                                model = group.iconUrl,
                                contentDescription = group.guildName,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = when (group.id) {
                                    "frequent" -> Icons.Filled.History()
                                    "standard_people" -> Icons.Filled.SentimentSatisfied()
                                    "standard_nature" -> Icons.Filled.EmojiNature()
                                    "standard_food" -> Icons.Filled.EmojiFoodBeverage()
                                    "standard_activity" -> Icons.Filled.SportsEsports()
                                    "standard_travel" -> Icons.Filled.EmojiTransportation()
                                    "standard_objects" -> Icons.Filled.EmojiObjects()
                                    "standard_symbols" -> Icons.Filled.EmojiSymbols()
                                    "standard_flags" -> Icons.Filled.Flag()
                                    else -> Icons.Filled.Group()
                                },
                                contentDescription = group.guildName,
                                modifier = Modifier.size(20.dp),
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
