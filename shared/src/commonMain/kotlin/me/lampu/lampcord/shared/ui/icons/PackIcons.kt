package me.lampu.lampcord.shared.ui.icons

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.lampu.lampcord.shared.settings.IconPack

/** ThemesPlus iconpack metadata (checked-in copy of their list.json). */
data class ThemePack(val id: String, val iconPack: IconPack, val load: String, val suffix: String)

object ThemePacks {
    private const val ICON_PATH = "design/components/Icon/native/redesign/generated/images/"

    val all: List<ThemePack> = listOf(
        ThemePack(
            id = "solar",
            iconPack = IconPack.SOLAR,
            load = "https://raw.githubusercontent.com/mudrhiod/discord-iconpacks/master/plus/solar/",
            suffix = ""
        ),
        ThemePack(
            id = "solarduotone",
            iconPack = IconPack.SOLAR_DUOTONE,
            load = "https://raw.githubusercontent.com/mudrhiod/discord-iconpacks/master/plus/solar-duotone/",
            suffix = ""
        ),
        ThemePack(
            id = "solarbroken",
            iconPack = IconPack.SOLAR_BROKEN,
            load = "https://raw.githubusercontent.com/mudrhiod/discord-iconpacks/master/plus/solar-broken/",
            suffix = ""
        ),
        ThemePack(
            id = "iconsaxbulk",
            iconPack = IconPack.ICONSAX_BULK,
            load = "https://raw.githubusercontent.com/dora727/doraa-pyoncordstuff/master/Packs/IconsaxBulk/",
            suffix = ""
        ),
        ThemePack(
            id = "rosiecord-iconsax",
            iconPack = IconPack.ICONSAX,
            load = "https://raw.githubusercontent.com/mudrhiod/discord-iconpacks/master/plus/iconsax/",
            suffix = "@2x"
        ),
        ThemePack(
            id = "rosiecord-plumpy",
            iconPack = IconPack.PLUMPY,
            load = "https://raw.githubusercontent.com/Rairof/discord-iconpacks/main/Packs/Plumpy/",
            suffix = ""
        ),
        ThemePack(
            id = "materialtwotone",
            iconPack = IconPack.MATERIAL_TWO_TONE,
            load = "https://raw.githubusercontent.com/dora727/doraa-pyoncordstuff/master/Packs/MaterialTwoTone/",
            suffix = ""
        ),
        ThemePack(
            id = "md3legacy",
            iconPack = IconPack.MD3_LEGACY,
            load = "https://codeberg.org/panbread/iconpackrepo/raw/branch/main/packs/MaterialDesign3Legacy/",
            suffix = ""
        ),
        ThemePack(
            id = "md3",
            iconPack = IconPack.MD3_ROUNDED,
            load = "https://codeberg.org/panbread/iconpackrepo/raw/branch/main/packs/MaterialDesign3/",
            suffix = ""
        ),
    )

    fun forPack(pack: IconPack): ThemePack? = all.firstOrNull { it.iconPack == pack }

    /** Resolve a Discord asset name to local bundle or remote PNG for the given pack. */
    fun url(pack: IconPack?, assetName: String): String? {
        val themePack = pack?.let { forPack(it) } ?: return null
        val file = assetName.removePrefix("icon/").let {
            when (it) {
                "channel_forum" -> "ForumIcon"
                "channel_forum_lock" -> "ForumLockIcon"
                "channel_text_lock" -> "TextLockIcon"
                "channel_voice_lock" -> "VoiceLockIcon"
                "checkmark_small" -> "CheckmarkSmallIcon"
                "double_checkmark" -> "DoubleCheckmarkIcon"
                "person_shield" -> "ShieldUserIcon"
                "server_deafen" -> "HeadphonesSlashIcon"
                "server_mute" -> "MicrophoneSlashIcon"
                else -> it
            }
        }
        if (!file.endsWith("Icon") && !file.contains("Icon")) return null
        val local = "icon_packs/${themePack.id}/$file${themePack.suffix}.png"
        if (me.lampu.lampcord.shared.utils.IconPackBundleManager.isInstalled(pack)) {
            val p = me.lampu.lampcord.shared.utils.getInternalFilePath(local)
            return if (p.startsWith("/")) "file://$p" else "file:///$p"
        }
        return "${themePack.load}$ICON_PATH$file${themePack.suffix}.png"
    }
}

