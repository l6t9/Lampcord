@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package me.lampu.lampcord.shared.ui.settings

import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.close
import me.lampu.lampcord.shared.generated.resources.save_changes
import me.lampu.lampcord.shared.generated.resources.user_popout_about_me
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import me.lampu.lampcord.shared.model.*
import me.lampu.lampcord.shared.state.UserStore
import me.lampu.lampcord.shared.ui.components.AsyncImage
import me.lampu.lampcord.shared.ui.components.ContainedLoadingIndicator
import me.lampu.lampcord.shared.ui.components.CropImageDialog
import me.lampu.lampcord.shared.ui.components.DiscordBottomSheet
import me.lampu.lampcord.shared.ui.components.HsvColorPicker
import me.lampu.lampcord.shared.ui.components.rememberDiscordSheetState
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.ui.kit.clickableCursor
import me.lampu.lampcord.shared.utils.showToast
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfilesSettings(
    onBack: () -> Unit,
    userStore: UserStore = koinInject(),
    userApi: me.lampu.lampcord.shared.api.UserApi = koinInject()
) {
    val user by userStore.currentUser.collectAsState()
    val userVal = user ?: return

    me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen(
        title = "Profiles",
        onNavigateBack = onBack
    ) {
        ProfileSettingsContent(userVal = userVal, userApi = userApi, userStore = userStore)
    }
}

