package me.lampu.lampcord.shared.utils

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import me.lampu.lampcord.shared.settings.FontOption

expect fun loadFont(
    path: String,
    weight: FontWeight = FontWeight.Normal,
    style: FontStyle = FontStyle.Normal
): Font

fun appFontFamily(option: FontOption, customFontPath: String): FontFamily = when (option) {
    FontOption.SYSTEM -> FontFamily.Default
    FontOption.GG_SANS -> bundledFont("ggsans", "ttf")
        .takeIf { it != FontFamily.Default } ?: bundledFont("gg_sans", "ttf")
    FontOption.GOOGLE_SANS_FLEX -> bundledVariableFont("GoogleSansFlex")
        .takeIf { it != FontFamily.Default } ?: bundledFont("GoogleSansFlex", "ttf")
    FontOption.CUSTOM -> if (customFontPath.isNotEmpty()) {
        runCatching { FontFamily(loadFont(customFontPath)) }.getOrDefault(FontFamily.Default)
    } else {
        FontFamily.Default
    }
}

fun importCustomFont(displayName: String, bytes: ByteArray): String {
    val extension = displayName.substringAfterLast('.', "").lowercase()
        .takeIf { it in CUSTOM_FONT_EXTENSIONS } ?: "ttf"
    val fileName = "custom_font.$extension"

    CUSTOM_FONT_EXTENSIONS.forEach { deleteInternalFile("custom_font.$it") }
    writeInternalBytes(fileName, bytes)
    return getInternalFilePath(fileName)
}

fun importCustomEmojiFont(displayName: String, bytes: ByteArray): String {
    val extension = displayName.substringAfterLast('.', "").lowercase()
        .takeIf { it in CUSTOM_FONT_EXTENSIONS } ?: "ttf"
    val fileName = "custom_emoji_font.$extension"

    CUSTOM_FONT_EXTENSIONS.forEach { deleteInternalFile("custom_emoji_font.$it") }
    writeInternalBytes(fileName, bytes)
    return getInternalFilePath(fileName)
}

fun customEmojiFontFamily(path: String): FontFamily? {
    if (path.isBlank()) return null
    return runCatching { FontFamily(loadFont(path)) }.getOrNull()
}

private val CUSTOM_FONT_EXTENSIONS = setOf("ttf", "otf", "ttc", "woff", "woff2")

private fun bundledFont(prefix: String, extension: String): FontFamily {
    val fonts = listOf(
        "Regular" to FontWeight.Normal,
        "Medium" to FontWeight.Medium,
        "SemiBold" to FontWeight.SemiBold,
        "Bold" to FontWeight.Bold
    ).mapNotNull { (name, weight) ->
        runCatching { loadFont("font/$prefix-$name.$extension", weight) }.getOrNull()
    }
    return if (fonts.isEmpty()) FontFamily.Default else FontFamily(fonts)
}

private fun bundledVariableFont(name: String): FontFamily {
    val candidates = listOf(
        "font/$name.ttf",
        "font/$name.otf",
        "font/$name-Regular.ttf",
        "font/$name-Regular.otf",
    )
    val font = candidates.firstNotNullOfOrNull { path ->
        runCatching { loadFont(path) }.getOrNull()
    }
    return if (font != null) FontFamily(font) else FontFamily.Default
}
