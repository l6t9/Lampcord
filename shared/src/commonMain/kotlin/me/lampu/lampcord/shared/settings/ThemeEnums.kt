package me.lampu.lampcord.shared.settings

enum class ThemeMode {
    LIGHT,
    DARK,
    AUTO,
}

enum class DiscordThemeVariant {
    LIGHT,
    ASH,
    DARK,
    ONYX,
}

enum class ThemePaletteStyle {
    TONAL_SPOT,
    VIBRANT,
    EXPRESSIVE,
    RAINBOW,
    FRUIT_SALAD,
    CONTENT,
    MONOCHROME,
    NEUTRAL,
}

enum class IconPack {
    MATERIAL,
    DISCORD,
    SOLAR,
    SOLAR_DUOTONE,
    SOLAR_BROKEN,
    ICONSAX,
    ICONSAX_BULK,
    PLUMPY,
    MATERIAL_TWO_TONE,
    MD3_LEGACY,
    MD3_ROUNDED,
}

enum class FontOption {
    SYSTEM,
    INTER,
    MAPLE_MONO,
    CUSTOM,
}

enum class EmojiPack(val label: String) {
    SYSTEM("System"),
    TWEMOJI("Twemoji"),
    NOTO_COLOR("Noto Color"),
    BLOBMOJI("Blobmoji"),
}

enum class TapTapAction {
    REPLY_OR_EDIT,
    EMOJI_PICKER,
    DELETE_MESSAGE,
    DISABLED
}

enum class ChatGestures {
    SWIPE_TO_MEMBERS,
    SWIPE_TO_REPLY,
}

enum class StickerAnimation {
    ALWAYS,
    ON_HOVER,
    NEVER,
}


enum class PanelType {
    OVERLAPPING
}

enum class TransparencyMode {
    NONE,
    CHAT,
    CHAT_SETTINGS,
    FULL
}