private data class CollectibleOption(val label: String, val skuId: String?, val asset: String? = null)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfileSettingsContent(
    userVal: User,
    userApi: me.lampu.lampcord.shared.api.UserApi = koinInject(),
    userStore: UserStore = koinInject(),
    profileStore: me.lampu.lampcord.shared.state.ProfileStore = koinInject(),
    guildStore: me.lampu.lampcord.shared.state.GuildStore = koinInject(),
    guildApi: me.lampu.lampcord.shared.api.GuildApi = koinInject(),
    clientProfileStore: me.lampu.lampcord.shared.state.ClientProfileStore = koinInject(),
    settingsStore: me.lampu.lampcord.shared.state.SettingsStore = koinInject()
) {
    val scope = rememberCoroutineScope()
    val guilds by guildStore.guilds.collectAsState()
    var selectedGuildId by remember { mutableStateOf<String?>(null) }
    val selectedGuild = remember(selectedGuildId, guilds) { guilds.find { it.id == selectedGuildId } }
    var profileTab by remember { mutableStateOf(0) } // 0 main, 1 per-server

    var serverProfile by remember { mutableStateOf<UserProfile?>(null) }
    var isLoadingProfile by remember { mutableStateOf(false) }
    val members by userStore.members.collectAsState()
    val currentMember = remember(selectedGuildId, members) { selectedGuildId?.let { userStore.getMember(it, userVal.id) } }

    val customProfiles by clientProfileStore.customProfiles.collectAsState()
    val localOverrides by clientProfileStore.localOverrides.collectAsState()
    val customProfile = remember(userVal.id, customProfiles, localOverrides, settingsStore.userBg, settingsStore.userPfp) {
        val local = localOverrides[userVal.id]
        val remote = if (settingsStore.userBg && settingsStore.userPfp) customProfiles[userVal.id] else null
        when {
            local == null -> remote
            remote == null -> local
            else -> local.copy(
                banner = local.banner?.takeIf { it.isNotEmpty() } ?: remote.banner,
                avatar = local.avatar?.takeIf { it.isNotEmpty() } ?: remote.avatar,
                theme_colors = local.theme_colors ?: remote.theme_colors,
                accent_color = local.accent_color ?: remote.accent_color
            )
        }
    }

    var displayName by remember(userVal.id, selectedGuildId) { mutableStateOf("") }
    var pronouns by remember(userVal.id, selectedGuildId) { mutableStateOf("") }
    var bio by remember(userVal.id, selectedGuildId) { mutableStateOf("") }
    var bannerColor by remember(userVal.id, selectedGuildId) { mutableStateOf<Int?>(null) }
    var bannerUri by remember(userVal.id, selectedGuildId) { mutableStateOf<String?>(null) }
    var localAvatarUri by remember(userVal.id, selectedGuildId) { mutableStateOf<String?>(null) }
    var themePrimaryColor by remember(userVal.id, selectedGuildId) { mutableStateOf<Int?>(null) }
    var themeSecondaryColor by remember(userVal.id, selectedGuildId) { mutableStateOf<Int?>(null) }

    var nameplateSku by remember(userVal.id) { mutableStateOf<String?>(null) }
    var decorationSku by remember(userVal.id) { mutableStateOf<String?>(null) }
    var decorationAsset by remember(userVal.id) { mutableStateOf<String?>(null) }
    var effectSku by remember(userVal.id) { mutableStateOf<String?>(null) }
    var frameSku by remember(userVal.id) { mutableStateOf<String?>(null) }
    var collectiblesDirty by remember(userVal.id) { mutableStateOf(false) }
    var nameplateOptions by remember { mutableStateOf(listOf(CollectibleOption("None", null))) }
    var decorationOptions by remember { mutableStateOf(listOf(CollectibleOption("None", null))) }
    var effectOptions by remember { mutableStateOf(listOf(CollectibleOption("None", null))) }
    var frameOptions by remember { mutableStateOf(listOf(CollectibleOption("None", null))) }

    var showColorPicker by remember { mutableStateOf(false) }
    var colorPickerTarget by remember { mutableStateOf(0) } // 0 banner,1 theme1,2 theme2
    var showAvatarPicker by remember { mutableStateOf(false) }
    var showBannerPicker by remember { mutableStateOf(false) }
    var showGuildPicker by remember { mutableStateOf(false) }
    var showAvatarMenu by remember { mutableStateOf(false) }
    var showBannerMenu by remember { mutableStateOf(false) }
    var activeCollectiblePicker by remember { mutableStateOf<String?>(null) }
    var pendingCropImage by remember { mutableStateOf<ByteArray?>(null) }

    val hasNitro = (userVal.premium_type ?: 0) > 0

    fun JsonElement?.obj() = this as? JsonObject
    fun JsonElement?.arr() = this as? JsonArray
    fun JsonElement?.str() = (this as? JsonPrimitive)?.content
    fun JsonElement?.int() = (this as? JsonPrimitive)?.content?.toIntOrNull()

    LaunchedEffect(userVal.id) {
        val purchases = userApi.getCollectiblesPurchases()
        val catalog = userApi.getCollectiblesCatalog()
        val names = linkedMapOf<String, Pair<String, String>>()
        val decos = linkedMapOf<String, CollectibleOption>()
        fun ingest(root: JsonElement?) {
            val arr = root.arr() ?: root.obj()?.get("categories")?.arr() ?: root.obj()?.get("products")?.arr() ?: return
            arr.forEach { catEl ->
                val cat = catEl.obj() ?: return@forEach
                val products = cat["products"]?.arr() ?: cat["items"]?.arr() ?: emptyList()
                products.forEach { pEl ->
                    val p = pEl.obj() ?: return@forEach
                    val sku = p["sku_id"]?.str() ?: p["skuId"]?.str() ?: p["id"]?.str() ?: return@forEach
                    val name = p["name"]?.str() ?: sku
                    val type = p["type"]?.int()
                    val np = p["nameplate"].obj()
                    if (np != null) names[sku] = name to "nameplate"
                    val dec = p["avatar_decoration"].obj() ?: p["avatarDecoration"].obj()
                    val asset = dec?.get("asset")?.str()
                    if (asset != null) decos[sku] = CollectibleOption(name, sku, asset)
                    when (type) { 1 -> names[sku] = name to "effect"; 3 -> names[sku] = name to "frame" }
                    p["items"]?.arr()?.forEach { itemEl ->
                        val item = itemEl.obj() ?: return@forEach
                        val itemType = item["type"]?.int()
                        val itemAsset = item["asset"]?.str()
                        when {
                            itemType == 0 && itemAsset != null -> decos[sku] = CollectibleOption(name, sku, itemAsset)
                            itemType == 2 -> names[sku] = name to "nameplate"
                            itemType == 1 -> names[sku] = name to "effect"
                            itemType == 3 -> names[sku] = name to "frame"
                        }
                    }
                }
            }
        }
        when (purchases) { is JsonArray -> purchases.forEach { ingest(it) }; is JsonObject -> { ingest(purchases["purchases"]); ingest(purchases) }; else -> {} }
        when (catalog) { is JsonArray -> ingest(catalog); is JsonObject -> ingest(catalog); else -> {} }
        nameplateOptions = listOf(CollectibleOption("None", null)) + names.filter { it.value.second == "nameplate" }.map { CollectibleOption(it.value.first, it.key) }
        decorationOptions = listOf(CollectibleOption("None", null)) + decos.values
        effectOptions = listOf(CollectibleOption("None", null)) + names.filter { it.value.second == "effect" }.map { CollectibleOption(it.value.first, it.key) }
        frameOptions = listOf(CollectibleOption("None", null)) + names.filter { it.value.second == "frame" }.map { CollectibleOption(it.value.first, it.key) }
    }

    LaunchedEffect(selectedGuildId, customProfile, userVal, currentMember) {
        if (selectedGuildId == null) {
            displayName = userVal.global_name ?: ""
            bio = userVal.bio?.let { me.lampu.lampcord.shared.ui.components.profiles.Profile3y3.strip(it) } ?: ""
            pronouns = userVal.pronouns ?: ""
            bannerColor = customProfile?.accent_color ?: userVal.accent_color
        } else {
            displayName = currentMember?.nick ?: ""
            bannerColor = customProfile?.accent_color
        }
        bannerUri = localOverrides[userVal.id]?.banner?.takeIf { it.isNotEmpty() } ?: customProfile?.banner
        themePrimaryColor = customProfile?.theme_colors?.getOrNull(0)
        themeSecondaryColor = customProfile?.theme_colors?.getOrNull(1)
        localAvatarUri = localOverrides[userVal.id]?.avatar?.takeIf { it.isNotEmpty() }

        isLoadingProfile = true
        val profile = if (selectedGuildId != null) userApi.getUserProfile(userVal.id, selectedGuildId) else userApi.getUserProfile(userVal.id)
        isLoadingProfile = false
        serverProfile = profile

        fun get3y3Theme(rawBio: String?): List<Int>? = rawBio?.let { b ->
            me.lampu.lampcord.shared.ui.components.profiles.Profile3y3.decode(b)?.let { json ->
                try { kotlinx.serialization.json.Json.decodeFromString<CustomProfile>(json).theme_colors } catch (_: Exception) { null }
            }
        }

        if (selectedGuildId != null) {
            profile?.guild_member?.let { userStore.cacheMember(selectedGuildId!!, userVal.id, it); displayName = it.nick ?: "" }
            profile?.guild_member_profile?.let {
                bio = it.bio?.let { b -> me.lampu.lampcord.shared.ui.components.profiles.Profile3y3.strip(b) } ?: ""
                pronouns = it.pronouns ?: ""
                val encodedTheme = get3y3Theme(it.bio)
                bannerColor = customProfile?.accent_color ?: it.accent_color
                bannerUri = localOverrides[userVal.id]?.banner?.takeIf { it.isNotEmpty() } ?: customProfile?.banner
                themePrimaryColor = it.theme_colors?.getOrNull(0) ?: customProfile?.theme_colors?.getOrNull(0) ?: encodedTheme?.getOrNull(0)
                themeSecondaryColor = it.theme_colors?.getOrNull(1) ?: customProfile?.theme_colors?.getOrNull(1) ?: encodedTheme?.getOrNull(1)
            }
        } else {
            displayName = userVal.global_name ?: ""
            bio = userVal.bio?.let { b -> me.lampu.lampcord.shared.ui.components.profiles.Profile3y3.strip(b) } ?: ""
            pronouns = userVal.pronouns ?: ""
            val encodedTheme = get3y3Theme(userVal.bio)
            bannerColor = customProfile?.accent_color ?: userVal.accent_color
            bannerUri = localOverrides[userVal.id]?.banner?.takeIf { it.isNotEmpty() } ?: customProfile?.banner
            themePrimaryColor = profile?.user_profile?.theme_colors?.getOrNull(0) ?: customProfile?.theme_colors?.getOrNull(0) ?: encodedTheme?.getOrNull(0)
            themeSecondaryColor = profile?.user_profile?.theme_colors?.getOrNull(1) ?: customProfile?.theme_colors?.getOrNull(1) ?: encodedTheme?.getOrNull(1)

            val meta = profile?.user_profile
            val refs = meta?.collectibles.orEmpty()
            refs.forEach { ref -> when (ref.type) { 2 -> if (!ref.sku_id.isNullOrBlank()) nameplateSku = ref.sku_id; 0 -> if (!ref.sku_id.isNullOrBlank()) decorationSku = ref.sku_id; 1 -> if (!ref.sku_id.isNullOrBlank()) effectSku = ref.sku_id; 3 -> if (!ref.sku_id.isNullOrBlank()) frameSku = ref.sku_id } }
            val dec = profile?.user?.avatar_decoration_data ?: profile?.user?.collectibles?.avatar_decoration
            if (dec?.sku_id != null) decorationSku = dec.sku_id
            decorationAsset = dec?.asset
            effectSku = meta?.profile_effect?.sku_id ?: effectSku
            frameSku = meta?.profile_frame?.sku_id ?: frameSku
            if (nameplateSku == null) nameplateSku = profile?.user?.collectibles?.nameplate?.asset // fallback display only
        }
    }


    val previewProfile = remember(userVal, displayName, pronouns, bio, bannerColor, themePrimaryColor, themeSecondaryColor, selectedGuildId, serverProfile, nameplateSku, decorationSku, decorationAsset, effectSku, frameSku) {
        val themeColors = listOfNotNull(themePrimaryColor, themeSecondaryColor).ifEmpty { null }
        val meta = UserProfileMetadata(bio = bio, accent_color = bannerColor, pronouns = pronouns, theme_colors = themeColors,
            profile_effect = effectSku?.let { ProfileEffect(sku_id = it) },
            profile_frame = frameSku?.let { ProfileEffect(sku_id = it) })
        serverProfile?.copy(
            user = userVal.copy(
                global_name = if (selectedGuildId == null) displayName else userVal.global_name,
                pronouns = if (selectedGuildId == null) pronouns else userVal.pronouns,
                bio = if (selectedGuildId == null) bio else userVal.bio,
                accent_color = if (selectedGuildId == null) bannerColor else userVal.accent_color,
                avatar_decoration_data = if (decorationSku != null || decorationAsset != null) AvatarDecorationData(asset = decorationAsset ?: "", sku_id = decorationSku) else userVal.avatar_decoration_data,
                collectibles = userVal.collectibles?.copy(nameplate = nameplateSku?.let { Nameplate(asset = it) } ?: userVal.collectibles?.nameplate)
            ),
            user_profile = if (selectedGuildId == null) meta else serverProfile?.user_profile,
            guild_member_profile = if (selectedGuildId != null) meta else serverProfile?.guild_member_profile,
            guild_member = if (selectedGuildId != null) serverProfile?.guild_member?.copy(nick = displayName) else serverProfile?.guild_member,
            guild_id = selectedGuildId
        ) ?: UserProfile(
            user = userVal.copy(global_name = displayName, pronouns = pronouns, bio = bio, accent_color = bannerColor),
            user_profile = meta,
            guild_id = selectedGuildId
        )
    }

    fun saveProfile() {
        scope.launch {
            val themeColors = listOfNotNull(themePrimaryColor, themeSecondaryColor)
            var finalBio = bio
            if (!hasNitro && settingsStore.profile3y3 && selectedGuildId == null) {
                val custom = CustomProfile(theme_colors = themeColors.ifEmpty { null })
                val encoded = me.lampu.lampcord.shared.ui.components.profiles.Profile3y3.encode(kotlinx.serialization.json.Json.encodeToString(custom))
                finalBio += encoded
            }
            clientProfileStore.setLocalOverride(
                userVal.id,
                CustomProfile(user_id = userVal.id, banner = bannerUri?.takeIf { it.isNotEmpty() }, avatar = localAvatarUri?.takeIf { it.isNotEmpty() }, theme_colors = themeColors.ifEmpty { null }, accent_color = bannerColor)
            )
            if (selectedGuildId == null) {
                val updated = userApi.patchUser(User.Partial(global_name = displayName))
                if (updated != null) userStore.handleUserUpdate(updated)
                userApi.patchUserProfile(UserProfileMetadata.Partial(
                    bio = finalBio, pronouns = pronouns,
                    theme_colors = if (hasNitro) themeColors.ifEmpty { null } else null,
                    accent_color = if (hasNitro) bannerColor else null,
                    banner = if (hasNitro) bannerUri else null
                ))
                if (collectiblesDirty) {
                    userApi.patchUserProfileRaw(buildJsonObject {
                        put("nameplate_sku_id", nameplateSku?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("avatar_decoration_sku_id", decorationSku?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("avatar_decoration_id", decorationAsset?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("profile_effect_sku_id", effectSku?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("profile_frame_sku_id", frameSku?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("profile_effect_id", effectSku?.let { JsonPrimitive(it) } ?: JsonNull)
                        put("profile_frame_id", frameSku?.let { JsonPrimitive(it) } ?: JsonNull)
                    })
                }
            } else {
                val updated = guildApi.updateSelfMember(selectedGuildId!!, Member.Partial(nick = displayName, bio = finalBio, pronouns = pronouns, banner = if (hasNitro) bannerUri else null))
                if (updated != null) userStore.cacheMember(selectedGuildId!!, userVal.id, updated)
            }
            profileStore.preloadOwnProfile(userVal.id, force = true)
            showToast("Profile saved!")
        }
    }

    if (pendingCropImage != null) {
        CropImageDialog(
            imageBytes = pendingCropImage!!,
            onConfirm = { croppedBytes ->
                val mimeType = "image/png"
                val base64 = me.lampu.lampcord.shared.utils.base64Encode(croppedBytes)
                val dataUri = "data:$mimeType;base64,$base64"
                scope.launch {
                    clientProfileStore.setLocalAvatar(userVal.id, dataUri)
                    if (selectedGuildId == null) {
                        val updated = userApi.patchUser(User.Partial(avatar = dataUri))
                        if (updated != null) userStore.handleUserUpdate(updated)
                    } else {
                        val updated = guildApi.updateSelfMember(selectedGuildId!!, Member.Partial(avatar = dataUri))
                        if (updated != null) userStore.cacheMember(selectedGuildId!!, userVal.id, updated)
                    }
                    showToast("Avatar updated!")
                }
                pendingCropImage = null
            },
            onDismiss = { pendingCropImage = null }
        )
    }

    me.lampu.lampcord.shared.utils.FilePicker(show = showAvatarPicker, onDismiss = { showAvatarPicker = false }, onFileSelected = { files ->
        val file = files.firstOrNull() ?: return@FilePicker
        pendingCropImage = file.second
        showAvatarPicker = false
    })
    me.lampu.lampcord.shared.utils.FilePicker(show = showBannerPicker, onDismiss = { showBannerPicker = false }, onFileSelected = { files ->
        val file = files.firstOrNull() ?: return@FilePicker
        val fileName = file.first.lowercase()
        val mimeType = when {
            fileName.endsWith(".png") -> "image/png"
            fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") -> "image/jpeg"
            fileName.endsWith(".gif") -> "image/gif"
            fileName.endsWith(".webp") -> "image/webp"
            else -> "image/png"
        }
        val base64 = me.lampu.lampcord.shared.utils.base64Encode(file.second)
        bannerUri = "data:$mimeType;base64,$base64"
        showBannerPicker = false
    })

    if (showColorPicker) {
        AlertDialog(onDismissRequest = { showColorPicker = false }, confirmButton = {}, text = {
            val initialColor = when (colorPickerTarget) { 0 -> bannerColor; 1 -> themePrimaryColor; else -> themeSecondaryColor }
            HsvColorPicker(
                initialColor = initialColor?.let { Color(it or 0xFF000000.toInt()) } ?: Color.Gray,
                onColorSelected = { selectedColor ->
                    val colorInt = (selectedColor.red * 255).toInt() shl 16 or ((selectedColor.green * 255).toInt() shl 8) or (selectedColor.blue * 255).toInt()
                    when (colorPickerTarget) { 0 -> bannerColor = colorInt; 1 -> themePrimaryColor = colorInt; 2 -> themeSecondaryColor = colorInt }
                    showColorPicker = false
                },
                onDismiss = { showColorPicker = false }
            )
        }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false))
    }

    if (showAvatarMenu) {
        DiscordBottomSheet(onDismissRequest = { showAvatarMenu = false }, sheetState = rememberDiscordSheetState()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Avatar", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(8.dp))
                ListItem(headlineContent = { Text("Upload image") }, modifier = Modifier.clickableCursor { showAvatarMenu = false; showAvatarPicker = true })
                ListItem(headlineContent = { Text("Change decoration") }, modifier = Modifier.clickableCursor { showAvatarMenu = false; activeCollectiblePicker = "decoration" })
                ListItem(headlineContent = { Text("Remove avatar") }, modifier = Modifier.clickableCursor {
                    showAvatarMenu = false
                    scope.launch {
                        if (selectedGuildId == null) {
                            val updated = userApi.patchUser(User.Partial(avatar = null))
                            if (updated != null) userStore.handleUserUpdate(updated)
                        } else {
                            val updated = guildApi.updateSelfMember(selectedGuildId!!, Member.Partial(avatar = null))
                            if (updated != null) userStore.cacheMember(selectedGuildId!!, userVal.id, updated)
                        }
                    }
                })
            }
        }
    }

    if (showBannerMenu) {
        DiscordBottomSheet(onDismissRequest = { showBannerMenu = false }, sheetState = rememberDiscordSheetState()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Banner", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(8.dp))
                ListItem(headlineContent = { Text("Upload image") }, modifier = Modifier.clickableCursor { showBannerMenu = false; showBannerPicker = true })
                ListItem(headlineContent = { Text("Banner color") }, modifier = Modifier.clickableCursor { showBannerMenu = false; colorPickerTarget = 0; showColorPicker = true })
                ListItem(headlineContent = { Text("Remove banner") }, modifier = Modifier.clickableCursor { showBannerMenu = false; bannerUri = "" })
            }
        }
    }

    if (showGuildPicker) {
        DiscordBottomSheet(onDismissRequest = { showGuildPicker = false }, sheetState = rememberDiscordSheetState()) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Text("Per-server Profiles", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    item {
                        ListItem(headlineContent = { Text("Main Profile") }, modifier = Modifier.clickableCursor { selectedGuildId = null; profileTab = 0; showGuildPicker = false })
                    }
                    items(guilds.size) { idx ->
                        val guild = guilds[idx]
                        ListItem(
                            headlineContent = { Text(guild.name ?: "Unknown") },
                            modifier = Modifier.clickableCursor { selectedGuildId = guild.id; profileTab = 1; showGuildPicker = false },
                            leadingContent = {
                                val iconUrl = guild.icon?.let { "https://cdn.discordapp.com/icons/${guild.id}/$it.png?size=64" }
                                if (iconUrl != null) AsyncImage(model = iconUrl, contentDescription = null, modifier = Modifier.size(32.dp).clip(CircleShape))
                                else Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) { Text(guild.name?.take(1) ?: "?", style = MaterialTheme.typography.labelSmall) }
                            }
                        )
                    }
                }
            }
        }
    }

    fun optionsFor(kind: String): List<CollectibleOption> = when (kind) {
        "nameplate" -> nameplateOptions
        "decoration" -> decorationOptions
        "effect" -> effectOptions
        "frame" -> frameOptions
        else -> listOf(CollectibleOption("None", null))
    }
    fun selectedLabel(kind: String): String = when (kind) {
        "nameplate" -> optionsFor(kind).firstOrNull { it.skuId == nameplateSku || (nameplateSku != null && it.asset == nameplateSku) }?.label ?: (nameplateSku ?: "None")
        "decoration" -> optionsFor(kind).firstOrNull { it.skuId == decorationSku }?.label ?: (decorationSku ?: "None")
        "effect" -> optionsFor(kind).firstOrNull { it.skuId == effectSku }?.label ?: (effectSku ?: "None")
        "frame" -> optionsFor(kind).firstOrNull { it.skuId == frameSku }?.label ?: (frameSku ?: "None")
        else -> "None"
    }

    if (activeCollectiblePicker != null) {
        val kind = activeCollectiblePicker!!
        DiscordBottomSheet(onDismissRequest = { activeCollectiblePicker = null }, sheetState = rememberDiscordSheetState()) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(kind.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(8.dp))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    val opts = optionsFor(kind)
                    items(opts.size) { idx ->
                        val opt = opts[idx]
                        ListItem(
                            headlineContent = { Text(opt.label) },
                            supportingContent = { if (opt.skuId != null) Text(opt.skuId, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.clickableCursor {
                                when (kind) {
                                    "nameplate" -> nameplateSku = opt.skuId
                                    "decoration" -> { decorationSku = opt.skuId; decorationAsset = opt.asset }
                                    "effect" -> effectSku = opt.skuId
                                    "frame" -> frameSku = opt.skuId
                                }
                                collectiblesDirty = true
                                activeCollectiblePicker = null
                            }
                        )
                    }
                }
            }
        }
    }


    val gradientColors = listOfNotNull(
        themePrimaryColor?.let { Color(it or 0xFF000000.toInt()) },
        themeSecondaryColor?.let { Color(it or 0xFF000000.toInt()) },
        bannerColor?.let { Color(it or 0xFF000000.toInt()) }
    ).ifEmpty { listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceContainerLow) }
    val bgBrush = Brush.verticalGradient(gradientColors)

    val avatarModel = localAvatarUri?.takeIf { it.isNotBlank() } ?: previewProfile.user.avatar?.let { "https://cdn.discordapp.com/avatars/${userVal.id}/$it.png?size=256" }
    val bannerModel = bannerUri?.takeIf { it.isNotBlank() }

    @Composable
    fun EditRow(label: String, value: String, placeholder: String = "", onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickableCursor(onClick = onClick)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(value.ifBlank { placeholder }, style = MaterialTheme.typography.bodyLarge, color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    @Composable
    fun EditorFields(modifier: Modifier = Modifier) {
        Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            // profile preview header (no frames/effects card; just avatar/banner area)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.20f))) {
                Column {
                    Box(Modifier.fillMaxWidth().height(120.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)).clickableCursor { showBannerMenu = true }) {
                        if (bannerModel != null) {
                            AsyncImage(model = bannerModel, contentDescription = "Banner", modifier = Modifier.fillMaxSize())
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Edit(), null, modifier = Modifier.size(16.dp))
                        }
                    }
                    Box(Modifier.padding(start = 16.dp, top = (-36).dp)) {
                        Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(4.dp).clip(CircleShape).clickableCursor { showAvatarMenu = true }) {
                            if (avatarModel != null) {
                                AsyncImage(model = avatarModel, contentDescription = "Avatar", modifier = Modifier.fillMaxSize().clip(CircleShape))
                            } else {
                                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                    Text((displayName.ifBlank { userVal.username ?: "?" }).take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
                                }
                            }
                            Box(Modifier.align(Alignment.BottomEnd).size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Edit(), null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(displayName.ifBlank { userVal.global_name ?: userVal.username ?: "" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
                    Text("@${userVal.username ?: ""}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                    Spacer(Modifier.height(12.dp))
                }
            }

            Spacer(Modifier.height(16.dp))

            Text("Display Name", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(value = displayName, onValueChange = { displayName = it }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f), focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)))

            Spacer(Modifier.height(12.dp))
            EditRow("Display Name Styles", value = "Default", placeholder = "Default") { showToast("Display name styles editor coming soon") }

            if (selectedGuildId == null) {
                EditRow("Pronouns", value = pronouns, placeholder = "Add pronouns") { /* inline below */ }
                OutlinedTextField(value = pronouns, onValueChange = { pronouns = it }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true,
                    placeholder = { Text("Pronouns") },
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f), focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)))
                Spacer(Modifier.height(12.dp))
            }

            EditRow("Badges", value = "View badges", placeholder = "Badges") { showToast("Badge management not available yet") }

            Text("Bio", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(value = bio, onValueChange = { bio = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp), shape = RoundedCornerShape(12.dp),
                placeholder = { Text(stringResource(Res.string.user_popout_about_me)) },
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f), focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)))

            Spacer(Modifier.height(8.dp))
            EditRow("Avatar Decoration", value = selectedLabel("decoration")) { activeCollectiblePicker = "decoration" }
            EditRow("Profile Effect", value = selectedLabel("effect")) { activeCollectiblePicker = "effect" }
            EditRow("Profile Frame", value = selectedLabel("frame")) { activeCollectiblePicker = "frame" }
            EditRow("Nameplate", value = selectedLabel("nameplate")) { activeCollectiblePicker = "nameplate" }
            EditRow("Server Tag", value = userVal.primary_guild?.tag ?: "None", placeholder = "None") { showToast("Server tag editing not available yet") }

            Spacer(Modifier.height(20.dp))
        }
    }

    Box(Modifier.fillMaxSize().background(bgBrush)) {
        Column(Modifier.fillMaxSize()) {
            // top bar: tabs + save
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Edit Profile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (selectedGuildId == null) "Main Profile" else (selectedGuild?.name ?: "Per-server Profile"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { saveProfile() }, shape = CircleShape) { Text(stringResource(Res.string.save_changes)) }
            }

            // tabs
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = profileTab == 0,
                    onClick = { profileTab = 0; selectedGuildId = null },
                    label = { Text("Main Profile") }
                )
                FilterChip(
                    selected = profileTab == 1,
                    onClick = { profileTab = 1; showGuildPicker = true },
                    label = { Text("Per-server Profiles") }
                )
            }

            if (isLoadingProfile) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val isCompact = maxWidth < 700.dp
                    if (isCompact) {
                        EditorFields(Modifier.fillMaxSize())
                    } else {
                        // desktop: left side menu + editor
                        Row(Modifier.fillMaxSize()) {
                            Surface(
                                modifier = Modifier.width(220.dp).fillMaxHeight().padding(12.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Profiles", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    NavigationDrawerItem(label = { Text("Main Profile") }, selected = selectedGuildId == null, onClick = { selectedGuildId = null; profileTab = 0 }, icon = { Icon(Icons.Rounded.Person(), null) })
                                    NavigationDrawerItem(label = { Text("Per-server Profiles") }, selected = selectedGuildId != null, onClick = { showGuildPicker = true }, icon = { Icon(Icons.Rounded.Public(), null) })
                                    if (selectedGuild != null) {
                                        Spacer(Modifier.height(8.dp))
                                        Text("Editing: ${selectedGuild.name}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            EditorFields(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}
