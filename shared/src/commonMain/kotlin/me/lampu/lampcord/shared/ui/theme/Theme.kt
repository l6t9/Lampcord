package me.lampu.lampcord.shared.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.ktx.animateColorScheme
import com.materialkolor.ktx.toColor
import com.materialkolor.ktx.toHct
import com.materialkolor.toColorScheme
import me.lampu.lampcord.shared.settings.ThemePaletteStyle
import me.lampu.lampcord.shared.settings.FontOption
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.state.ThemeStore
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LampcordTheme(
    seedColor: Color? = null,
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    useDynamicColor: Boolean = true,
    paletteStyle: ThemePaletteStyle = Settings.shared.themePaletteStyle,
    useMaterialYou: Boolean = Settings.shared.materialYou,
    themeVariant: me.lampu.lampcord.shared.settings.DiscordThemeVariant = Settings.shared.discordThemeVariant,
    appFont: FontOption = Settings.shared.appFont,
    fontScale: Float = Settings.shared.fontScale,
    customFontPath: String = Settings.shared.customFontPath,
    themeStore: ThemeStore = koinInject(),
    content: @Composable () -> Unit
) {
    val dynamicSeed = rememberDynamicSeedColor()
    val finalSeedColor = remember(seedColor, dynamicSeed, useMaterialYou) {
        when {
            useMaterialYou && dynamicSeed != null -> dynamicSeed
            seedColor != null -> seedColor
            else -> RequiemColors.Brand
        }
    }

    val materialPaletteStyle = when (paletteStyle) {
        ThemePaletteStyle.TONAL_SPOT -> PaletteStyle.TonalSpot
        ThemePaletteStyle.VIBRANT -> PaletteStyle.Vibrant
        ThemePaletteStyle.EXPRESSIVE -> PaletteStyle.Expressive
        ThemePaletteStyle.RAINBOW -> PaletteStyle.Rainbow
        ThemePaletteStyle.FRUIT_SALAD -> PaletteStyle.FruitSalad
        ThemePaletteStyle.CONTENT -> PaletteStyle.Content
        ThemePaletteStyle.MONOCHROME -> PaletteStyle.Monochrome
        ThemePaletteStyle.NEUTRAL -> PaletteStyle.Neutral
    }

    val baseColorScheme = rememberPlatformColorScheme(
        seedColor = finalSeedColor,
        isDark = useDarkTheme,
        paletteStyle = materialPaletteStyle,
        useMaterialYou = useMaterialYou
    )

    val variantScheme = remember(baseColorScheme, themeVariant) {
        baseColorScheme.themeVariant(themeVariant)
    }

    val colorScheme = remember(variantScheme, pureBlack, useDarkTheme, themeStore.activeThemes, Settings.shared.transparencyMode) {
        var scheme = if (useDarkTheme && pureBlack) {
            variantScheme.pureBlack()
        } else {
            variantScheme
        }

        if (themeStore.activeThemes.isNotEmpty()) {
            scheme = scheme.copy(
                primary = themeStore.resolveColor("primary", scheme) ?: scheme.primary,
                onPrimary = themeStore.resolveColor("onPrimary", scheme) ?: scheme.onPrimary,
                primaryContainer = themeStore.resolveColor("primaryContainer", scheme) ?: scheme.primaryContainer,
                onPrimaryContainer = themeStore.resolveColor("onPrimaryContainer", scheme) ?: scheme.onPrimaryContainer,
                secondary = themeStore.resolveColor("secondary", scheme) ?: scheme.secondary,
                onSecondary = themeStore.resolveColor("onSecondary", scheme) ?: scheme.onSecondary,
                secondaryContainer = themeStore.resolveColor("secondaryContainer", scheme) ?: scheme.secondaryContainer,
                onSecondaryContainer = themeStore.resolveColor("onSecondaryContainer", scheme) ?: scheme.onSecondaryContainer,
                tertiary = themeStore.resolveColor("tertiary", scheme) ?: scheme.tertiary,
                onTertiary = themeStore.resolveColor("onTertiary", scheme) ?: scheme.onTertiary,
                tertiaryContainer = themeStore.resolveColor("tertiaryContainer", scheme) ?: scheme.tertiaryContainer,
                onTertiaryContainer = themeStore.resolveColor("onTertiaryContainer", scheme) ?: scheme.onTertiaryContainer,
                error = themeStore.resolveColor("error", scheme) ?: scheme.error,
                onError = themeStore.resolveColor("onError", scheme) ?: scheme.onError,
                errorContainer = themeStore.resolveColor("errorContainer", scheme) ?: scheme.errorContainer,
                onErrorContainer = themeStore.resolveColor("onErrorContainer", scheme) ?: scheme.onErrorContainer,
                background = themeStore.resolveColor("background", scheme) ?: scheme.background,
                onBackground = themeStore.resolveColor("onBackground", scheme) ?: scheme.onBackground,
                surface = themeStore.resolveColor("surface", scheme) ?: scheme.surface,
                onSurface = themeStore.resolveColor("onSurface", scheme) ?: scheme.onSurface,
                surfaceVariant = themeStore.resolveColor("surfaceVariant", scheme) ?: scheme.surfaceVariant,
                onSurfaceVariant = themeStore.resolveColor("onSurfaceVariant", scheme) ?: scheme.onSurfaceVariant,
                outline = themeStore.resolveColor("outline", scheme) ?: scheme.outline,
                outlineVariant = themeStore.resolveColor("outlineVariant", scheme) ?: scheme.outlineVariant,
                scrim = themeStore.resolveColor("scrim", scheme) ?: scheme.scrim,
                inverseSurface = themeStore.resolveColor("inverseSurface", scheme) ?: scheme.inverseSurface,
                inverseOnSurface = themeStore.resolveColor("inverseOnSurface", scheme) ?: scheme.inverseOnSurface,
                inversePrimary = themeStore.resolveColor("inversePrimary", scheme) ?: scheme.inversePrimary,
                surfaceContainer = themeStore.resolveColor("surfaceContainer", scheme) ?: themeStore.resolveColor("surface", scheme) ?: scheme.surfaceContainer,
                surfaceContainerLow = themeStore.resolveColor("surfaceContainerLow", scheme) ?: themeStore.resolveColor("surface", scheme) ?: scheme.surfaceContainerLow,
                surfaceContainerLowest = themeStore.resolveColor("surfaceContainerLowest", scheme) ?: themeStore.resolveColor("surface", scheme) ?: scheme.surfaceContainerLowest,
                surfaceContainerHigh = themeStore.resolveColor("surfaceContainerHigh", scheme) ?: themeStore.resolveColor("surface", scheme) ?: scheme.surfaceContainerHigh,
                surfaceContainerHighest = themeStore.resolveColor("surfaceContainerHighest", scheme) ?: themeStore.resolveColor("surface", scheme) ?: scheme.surfaceContainerHighest,
            )
        }

        val transparencyMode = Settings.shared.transparencyMode
        if (transparencyMode != me.lampu.lampcord.shared.settings.TransparencyMode.NONE && themeStore.themeBackgroundUrl != null) {
            val transparentScheme = scheme.copy(
                background = Color.Transparent,
                surface = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surface.copy(alpha = 0.7f),
                surfaceContainer = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surfaceContainer.copy(alpha = 0.7f),
                surfaceContainerLow = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surfaceContainerLow.copy(alpha = 0.7f),
                surfaceContainerLowest = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surfaceContainerLowest.copy(alpha = 0.7f),
                surfaceContainerHigh = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                surfaceContainerHighest = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surfaceContainerHighest.copy(alpha = 0.7f),
                surfaceVariant = if (transparencyMode == me.lampu.lampcord.shared.settings.TransparencyMode.FULL) Color.Transparent else scheme.surfaceVariant.copy(alpha = 0.7f),
            )
            transparentScheme
        } else {
            scheme
        }
    }

    val animatedColorScheme = if (Settings.shared.reduceMotion) {
        colorScheme
    } else {
        animateColorScheme(colorScheme = colorScheme)
    }

    val themeFontPath = themeStore.themeFontPath
    val finalFontOption = if (!themeFontPath.isNullOrEmpty()) FontOption.CUSTOM else appFont
    val finalFontPath = if (!themeFontPath.isNullOrEmpty()) themeFontPath else customFontPath

    val font = rememberAppFontFamily(finalFontOption, finalFontPath)

    val typography = remember(font, fontScale) { LampcordTypography(font, scale = fontScale) }

    MaterialExpressiveTheme(
        colorScheme = animatedColorScheme,
        typography = typography,
        shapes = LampcordShapes,
        content = content
    )
}