/** The complete set of Discord asset names that ThemesPlus packs ship. */
internal val knownDiscordAssets: Set<String> = setOf(
        "AccessibilityIcon", "AchievementsIcon", "ActivitiesIcon", "AnalyticsIcon", "AnnouncementsIcon", "AnnouncementsLockIcon", "AnnouncementsSpoilerIcon", "AnnouncementsWarningIcon",
        "AppleNeutralIcon", "AppsIcon", "AppsLockIcon", "AppsSpoilerIcon", "AppsWarningIcon", "ArrowAngleLeftUpIcon", "ArrowAngleRightUpIcon", "ArrowLargeDownIcon",
        "ArrowLargeLeftIcon", "ArrowLargeUpIcon", "ArrowsLeftRightIcon", "ArrowSmallDownIcon", "ArrowSmallLeftIcon", "ArrowSmallRightIcon", "ArrowSmallUpIcon", "ArrowsUpDownIcon",
        "AtIcon", "AttachmentIcon", "BackspaceIcon", "BadgeIcon", "BattlenetNeutralIcon", "BeakerIcon", "BellIcon", "BellSlashIcon",
        "BellZIcon", "BicycleIcon", "BillIcon", "BlueskyNeutralIcon", "BlurBackgroundIcon", "BookCheckIcon", "BookmarkIcon", "BookmarkOutlineIcon",
        "BoostGemIcon", "BoostGemOutlineIcon", "BoostGemSlashIcon", "BoostTier1Icon", "BoostTier2Icon", "BoostTier3Icon", "BugIcon", "BurgerIcon",
        "CalendarIcon", "CalendarMinusIcon", "CalendarPlusIcon", "CameraIcon", "CarIcon", "ChannelListIcon", "ChannelListMagnifyingGlassIcon", "ChannelListPlusIcon",
        "ChannelNotificationIcon", "ChannelsFollowedIcon", "ChatArrowRightIcon", "ChatCheckIcon", "ChatDotsIcon", "ChatIcon", "ChatMarkUnreadIcon", "ChatPlusIcon",
        "ChatShieldIcon", "ChatSmileIcon", "ChatWarningIcon", "ChatXIcon", "CheckmarkLargeBoldIcon", "CheckmarkLargeIcon", "CheckmarkSmallBoldIcon", "CheckmarkSmallIcon",
        "ChevronLargeDownIcon", "ChevronLargeLeftIcon", "ChevronLargeRightIcon", "ChevronLargeUpIcon", "ChevronSmallDownIcon", "ChevronSmallLeftIcon", "ChevronSmallRightIcon", "ChevronSmallUpIcon",
        "CircleCheckIcon", "CircleErrorIcon", "CircleInformationIcon", "CircleMinusIcon", "CirclePlayIcon", "CirclePlusIcon", "CircleQuestionIcon", "CircleXIcon",
        "ClipboardCheckIcon", "ClipboardListIcon", "ClipsIcon", "ClockIcon", "ClockWarningIcon", "ClockXIcon", "ClosedCaptionsIcon", "ClosedCaptionsOutlineIcon",
        "CloudDownloadIcon", "CloudIcon", "ClydeIcon", "CompassIcon", "ConnectionFineIcon", "ConnectionUnknownIcon", "CopyIcon", "CreditCardIcon",
        "CrownIcon", "DenyIcon", "DiceIcon", "DoorExitIcon", "DoubleCheckmarkIcon", "DoubleChevronSmallRightIcon", "DownloadIcon", "DragIcon",
        "EducationIcon", "EmbedIcon", "EmojiAngryFaceWithHornsIcon", "EmojiColdFaceIcon", "EmojiCowboyHatFaceIcon", "EmojiCryingFaceIcon", "EmojiDisguisedFaceIcon", "EmojiFaceVomitingIcon",
        "EmojiFaceWithMonocleIcon", "EmojiFaceWithSpiralEyesIcon", "EmojiFrowningFaceIcon", "EmojiMeltingFaceIcon", "EmojiMoneyMouthFaceIcon", "EmojiNerdFaceIcon", "EmojiPartyingFaceIcon", "EmojiRollingOnTheFloorLaughingIcon",
        "EmojiSalutingFaceIcon", "EmojiSkullIcon", "EmojiSlightlySmilingFaceIcon", "EmojiSmilingFaceWithHeartsIcon", "EmojiSmilingFaceWithHornsIcon", "EmojiSmilingFaceWithSunglassesIcon", "EmojiSquintingFaceWithTongueIcon", "EmojiUpsideDownFaceIcon",
        "EmojiWoozyFaceIcon", "EmojiZanyFaceIcon", "EnvelopeIcon", "EpicGamesNeutralIcon", "ExperimentalCheckpointIcon", "ExperimentalCommonIcon", "ExperimentalDirectSelectIcon", "ExperimentalEpicIcon",
        "ExperimentalGameControllerLinkIcon", "ExperimentalLfgIcon", "ExperimentalLfgLockIcon", "ExperimentalMythicIcon", "ExperimentalRareIcon", "ExperimentalWebBadgeIcon", "ExperimentalWebIcon", "EyeDropperIcon",
        "EyeIcon", "EyeSlashIcon", "FacebookNeutralIcon", "FandomNeutralIcon", "FileIcon", "FileUpIcon", "FileWarningIcon", "FiltersHorizontalIcon",
        "FireIcon", "FlagIcon", "FlashIcon", "FolderIcon", "FolderPlusIcon", "FoodIcon", "ForumIcon", "ForumLockIcon",
        "ForumSpoilerIcon", "ForumWarningIcon", "FriendsIcon", "FullscreenEnterIcon", "GameControllerIcon", "GifIcon", "GiftIcon", "GlobeEarthIcon",
        "GoogleNeutralIcon", "GooglePlayNeutralIcon", "GridSquareIcon", "GroupArrowDownIcon", "GroupIcon", "GroupPlusIcon", "HammerIcon", "HandRequestDenyIcon",
        "HandRequestSpeakIcon", "HandRequestSpeakListIcon", "HashmarkIcon", "HeadphonesDenyIcon", "HeadphonesIcon", "HeadphonesSlashIcon", "HeartIcon", "HeartOutlineIcon",
        "HomeIcon", "HourglassIcon", "HubIcon", "IdCardIcon", "IdIcon", "ImageFileIcon", "ImageIcon", "ImageLockIcon",
        "ImagePlusIcon", "ImagesIcon", "ImageSparkleIcon", "ImageTextIcon", "ImageWarningIcon", "InboxIcon", "InstagramNeutralIcon", "InventoryIcon",
        "ItchNeutralIcon", "KeyboardIcon", "KeyIcon", "LanguageIcon", "LaptopPhoneIcon", "LettersIcon", "LightbulbIcon", "LinkExternalMediumIcon",
        "LinkExternalSmallIcon", "LinkIcon", "LinkPlusIcon", "ListBulletsIcon", "ListNumberedIcon", "ListViewIcon", "LocationIcon", "LockIcon",
        "LockUnlockedIcon", "MagicDoorIcon", "MagicWandIcon", "MagnifyingGlassIcon", "MaximizeIcon", "MedalIcon", "MenuIcon", "MicrophoneArrowRightIcon",
        "MicrophoneDenyIcon", "MicrophoneIcon", "MicrophoneSlashIcon", "MinecraftNeutralIcon", "MobilePhoneDenyIcon", "MobilePhoneIcon", "MobilePhoneSettingsIcon", "MobilePhoneShareIcon",
        "MobilePhoneXIcon", "ModerationIcon", "MoreHorizontalIcon", "MoreVerticalIcon", "MusicIcon", "MusicSlashIcon", "NatureIcon", "NewUserIcon",
        "NintendoSwitchNeutralIcon", "NitroWheelIcon", "ObjectIcon", "OrbsIcon", "PaintbrushThinIcon", "PaintPaletteIcon", "PaperIcon", "PaperPlusIcon",
        "PauseIcon", "PawPrintIcon", "PencilIcon", "PencilSparkleIcon", "PhoneCallIcon", "PhoneHangUpIcon", "PhoneIcon", "PiggyBankIcon",
        "PinIcon", "PinUprightSlashIcon", "PlayIcon", "PlaystationNeutralIcon", "PlusLargeIcon", "PlusMediumIcon", "PlusSmallIcon", "PollsIcon",
        "PuzzlePieceIcon", "QrCodeIcon", "QuestsIcon", "QuoteIcon", "ReactionIcon", "RecordPlayerIcon", "RedditNeutralIcon", "RedoIcon",
        "RefreshIcon", "RetryIcon", "RibbonIcon", "RiotGamesNeutralIcon", "RobloxNeutralIcon", "RobotIcon", "SaveIcon", "ScienceIcon",
        "ScreenArrowIcon", "ScreenIcon", "ScreenStreamIcon", "ScreenXIcon", "SendMessageIcon", "ServerGridIcon", "ServerIcon", "SettingsIcon",
        "ShareIcon", "ShieldIcon", "ShieldLockIcon", "ShieldUserIcon", "ShopIcon", "SignPostIcon", "SlashBoxIcon", "SlashIcon",
        "SoundboardIcon", "SoundboardSlashIcon", "SparklesIcon", "SpeedometerIcon", "SpoilerIcon", "SpotifyNeutralIcon", "StaffBadgeIcon", "StageIcon",
        "StageLockIcon", "StageModeratorIcon", "StampIcon", "StampXIcon", "StarIcon", "StarOutlineIcon", "SteamNeutralIcon", "StickerIcon",
        "StickerPlusIcon", "StopIcon", "SubscriptionIcon", "SuperReactionIcon", "TagIcon", "TagsIcon", "TeacupIcon", "TextControllerIcon",
        "TextIcon", "TextLockIcon", "TextSpoilerIcon", "TextWarningIcon", "ThemeDarkIcon", "ThemeGrayIcon", "ThemeLightIcon", "ThemeMidnightIcon",
        "ThreadIcon", "ThreadLockIcon", "ThreadMinusIcon", "ThreadPlusIcon", "ThumbsDownIcon", "ThumbsUpIcon", "TicketIcon", "TiktokNeutralIcon",
        "TimerIcon", "TopicsIcon", "TrainIcon", "TranscriptOutlineIcon", "TrashIcon", "TreehouseIcon", "TrophyIcon", "TvIcon",
        "TwitchNeutralIcon", "TwitterNeutralIcon", "UndoIcon", "UnknownGameIcon", "UnsendIcon", "UploadIcon", "UserCheckIcon", "UserCircleIcon",
        "UserClockIcon", "UserIcon", "UserMinusIcon", "UserPlatformIcon", "UserPlusIcon", "UserSquareIcon", "VideoDenyIcon", "VideoIcon",
        "VideoSelfieIcon", "VideoSlashIcon", "VoiceLockIcon", "VoiceLowIcon", "VoiceNormalIcon", "VoiceNormalSpoilerIcon", "VoiceWarningIcon", "VoiceXIcon",
        "VrHeadsetIcon", "WalletIcon", "WarningIcon", "WaveformIcon", "WaveformSlashIcon", "WebhookIcon", "WebhookPlusIcon", "WidgetsIcon",
        "WindowLaunchIcon", "WindowTopIcon", "WrenchIcon", "XboxNeutralIcon", "XLargeBoldIcon", "XLargeIcon", "XNeutralIcon", "XSmallBoldIcon",
        "XSmallIcon", "YoutubeNeutralIcon",
)

