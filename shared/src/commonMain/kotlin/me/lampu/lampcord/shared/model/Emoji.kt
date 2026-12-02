package me.lampu.lampcord.shared.model

import kotlinx.serialization.Serializable
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.EmojiIndex

@Serializable
data class Emoji(
    val id: String? = null,
    val name: String? = null,
    val roles: List<String>? = null,
    val user: User? = null,
    val require_colons: Boolean? = null,
    val managed: Boolean? = null,
    val animated: Boolean? = null,
    val available: Boolean? = null,
    val url: String? = null,
    val guild_id: String? = null
)

private fun snapEmojiSize(size: Int): Int {
    val clamped = size.coerceIn(16, 4096)
    var snapped = 16
    while (snapped < clamped) snapped = snapped shl 1
    return snapped
}

fun customEmojiCdnUrl(id: String, animated: Boolean, size: Int = 64): String {
    val ext = if (animated) "gif" else "webp"
    return "https://cdn.discordapp.com/emojis/$id.$ext?size=${snapEmojiSize(size)}&quality=lossless"
}

fun isUnicodeEmoji(str: String): Boolean {
    if (str.isEmpty()) return false
    if (EmojiIndex.getNamesForChar(str) != null) return true
    for (i in str.indices) {
        val char = str[i]
        if (char.code > 127 || char.code == 0x20E3 || char.code == 0xFE0F) return true
    }
    return false
}

fun Emoji.getDisplayUrl(): String? {
    if (!url.isNullOrBlank()) return url
    if (id != null) {
        return customEmojiCdnUrl(id, animated == true && !Settings.shared.reduceMotion)
    }
    val nameStr = name ?: return null
    val unicode = EmojiIndex.getCharForName(nameStr) ?: nameStr
    if (isUnicodeEmoji(unicode)) {
        return unicode.toUnicodeEmojiUrl().ifEmpty { null }
    }
    return null
}

internal const val TWEMOJI_CDN_BASE_URL = "https://cdn.jsdelivr.net/gh/jdecked/twemoji@v17.0.3/assets/72x72"
internal const val NOTO_3D_CDN_BASE_URL = "https://cdn.jsdelivr.net/gh/googlefonts/noto-emoji@main/3D/png/72"

fun String.toUnicodeEmojiUrl(pack: me.lampu.lampcord.shared.settings.EmojiPack = me.lampu.lampcord.shared.settings.Settings.shared.emojiPack): String {
    if (pack == me.lampu.lampcord.shared.settings.EmojiPack.SYSTEM) return ""
    val twemojiCodepoints = mutableListOf<String>()
    val rawCodepoints = mutableListOf<String>()
    val hasJoiner = contains('\u200D')
    var i = 0
    while (i < length) {
        val c1 = this[i]
        if (c1.isHighSurrogate() && i + 1 < length) {
            val c2 = this[i + 1]
            if (c2.isLowSurrogate()) {
                val codepoint = (c1.code - 0xD800 shl 10) + (c2.code - 0xDC00) + 0x10000
                val hex = codepoint.toString(16).lowercase()
                rawCodepoints.add(hex)
                twemojiCodepoints.add(hex)
                i += 2
                continue
            }
        }
        val hex = c1.code.toString(16).lowercase()
        rawCodepoints.add(hex)
        if (c1.code != 0xFE0F || hasJoiner) {
            twemojiCodepoints.add(hex)
        }
        i++
    }
    if (twemojiCodepoints.isEmpty()) return ""
    val twemojiStr = twemojiCodepoints.joinToString("-").replace(
        "1f441-fe0f-200d-1f5e8-fe0f",
        "1f441-200d-1f5e8"
    )
    val notoStr = rawCodepoints.joinToString("_")
    return when (pack) {
        me.lampu.lampcord.shared.settings.EmojiPack.SYSTEM -> ""
        me.lampu.lampcord.shared.settings.EmojiPack.TWEMOJI -> {
            if (me.lampu.lampcord.shared.utils.EmojiBundleManager.isInstalled(me.lampu.lampcord.shared.settings.EmojiPack.TWEMOJI)) {
                val p = me.lampu.lampcord.shared.utils.getInternalFilePath("emoji_packs/twemoji/$twemojiStr.png")
                if (p.startsWith("/")) "file://$p" else "file:///$p"
            } else "$TWEMOJI_CDN_BASE_URL/$twemojiStr.png"
        }
        me.lampu.lampcord.shared.settings.EmojiPack.NOTO_3D -> {
            val name = "emoji_u${twemojiStr.replace("-", "_")}.png"
            if (me.lampu.lampcord.shared.utils.EmojiBundleManager.isInstalled(me.lampu.lampcord.shared.settings.EmojiPack.NOTO_3D)) {
                val p = me.lampu.lampcord.shared.utils.getInternalFilePath("emoji_packs/noto_3d/$name")
                if (p.startsWith("/")) "file://$p" else "file:///$p"
            } else "$NOTO_3D_CDN_BASE_URL/$name"
        }
        me.lampu.lampcord.shared.settings.EmojiPack.CUSTOM -> ""
    }
}

@Deprecated("Use toUnicodeEmojiUrl", ReplaceWith("toUnicodeEmojiUrl()"))
fun String.toTwemojiUrl(): String = toUnicodeEmojiUrl()
