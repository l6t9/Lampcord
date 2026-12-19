package me.lampu.lampcord.shared.settings

import com.russhwolf.settings.Settings as KmpSettings
import com.russhwolf.settings.set
import androidx.compose.runtime.mutableStateOf
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class Settings(private val settings: KmpSettings) {

    var discordToken by preference("discord_token", "")
    var installationId by preference("installation_id", "")
    var savedAccountsJson by preference("saved_accounts", "[]")
    var rustCoreSecrets by preference("rust_core_secrets", "")
    var language by preference("language", me.lampu.lampcord.shared.i18n.LANGUAGE_SYSTEM)
    var pureBlack by preferenceBoolean("pure_black", false)
    var enableSystemWindowFrame by preferenceBoolean("enable_system_window_frame", false)
    var minimizeToTrayOnClose by preferenceBoolean(
        "minimize_to_tray_on_close",
        me.lampu.lampcord.shared.utils.getPlatformName() == "macos"
    )
    var desktopTrayToggleOnClick by preferenceBoolean("desktop_tray_toggle_on_click", true)
    var themeMode by preferenceEnum("theme_mode", ThemeMode.AUTO)
    var discordThemeVariant by preferenceEnum("discord_theme_variant", DiscordThemeVariant.DARK)
    var themePaletteStyle by preferenceEnum("theme_palette_style", ThemePaletteStyle.TONAL_SPOT)
    var appFont by preferenceEnum("app_font", FontOption.SYSTEM)
    var emojiPack by preferenceEnum("emoji_pack", EmojiPack.SYSTEM)
    var customEmojiPackPath by preference("custom_emoji_pack_path", "")
    var customEmojiPackName by preference("custom_emoji_pack_name", "")
    var accentColor by preference("accent_color", "#5865F2")
    var materialYou by preferenceBoolean("material_you", true)
    var iconPack by preferenceEnum("icon_pack", IconPack.MATERIAL)
    var showHiddenChannels by preferenceBoolean("show_hidden_channels", false)
    var syncAppearance by preferenceBoolean("sync_appearance", true)
    var fontScale by preferenceFloat("font_scale", 1.0f)
    var showAvatarDecorations by preferenceBoolean("show_avatar_decorations", true)
    var showProfileEffects by preferenceBoolean("show_profile_effects", true)
    var showProfileFrames by preferenceBoolean("show_profile_frames", true)
    var showNameplates by preferenceBoolean("show_nameplates", true)
    var showDisplayNameStyles by preferenceBoolean("show_display_name_styles", true)
    var customFontPath by preference("custom_font_path", "")
    var customFontName by preference("custom_font_name", "")
    var chatBackground by preference("chat_background", "")
    var activeThemeJson by preference("active_theme_json", "")
    var installedThemesJson by preference("installed_themes_json", "[]")
    var searchHistoryJson by preference("search_history", "[]")
    var openGuildFolders by preference("open_guild_folders", "")
    var tapTap by preferenceEnum("taptap_action", TapTapAction.REPLY_OR_EDIT)
    var tapTapEmoji by preference("taptap_emoji", "")

    var chatGestures by preferenceEnum("chat_gestures", ChatGestures.SWIPE_TO_MEMBERS)
    var swipeToReplyEnabled by preferenceBoolean("swipe_to_reply_enabled", false)
    var animateStickers by preferenceEnum("animate_stickers", StickerAnimation.ALWAYS)
    var panelType by preferenceEnum("panel_type", PanelType.OVERLAPPING)
    var reduceMotion by preferenceBoolean("reduce_motion", false)
    var hapticFeedback by preferenceBoolean("haptic_feedback", true)
    var marqueeText by preferenceBoolean("marquee_text", false)

    val marqueeEnabled: Boolean get() = marqueeText && !reduceMotion
    var verboseLogging by preferenceBoolean("verbose_logging", false)
    var devtoolsUnlocked by preferenceBoolean("devtools_unlocked", false)
    var windowWidth by preferenceInt("window_width", 1200)
    var windowHeight by preferenceInt("window_height", 800)
    var windowPlacement by preference("window_placement", "floating")

    var transparencyMode by preferenceEnum("transparency_mode", TransparencyMode.NONE)
    var enableCustomFonts by preferenceBoolean("enable_custom_fonts", true)
    var enableCustomSounds by preferenceBoolean("enable_custom_sounds", true)

    var chatboxBackgroundOpacity by preferenceFloat("chatbox_background_opacity", 1.0f)
    var chatboxBorderRadius by preferenceInt("chatbox_border_radius", 16)
    var chatboxHeight by preferenceInt("chatbox_height", 40)
    var chatboxHideUploadButton by preferenceBoolean("chatbox_hide_upload_button", false)
    var chatboxHideEmojiButton by preferenceBoolean("chatbox_hide_emoji_button", false)
    var chatboxHideVoiceButton by preferenceBoolean("chatbox_hide_voice_button", false)
    var chatboxShowSendButton by preferenceBoolean("chatbox_show_send_button", false)
    var mobileShowChannelListButton by preferenceBoolean("mobile_show_channel_list_button", true)
    var mobileShowMemberListButton by preferenceBoolean("mobile_show_member_list_button", true)
    var chatboxFontSize by preferenceFloat("chatbox_font_size", 1.0f)
    var chatboxShowAvatar by preferenceBoolean("chatbox_show_avatar", false)

    var favoritesServerEnabled by preferenceBoolean("favorites_server_enabled", false)
    var catboxUploadEnabled by preferenceBoolean("catbox_upload_enabled", true)
    var litterboxUploadEnabled by preferenceBoolean("litterbox_upload_enabled", true)
    var favoriteChannelsJson by preference("favorite_channels_v1", "[]")
    var dmCategoriesJson by preference("dm_categories_v1", "[]")
    var dmCategoriesShowSelected by preferenceBoolean("dm_categories_show_selected", true)
    var dmCategoriesShowUnread by preferenceBoolean("dm_categories_show_unread", false)
    var dmCategoriesHideEmpty by preferenceBoolean("dm_categories_hide_empty", false)
    var freeNitroEmojis by preferenceBoolean("free_nitro_emojis", false)
    var realmojis by preferenceBoolean("realmojis", false)
    var compoundRealmojis by preferenceBoolean("compound_realmojis", true)
    var useWebpEmojis by preferenceBoolean("use_webp_emojis", true)

    var cleanChannelsRemoveEmojis by preferenceBoolean("clean_channels_remove_emojis", false)
    var cleanChannelsHideSymbols by preferenceBoolean("clean_channels_hide_symbols", false)
    var cleanChannelsNormalizeLetters by preferenceBoolean("clean_channels_normalize_letters", false)
    var cleanChannelsCapitalizeCategories by preferenceBoolean("clean_channels_capitalize_categories", false)

    var messageLoggerEnabled by preferenceBoolean("message_logger_enabled", false)
    var messageLoggerIgnoreBots by preferenceBoolean("message_logger_ignore_bots", false)
    var messageLoggerIgnoreSelf by preferenceBoolean("message_logger_ignore_self", false)

    var notificationsEnabled by preferenceBoolean("notifications_enabled", true)
    var backgroundAccountNotifications by preferenceBoolean("background_account_notifications", true)
    var showMessagePreview by preferenceBoolean("show_message_preview", true)
    var showInAppNotifications by preferenceBoolean("show_in_app_notifications", true)
    var notificationSound by preferenceBoolean("notification_sound", true)
    var incomingCallSound by preferenceBoolean("incoming_call_sound", true)
    var disableAllSounds by preferenceBoolean("disable_all_sounds", false)
    var disabledAppSounds by preference("disabled_app_sounds", "")

    var bypassUploadLimit by preferenceBoolean("bypass_upload_limit", true)
    var showContextMenuMessage by preferenceBoolean("show_context_menu_message", false)
    var messageSpacingMode by preferenceEnum("message_spacing_mode", MessageSpacingMode.DEFAULT)
    var compactMode by preferenceBoolean("compact_mode", false)
    var chatBubbles by preferenceBoolean("chat_bubbles", false)
    var silentTyping by preferenceBoolean("silent_typing", false)
    var silentTypingButtonEnabled by preferenceBoolean("silent_typing_button_enabled", false)
    var musicPresenceEnabled by preferenceBoolean("music_presence_enabled", true)
    var hideBlockedMessages by preferenceBoolean("hide_blocked_messages", false)
    var showPermissions by preferenceBoolean("show_permissions", true)
    var emojiUsageJson by preference("emoji_usage_v4", "{}")
    var stickerUsageJson by preference("sticker_usage_v1", "{}")
    var favoriteEmojisJson by preference("favorite_emojis_v1", "[]")
    var favoriteStickersJson by preference("favorite_stickers_v1", "[]")
    var videoVolume by preferenceFloat("video_volume", 0.2f)
    var localProfileOverrides by preference("local_profile_overrides_v1", "{}")
    var readStateAcks by preference("read_state_acks_v1", "{}")
    var profile3y3 by preferenceBoolean("profile_3y3", false)
    var userBg by preferenceBoolean("user_bg", false)
    var userPfp by preferenceBoolean("user_pfp", false)
    var checkForUpdates by preferenceBoolean("check_for_updates", true)
    var lastAnnouncedUpdateVersion by preference("last_announced_update_version", "")
    var installedNightlyDigest by preference("installed_nightly_digest", "")
    var lastUpdateCheckTimestamp by preferenceLong("last_update_check_timestamp", 0L)
    var updateNotifications by preferenceBoolean("update_notifications", true)
    var updateChannel by preference("update_channel", "")
    var updateInstallMethod by preference("update_install_method", "SYSTEM")
    var autoInstallUpdates by preferenceBoolean("auto_install_updates", false)
    var slimNavBar by preferenceBoolean("hide_nav_labels", false)
    var showChatSearch by preferenceBoolean("show_chat_search", true)
    var showChatPins by preferenceBoolean("show_chat_pins", false)
    var showCallButton by preferenceBoolean("show_call_button", false)
    var showNavHome by preferenceBoolean("show_nav_home", true)
    var showNavDm by preferenceBoolean("show_nav_dm", false)
    var showNavFriends by preferenceBoolean("show_nav_friends", true)
    var showNavSearch by preferenceBoolean("show_nav_search", true)
    var showNavMentions by preferenceBoolean("show_nav_mentions", true)
    var showNavSettings by preferenceBoolean("show_nav_settings", true)
    var useYouBar by preferenceBoolean("use_you_bar", false)
    var floatingNavBar by preferenceBoolean("floating_nav_bar", me.lampu.lampcord.shared.utils.getPlatformName() == "ios")
    var horizontalGuildBar by preferenceBoolean("horizontal_guild_bar", false)
    var guildFolderColumns by preferenceBoolean("guild_folder_columns", false)
    var guildFolderCloseOthers by preferenceBoolean("guild_folder_close_others", false)
    var guildIconShape by preference("guild_icon_shape", "circle") // "rounded" | "circle"
    var showChannelsAndRolesLink by preferenceBoolean("show_channels_and_roles_link", true)
    var mobileTopBar by preferenceBoolean("mobile_top_bar", false)
    var navTabsOrderJson by preference("nav_tabs_order", "[\"home\",\"dm\",\"search\",\"mentions\",\"you\"]")
    var secretTabEnabled by preferenceBoolean("secret_tab_enabled", false)
    var textReplaceJson by preference("text_replace_v1", "[]")

    var onboardingCompleted by preferenceBoolean("onboarding_completed", false)

    var noiseCancellation by preferenceBoolean("noise_cancellation", true)
    var voiceEchoCancellation by preferenceBoolean("voice_echo_cancellation", true)
    var voiceAutomaticGainControl by preferenceBoolean("voice_automatic_gain_control", true)
    var voiceNoiseSuppression by preferenceBoolean("voice_noise_suppression", false)
    var voiceInputProfile by preferenceEnum("voice_input_profile", VoiceInputProfile.VOICE_ISOLATION)
    var voiceInputMode by preferenceEnum("voice_input_mode", VoiceInputMode.VOICE_ACTIVITY)
    var voiceVadAutoThreshold by preferenceBoolean("voice_vad_auto_threshold", true)
    var voiceVadThreshold by preferenceFloat("voice_vad_threshold", -60f)
    var voiceVadUseKrisp by preferenceBoolean("voice_vad_use_krisp", true)
    var voicePttReleaseDelay by preferenceInt("voice_ptt_release_delay", 20)
    var voiceAttenuation by preferenceInt("voice_attenuation", 0)
    var voiceAttenuateWhileSpeakingSelf by preferenceBoolean("voice_attenuate_self", false)
    var voiceAttenuateWhileSpeakingOthers by preferenceBoolean("voice_attenuate_others", true)
    var voiceInputDevice by preference("voice_input_device", "")
    var voiceOutputDevice by preference("voice_output_device", "")
    var voiceInputVolume by preferenceFloat("voice_input_volume", 1.0f)
    var voiceOutputVolume by preferenceFloat("voice_output_volume", 1.0f)
    var httpProxyUrl by preference("http_proxy_url", "")
    var requiemThemeMigrated by preferenceBoolean("requiem_theme_migrated", false)
    var discordThemeMigrated by preferenceBoolean("discord_theme_migrated", false)

    init {
        if (!settings.hasKey("swipe_to_reply_enabled")) {
            swipeToReplyEnabled = chatGestures == ChatGestures.SWIPE_TO_REPLY
        }
        if (!requiemThemeMigrated) {
            requiemThemeMigrated = true
        }
        if (!discordThemeMigrated) {
            // Migrate from old M3E/Requiem-default setup to Discord-variant system.
            if (settings.hasKey("theme_palette_style") || !settings.hasKey("discord_theme_variant")) {
                discordThemeVariant = when {
                    pureBlack -> DiscordThemeVariant.ONYX
                    themeMode == ThemeMode.LIGHT -> DiscordThemeVariant.LIGHT
                    else -> DiscordThemeVariant.DARK
                }
            }
            discordThemeMigrated = true
        }
    }

    fun isGuildFolderOpen(key: String): Boolean =
        openGuildFolders.split(';').any { it == key }

    fun setGuildFolderOpen(key: String, open: Boolean) {
        if (key.isBlank()) return
        val folders = openGuildFolders.split(';').filter { it.isNotEmpty() }.toMutableSet()
        if (open) folders.add(key) else folders.remove(key)
        openGuildFolders = folders.joinToString(";")
    }

    /** Opens one folder and closes every other one, accordion-style. */
    fun openGuildFolderExclusively(key: String) {
        if (key.isBlank()) return
        openGuildFolders = key
    }

    fun getLastChannel(guildId: String): String? {
        val id = settings.getString("last_channel_$guildId", "")
        return if (id.isBlank()) null else id
    }

    fun setLastChannel(guildId: String, channelId: String) {
        settings["last_channel_$guildId"] = channelId
    }

    fun getLastGuild(): String? {
        val id = settings.getString("last_guild", "")
        return if (id.isBlank()) null else id
    }

    fun setLastGuild(guildId: String) {
        settings["last_guild"] = guildId
    }

    fun clearLastGuild() {
        settings.remove("last_guild")
    }

    private inline fun <reified T : Enum<T>> preferenceEnum(key: String, defaultValue: T): ReadWriteProperty<Any?, T> =
        object : ReadWriteProperty<Any?, T> {
            private val value = mutableStateOf(
                settings.getString(key, defaultValue.name)
                    .let { name -> enumValues<T>().find { it.name == name } ?: defaultValue }
            )

            override fun getValue(thisRef: Any?, property: KProperty<*>): T = value.value

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
                this.value.value = value
                settings[key] = value.name
            }
        }

    private fun preference(key: String, defaultValue: String): ReadWriteProperty<Any?, String> =
        object : ReadWriteProperty<Any?, String> {
            private val value = mutableStateOf(settings.getString(key, defaultValue))

            override fun getValue(thisRef: Any?, property: KProperty<*>): String = value.value

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
                this.value.value = value
                settings[key] = value
            }
        }

    private fun preferenceBoolean(key: String, defaultValue: Boolean): ReadWriteProperty<Any?, Boolean> =
        object : ReadWriteProperty<Any?, Boolean> {
            private val state = mutableStateOf(settings.getBoolean(key, defaultValue))

            override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = state.value

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
                state.value = value
                settings[key] = value
            }
        }

    private fun preferenceFloat(key: String, defaultValue: Float): ReadWriteProperty<Any?, Float> =
        object : ReadWriteProperty<Any?, Float> {
            private val state = mutableStateOf(settings.getFloat(key, defaultValue))

            override fun getValue(thisRef: Any?, property: KProperty<*>): Float = state.value

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Float) {
                state.value = value
                settings[key] = value
            }
        }

    private fun preferenceInt(key: String, defaultValue: Int): ReadWriteProperty<Any?, Int> =
        object : ReadWriteProperty<Any?, Int> {
            private val state = mutableStateOf(settings.getInt(key, defaultValue))

            override fun getValue(thisRef: Any?, property: KProperty<*>): Int = state.value

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
                state.value = value
                settings[key] = value
            }
        }

    private fun preferenceLong(key: String, defaultValue: Long): ReadWriteProperty<Any?, Long> =
        object : ReadWriteProperty<Any?, Long> {
            private val state = mutableStateOf(settings.getLong(key, defaultValue))

            override fun getValue(thisRef: Any?, property: KProperty<*>): Long = state.value

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) {
                state.value = value
                settings[key] = value
            }
        }

    companion object {
        val shared: Settings by lazy { Settings(createSettings()) }
    }
}

enum class MessageSpacingMode {
    COMPACT,
    DEFAULT,
    SPACIOUS
}

enum class VoiceInputMode {
    VOICE_ACTIVITY,
    PUSH_TO_TALK
}

enum class VoiceInputProfile {
    VOICE_ISOLATION,
    STUDIO,
    CUSTOM
}