/**
 * Material icon names that do not map 1:1 onto a Discord asset, so packs render
 * the semantically closest glyph instead of falling back to the vector.
 */
private val discordAssetOverrides: Map<String, String> = mapOf(
    "AccountCircle" to "UserCircleIcon",
    "Person" to "UserIcon",
    "User" to "UserIcon",
    "Group" to "GroupIcon",
    "Groups" to "GroupIcon",
    "People" to "GroupIcon",
    "PersonAdd" to "UserPlusIcon",
    "PersonRemove" to "UserMinusIcon",
    "Block" to "DenyIcon",
    "Security" to "ShieldIcon",
    "Shield" to "ShieldIcon",
    "VerifiedUser" to "ShieldUserIcon",
    "Link" to "LinkIcon",
    "LinkOff" to "LinkIcon",
    "Tv" to "TvIcon",
    "Palette" to "PaintPaletteIcon",
    "PaintPalette" to "PaintPaletteIcon",
    "FormatPaint" to "PaintbrushThinIcon",
    "Brush" to "PaintbrushThinIcon",
    "AutoAwesome" to "SparklesIcon",
    "Sparkles" to "SparklesIcon",
    "MagicWand" to "MagicWandIcon",
    "Accessibility" to "AccessibilityIcon",
    "Translate" to "LanguageIcon",
    "Mic" to "MicrophoneIcon",
    "MicNone" to "MicrophoneIcon",
    "MicOff" to "MicrophoneSlashIcon",
    "Headphones" to "HeadphonesIcon",
    "Headset" to "HeadphonesIcon",
    "Hearing" to "HeadphonesIcon",
    "Forum" to "ForumIcon",
    "Chat" to "ChatIcon",
    "ChatBubble" to "ChatIcon",
    "ChatBubbleOutline" to "ChatIcon",
    "Message" to "ChatIcon",
    "Comment" to "ChatIcon",
    "Notifications" to "BellIcon",
    "NotificationsNone" to "BellIcon",
    "NotificationsActive" to "BellIcon",
    "NotificationsOff" to "BellSlashIcon",
    "Tune" to "FiltersHorizontalIcon",
    "FiltersHorizontal" to "FiltersHorizontalIcon",
    "FilterList" to "FiltersHorizontalIcon",
    "Refresh" to "RefreshIcon",
    "Sync" to "RefreshIcon",
    "Autorenew" to "RefreshIcon",
    "Info" to "CircleInformationIcon",
    "InfoOutline" to "CircleInformationIcon",
    "Help" to "CircleQuestionIcon",
    "HelpOutline" to "CircleQuestionIcon",
    "Warning" to "WarningIcon",
    "WarningAmber" to "WarningIcon",
    "Error" to "CircleErrorIcon",
    "ErrorOutline" to "CircleErrorIcon",
    "CheckCircle" to "CircleCheckIcon",
    "Cancel" to "CircleXIcon",
    "Logout" to "DoorExitIcon",
    "ExitToApp" to "DoorExitIcon",
    "Login" to "DoorExitIcon",
    "Search" to "MagnifyingGlassIcon",
    "Image" to "ImageIcon",
    "ImageFile" to "ImageFileIcon",
    "Photo" to "ImageIcon",
    "Wallpaper" to "ImageIcon",
    "Folder" to "FolderIcon",
    "FolderOpen" to "FolderIcon",
    "Edit" to "PencilIcon",
    "Create" to "PencilIcon",
    "AddReaction" to "ReactionIcon",
    "EmojiEmotions" to "EmojiSlightlySmilingFaceIcon",
    "SentimentSatisfied" to "EmojiSlightlySmilingFaceIcon",
    "Mood" to "EmojiSlightlySmilingFaceIcon",
    "Add" to "PlusLargeIcon",
    "AddCircle" to "CirclePlusIcon",
    "AddCircleOutline" to "CirclePlusIcon",
    "Remove" to "CircleMinusIcon",
    "RemoveCircle" to "CircleMinusIcon",
    "Delete" to "TrashIcon",
    "DeleteOutline" to "TrashIcon",
    "Close" to "XLargeIcon",
    "CancelPresentation" to "XLargeIcon",
    "Clear" to "XSmallIcon",
    "TextFields" to "LettersIcon",
    "Title" to "LettersIcon",
    "Speed" to "SpeedometerIcon",
    "PlayArrow" to "PlayIcon",
    "Play" to "PlayIcon",
    "Pause" to "PauseIcon",
    "LightMode" to "ThemeLightIcon",
    "DarkMode" to "ThemeDarkIcon",
    "Brightness" to "ThemeGrayIcon",
    "Home" to "HomeIcon",
    "History" to "ClockIcon",
    "AccessTime" to "ClockIcon",
    "Schedule" to "ClockIcon",
    "CalendarToday" to "CalendarIcon",
    "Favorite" to "HeartIcon",
    "FavoriteBorder" to "HeartOutlineIcon",
    "Fastfood" to "FoodIcon",
    "Restaurant" to "FoodIcon",
    "Devices" to "LaptopPhoneIcon",
    "PhoneAndroid" to "MobilePhoneIcon",
    "Smartphone" to "MobilePhoneIcon",
    "Tablet" to "MobilePhoneIcon",
    "Computer" to "ScreenIcon",
    "ContentCopy" to "CopyIcon",
    "FileCopy" to "CopyIcon",
    "Download" to "DownloadIcon",
    "Upload" to "UploadIcon",
    "OpenInNew" to "LinkExternalSmallIcon",
    "Launch" to "LinkExternalSmallIcon",
    "PushPin" to "PinIcon",
    "Pin" to "PinIcon",
    "VolumeOff" to "HeadphonesSlashIcon",
    "VolumeMute" to "HeadphonesSlashIcon",
    "MoreVert" to "MoreVerticalIcon",
    "MoreHoriz" to "MoreHorizontalIcon",
    "Check" to "CheckmarkSmallIcon",
    "Done" to "CheckmarkSmallIcon",
    "DoneAll" to "DoubleCheckmarkIcon",
    "Send" to "SendMessageIcon",
    "Settings" to "SettingsIcon",
    "Keyboard" to "KeyboardIcon",
    "Backspace" to "BackspaceIcon",
    "Gif" to "GifIcon",
    "GifBox" to "GifIcon",
    "Sticker" to "StickerIcon",
    "StickyNote2" to "StickerIcon",
    "Camera" to "CameraIcon",
    "Videocam" to "VideoIcon",
    "Call" to "PhoneIcon",
    "Phone" to "PhoneIcon",
    "Star" to "StarIcon",
    "StarBorder" to "StarOutlineIcon",
    "QrCode" to "QrCodeIcon",
    "Lock" to "LockIcon",
    "LockOpen" to "LockUnlockedIcon",
    "Visibility" to "EyeIcon",
    "VisibilityOff" to "EyeSlashIcon",
    "Flag" to "FlagIcon",
    "Share" to "ShareIcon",
    "Compass" to "CompassIcon",
    "ManageSearch" to "ChannelListMagnifyingGlassIcon",
    "Explore" to "CompassIcon",
    "Music" to "MusicIcon",
    "Audiotrack" to "MusicIcon",
    "Gift" to "GiftIcon",
    "Menu" to "MenuIcon",
    "Apps" to "AppsIcon",
    "GridView" to "GridSquareIcon",
    "List" to "ListBulletsIcon",
    "Tag" to "TagIcon",
    "DragHandle" to "DragIcon",
    "ArrowBack" to "ArrowLargeLeftIcon",
    "ArrowForward" to "ArrowSmallRightIcon",
    "ArrowUpward" to "ArrowLargeUpIcon",
    "ArrowDownward" to "ArrowLargeDownIcon",
    "North" to "ArrowLargeUpIcon",
    "South" to "ArrowLargeDownIcon",
    "ChevronRight" to "ChevronSmallRightIcon",
    "ChevronLeft" to "ChevronSmallLeftIcon",
    "ChevronDown" to "ChevronSmallDownIcon",
    "ChevronUp" to "ChevronSmallUpIcon",
    "KeyboardArrowRight" to "ChevronSmallRightIcon",
    "KeyboardArrowLeft" to "ChevronSmallLeftIcon",
    "KeyboardArrowDown" to "ChevronSmallDownIcon",
    "KeyboardArrowUp" to "ChevronSmallUpIcon",
    "ExpandMore" to "ChevronLargeDownIcon",
    "ExpandLess" to "ChevronLargeUpIcon",
    "ArrowDropDown" to "ChevronSmallDownIcon",
    "ArrowDropUp" to "ChevronSmallUpIcon",
    "FirstPage" to "ChevronSmallLeftIcon",
    "LastPage" to "ChevronSmallRightIcon",
    "Attachment" to "AttachmentIcon",
    "AttachFile" to "AttachmentIcon",
    "Poll" to "PollsIcon",
    "Bolt" to "FlashIcon",
    "Flash" to "FlashIcon",
    "Store" to "ShopIcon",
    "ShoppingBag" to "ShopIcon",
    "LocalOffer" to "TagIcon",
    "Sell" to "TagIcon",
    "Badge" to "BadgeIcon",
    "Card" to "IdCardIcon",
    "CreditCard" to "CreditCardIcon",
    "School" to "EducationIcon",
    "Book" to "BookCheckIcon",
    "MenuBook" to "BookCheckIcon",
    "Extension" to "PuzzlePieceIcon",
    "Puzzle" to "PuzzlePieceIcon",
    "Build" to "WrenchIcon",
    "Handyman" to "HammerIcon",
    "BugReport" to "BugIcon",
    "Science" to "ScienceIcon",
    "Hourglass" to "HourglassIcon",
    "Timer" to "TimerIcon",
    "Alarm" to "TimerIcon",
    "Sensors" to "WaveformIcon",
    "GraphicEq" to "WaveformIcon",
    "ScreenShare" to "ScreenStreamIcon",
    "Cast" to "ScreenIcon",
    "DesktopWindows" to "ScreenIcon",
    "Fullscreen" to "MaximizeIcon",
    "LocationOn" to "LocationIcon",
    "Place" to "LocationIcon",
    "Public" to "GlobeEarthIcon",
    "Language" to "LanguageIcon",
    "Mail" to "EnvelopeIcon",
    "Email" to "EnvelopeIcon",
    "Inbox" to "InboxIcon",
    "Cloud" to "CloudIcon",
    "CloudDownload" to "CloudDownloadIcon",
    "Bookmark" to "BookmarkIcon",
    "BookmarkBorder" to "BookmarkOutlineIcon",
    "HeadsetMic" to "MicrophoneIcon",
    "Graphic" to "WaveformIcon",
    "RecordVoiceOver" to "MicrophoneIcon",
    "VolumeUp" to "SoundboardIcon",
    "Article" to "PaperIcon",
    "Description" to "PaperIcon",
    "Note" to "PaperIcon",
    "CreateNewFolder" to "FolderPlusIcon",
    "NoteAdd" to "PaperPlusIcon",
    "ArrowRight" to "ArrowSmallRightIcon",
    "ArrowLeft" to "ArrowSmallLeftIcon",
    "ArrowUp" to "ArrowSmallUpIcon",
    "ArrowDown" to "ArrowSmallDownIcon",
    "SwapVert" to "ArrowsUpDownIcon",
    "SwapHoriz" to "ArrowsLeftRightIcon",
    "Undo" to "UndoIcon",
    "Redo" to "RedoIcon",
    "Save" to "SaveIcon",
    "Print" to "PaperIcon",
    "AccountBox" to "IdCardIcon",
    "Face" to "EmojiSlightlySmilingFaceIcon",
    "WavingHand" to "WaveformIcon",
    "Rocket" to "BoostGemIcon",
    "RocketLaunch" to "BoostGemIcon",
    "Diamond" to "OrbsIcon",
    "EmojiEvents" to "TrophyIcon",
    "MilitaryTech" to "MedalIcon",
    "Work" to "InventoryIcon",
    "BusinessCenter" to "InventoryIcon",
    "SupportAgent" to "StaffBadgeIcon",
    "SupervisorAccount" to "ModerationIcon",
    "Gavel" to "ModerationIcon",
    "ContentCut" to "SlashIcon",
    "Palette2" to "PaintPaletteIcon",
    "Texture" to "PaintbrushThinIcon",
    "Rectangle" to "ImageIcon",
    "BottomAppBar" to "MobilePhoneSettingsIcon",
    "Dashboard" to "ServerGridIcon",
    "ViewModule" to "ServerGridIcon",
    "Dns" to "ServerIcon",
    "Storage" to "ServerIcon",
    "RssFeed" to "AnnouncementsIcon",
    "Campaign" to "AnnouncementsIcon",
    "Announcement" to "AnnouncementsIcon",
    "Newspaper" to "AnnouncementsIcon",
    "Assignment" to "ClipboardListIcon",
    "FactCheck" to "ClipboardCheckIcon",
    "TaskAlt" to "CircleCheckIcon",
    "Rule" to "BookCheckIcon",
    "GppGood" to "ShieldLockIcon",
    "Verified" to "StaffBadgeIcon",
    "Diversity3" to "GroupIcon",
    "SportsEsports" to "GameControllerIcon",
    "HeadsetOff" to "HeadphonesDenyIcon",
    "NoAccounts" to "UserMinusIcon",
    "PersonOff" to "UserMinusIcon",
    "HideSource" to "EyeSlashIcon",
    "KeyboardVoice" to "MicrophoneIcon",
    "SwitchAccount" to "UserPlatformIcon",
    "AlternateEmail" to "AtIcon",
    "Case" to "LettersIcon",
)