fun ColorScheme.pureBlack() = copy(
    surface = Color.Black,
    background = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerHighest = Color.Black,
    surfaceVariant = Color.Black,
)

/**
 * Theme variants are the same actual Material 3 Expressive scheme with only
 * their neutral surface tones shifted: Light and Dark are the generated light
 * and dark schemes as-is, Ash lifts the dark surface ladder, Onyx deepens it.
 * No Discord/Requiem surface tokens are blended in, so every role keeps its
 * Material meaning (background = chat, surfaceContainer = header/input, ...).
 */
private fun ColorScheme.themeVariant(
    variant: me.lampu.lampcord.shared.settings.DiscordThemeVariant,
): ColorScheme = when (variant) {
    me.lampu.lampcord.shared.settings.DiscordThemeVariant.LIGHT -> this
    me.lampu.lampcord.shared.settings.DiscordThemeVariant.DARK -> this
    // Ash: a lighter dark surface ladder.
    me.lampu.lampcord.shared.settings.DiscordThemeVariant.ASH -> shiftSurfaceTones(7.0)
    // Onyx: a deeper dark ladder, still a real M3 scheme (never flat black).
    me.lampu.lampcord.shared.settings.DiscordThemeVariant.ONYX -> shiftSurfaceTones(-3.0)
}

/** Shifts the neutral surface roles by [delta] HCT tones, keeping hue/chroma. */
private fun ColorScheme.shiftSurfaceTones(delta: Double): ColorScheme {
    fun shift(c: Color): Color {
        val hct = c.toHct()
        // Keep the darkest ladder a real Material tone (never pure black) and
        // preserve the order: rail/status stay one tone below the chat.
        return hct.withTone((hct.tone + delta).coerceIn(2.0, 100.0)).toColor()
    }
    return copy(
        background = shift(background),
        surface = shift(surface),
        surfaceVariant = shift(surfaceVariant),
        surfaceContainerLowest = shift(surfaceContainerLowest),
        surfaceContainerLow = shift(surfaceContainerLow),
        surfaceContainer = shift(surfaceContainer),
        surfaceContainerHigh = shift(surfaceContainerHigh),
        surfaceContainerHighest = shift(surfaceContainerHighest),
        surfaceDim = shift(surfaceDim),
        surfaceBright = shift(surfaceBright),
        inverseSurface = shift(inverseSurface),
    )
}