/**
 * Maps a bundled [ImageVector]'s name onto a Discord asset name so ThemesPlus
 * packs can replace it. Returns null when there is no sensible match.
 */
fun discordAssetName(vectorName: String): String? {
    val base = vectorName.substringAfterLast('.')
    discordAssetOverrides[base]?.let { if (it in knownDiscordAssets) return it }
    if (base in knownDiscordAssets) return base
    val candidate = when {
        base.endsWith("Icon") -> base
        else -> base + "Icon"
    }
    return candidate.takeIf { it in knownDiscordAssets }
}

/**
 * Material Symbols glyphs carry more optical padding than the Discord/pack art,
 * so channel icons are nudged up when a Material icon set is selected.
 */
@Composable
fun packIconSize(base: Dp, materialExtra: Dp = 2.dp): Dp = when (LocalIconPack.current) {
    IconPack.MATERIAL, IconPack.MD3_LEGACY, IconPack.MD3_ROUNDED -> base + materialExtra
    else -> base
}

/** Resolves the current pack's PNG URL for a Discord icon asset name. */
val LocalPackIconUrl = staticCompositionLocalOf<(String) -> String?> { { null } }

/**
 * Renders a Discord-named icon from the selected ThemesPlus pack, falling back
 * to the bundled vector when the pack has no asset for it.
 */
@Composable
fun PackIcon(
    assetName: String,
    fallback: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = Dp.Unspecified,
) {
    val url = LocalPackIconUrl.current(assetName)
    var failed by remember(url) { mutableStateOf(false) }
    val sized = if (size != Dp.Unspecified) modifier.size(size) else modifier
    if (url != null && !failed) {
        AsyncImage(
            model = url,
            contentDescription = contentDescription,
            modifier = sized,
            colorFilter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint),
            onError = { failed = true }
        )
    } else {
        MaterialIcon(
            imageVector = fallback,
            contentDescription = contentDescription,
            tint = tint,
            modifier = sized
        )
    }
}

/**
 * Pack-aware variant that works out the Discord asset name from the vector it
 * was given, so any bundled icon can be replaced by the selected pack.
 */
@Composable
fun PackIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    PackIcon(
        assetName = discordAssetName(imageVector.name) ?: "",
        fallback = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier,
    )
}

/**
 * Drop-in replacement for `androidx.compose.material3.Icon` that routes every
 * vector icon through the selected ThemesPlus pack when it has a matching asset.
 */
@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    PackIcon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier,
    )
}
