package me.lampu.lampcord.shared.ui.components.profiles

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import me.lampu.lampcord.shared.model.CustomProfile
import me.lampu.lampcord.shared.model.UserProfile
import me.lampu.lampcord.shared.state.ClientProfileStore
import me.lampu.lampcord.shared.state.SettingsStore
import com.materialkolor.PaletteStyle
import me.lampu.lampcord.shared.ui.theme.rememberPlatformColorScheme
import me.lampu.lampcord.shared.utils.Logging
import kotlin.math.pow

internal data class ResolvedProfileTheme(
    val theme: ProfileTheme,
    val customProfile: CustomProfile?,
    val colorScheme: ColorScheme,
)

@Composable
internal fun rememberProfileTheme(
    profile: UserProfile,
    customProfileOverride: CustomProfile?,
    clientProfileStore: ClientProfileStore,
    settingsStore: SettingsStore,
): ResolvedProfileTheme {
    val colorScheme = MaterialTheme.colorScheme
        val user = profile.user
        val guildMeta = profile.guild_member_profile
        val userMeta = profile.user_profile

        val decoded3y3 = remember(profile, settingsStore.profile3y3) {
            if (!settingsStore.profile3y3) return@remember null
            val bio = profile.guild_member_profile?.bio ?: profile.user_profile?.bio ?: profile.user.bio
            bio?.let {
                val decoded = Profile3y3.decode(it)
                if (decoded != null) {
                    Logging.d("Profile3y3", "Decoded 3y3 for ${user.username}: $decoded")
                }
                decoded
            }?.let {
                try {
                    kotlinx.serialization.json.Json.decodeFromString<me.lampu.lampcord.shared.model.CustomProfile>(it)
                } catch (e: Exception) {
                    Logging.e("Profile3y3", "Failed to parse 3y3 JSON for ${user.username}", e)
                    null
                }
            }
        }

        val customProfiles by clientProfileStore.customProfiles.collectAsState()
        val localOverrides by clientProfileStore.localOverrides.collectAsState()
        val localBanner = localOverrides[user.id]?.banner?.takeIf { it.isNotEmpty() }
        val localAvatar = localOverrides[user.id]?.avatar?.takeIf { it.isNotEmpty() }
        val dbProfile = remember(user.id, settingsStore.userBg, settingsStore.userPfp, customProfiles, localOverrides) {
            clientProfileStore.getCustomProfile(user.id)
        }
        val customProfile = customProfileOverride ?: remember(decoded3y3, dbProfile, localBanner, localAvatar) {
            val merged = if (decoded3y3 != null) {
                decoded3y3.copy(
                    banner = decoded3y3.banner ?: dbProfile?.banner,
                    avatar = decoded3y3.avatar ?: dbProfile?.avatar,
                    theme_colors = decoded3y3.theme_colors ?: dbProfile?.theme_colors,
                    accent_color = decoded3y3.accent_color ?: dbProfile?.accent_color
                )
            } else {
                dbProfile
            }
            merged?.copy(
                banner = localBanner ?: if (settingsStore.userBg) merged.banner else null,
                avatar = localAvatar ?: if (settingsStore.userPfp) merged.avatar else null
            )
        }

        val themeColors = remember(profile, customProfile) {
            val rawColors = customProfile?.theme_colors ?: guildMeta?.theme_colors ?: userMeta?.theme_colors
            val base = if (!rawColors.isNullOrEmpty()) rawColors else {
                val accent = customProfile?.accent_color ?: guildMeta?.accent_color ?: userMeta?.accent_color ?: user.accent_color
                if (accent != null) listOf(accent) else null
            }

            base?.let { colors ->
                val primary = colors[0]
                val secondary = colors.getOrNull(1) ?: lightenArgb(primary, 0.12f)
                listOf(primary, secondary)
            }
        }

        val isDarkTheme = colorScheme.surface.luminance() < 0.5f

        val isLightProfile = remember(themeColors) {
            if (themeColors == null || themeColors.isEmpty()) return@remember false
            // Match ModernProfiles: light only when BOTH source colors are very light.
            val base1Lum = argbLuminance(themeColors[0])
            val base2Lum = argbLuminance(themeColors.getOrElse(1) { themeColors[0] })
            base1Lum > 0.7 && base2Lum > 0.75
        }

        val profileSeed = remember(themeColors) {
            themeColors?.get(0)?.let { Color(it or 0xFF000000.toInt()) } ?: colorScheme.primary
        }

        val profileScheme = rememberPlatformColorScheme(
            seedColor = profileSeed,
            isDark = isDarkTheme,
            paletteStyle = PaletteStyle.TonalSpot,
            useMaterialYou = false
        )

        val theme = remember(themeColors, colorScheme, profileScheme, isLightProfile, isDarkTheme) {
            if (themeColors != null && themeColors.size >= 2) {
                val primaryInt = themeColors[0]
                val secondaryInt = themeColors[1]
                val primary = Color(primaryInt or 0xFF000000.toInt())
                val accent = Color(secondaryInt or 0xFF000000.toInt())

                // Web (Discord) logic:
                // - gradient uses profile primary/secondary colors
                // - base/text computed like module 345815 (luminance-sorted, sat=1, theme-dependent lightness)
                // - modal background mixed in LAB then clamped by theme (module 543699 v2)
                // - button uses contrast color against white (module 543699 wg)
                val (baseArgb, textArgb) = discordThemeBaseAndText(primaryInt, secondaryInt, isDarkTheme)
                val modalBg = discordModalBackground(primaryInt, secondaryInt, isDarkTheme)
                val buttonBg = discordButtonColor(primaryInt)
                val buttonFg = if (argbLuminance(buttonBg) > 0.5) 0xFF1A1A1A.toInt() else 0xFFFFFFFF.toInt()
                // Web uses a themed overlay over the profile gradient; modalBg (v2) is the themed dark/light surface.
                val overlay = Color(modalBg).copy(alpha = if (isDarkTheme) 0.72f else 0.62f)
                val bodyCard = mixArgb(modalBg, baseArgb, 0.35f)
                val chip = mixArgb(modalBg, baseArgb, 0.20f)
                val textColor = Color(textArgb)
                val secondaryText = Color(textArgb).copy(alpha = if (isDarkTheme) 0.78f else 0.72f)

                ProfileTheme(
                    // Gradient is the raw profile primary/secondary (Discord web --profile-gradient-primary/secondary-color).
                    backgroundBrush = Brush.verticalGradient(listOf(primary, accent)),
                    outerBorderBrush = Brush.verticalGradient(
                        listOf(
                            Color(primaryInt).copy(alpha = 0.95f),
                            Color(secondaryInt).copy(alpha = 0.95f)
                        )
                    ),
                    bodyOverlayColor = overlay,
                    cardColor = bodyCard.copy(alpha = 0.78f),
                    tagColor = Color(modalBg).copy(alpha = 0.65f),
                    contentColor = textColor,
                    // Main modal/body surface uses web modal background (v2), not the raw gradient.
                    cutoutColor = Color(modalBg),
                    pfpBorderBrush = Brush.verticalGradient(listOf(primary, accent)),
                    primaryAccent = primary,
                    buttonColor = Color(buttonBg),
                    buttonTextColor = Color(buttonFg),
                    isCustom = true,
                    customTextColor = textColor,
                    themeColors = listOf(primary, accent),
                    chipColor = chip.copy(alpha = 0.88f),
                    chipTextColor = textColor,
                    secondaryTextColor = secondaryText,
                )
            } else {
                val primary = colorScheme.primary
                val surface = colorScheme.surfaceContainer
                val onSurface = colorScheme.onSurface

                ProfileTheme(
                    backgroundBrush = Brush.verticalGradient(listOf(surface, colorScheme.surface)),
                    outerBorderBrush = Brush.verticalGradient(listOf(onSurface.copy(alpha = 0.2f), onSurface.copy(alpha = 0.1f))),
                    bodyOverlayColor = Color.Black.copy(alpha = 0.45f),
                    cardColor = profileScheme.surfaceContainerHigh,
                    tagColor = profileSeed.copy(alpha = 0.4f),
                    contentColor = profileScheme.onSurface,
                    cutoutColor = surface,
                    pfpBorderBrush = Brush.verticalGradient(listOf(primary, primary)),
                    primaryAccent = primary,
                    buttonColor = profileScheme.primary,
                    buttonTextColor = profileScheme.onPrimary,
                    chipColor = profileScheme.surfaceContainerHigh,
                    chipTextColor = profileScheme.onSurface,
                    secondaryTextColor = profileScheme.onSurfaceVariant,
                )
            }
        }
    return ResolvedProfileTheme(theme, customProfile, profileScheme)
}

private fun lightenArgb(color: Int, amount: Float): Int {
    val argb = color or 0xFF000000.toInt()
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    val nr = (r + ((255 - r) * amount)).toInt().coerceIn(0, 255)
    val ng = (g + ((255 - g) * amount)).toInt().coerceIn(0, 255)
    val nb = (b + ((255 - b) * amount)).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
}

private fun darkenArgb(color: Int, amount: Float): Color {
    val argb = color or 0xFF000000.toInt()
    val r = ((argb ushr 16) and 0xFF)
    val g = ((argb ushr 8) and 0xFF)
    val b = (argb and 0xFF)
    val nr = (r * (1f - amount)).toInt().coerceIn(0, 255)
    val ng = (g * (1f - amount)).toInt().coerceIn(0, 255)
    val nb = (b * (1f - amount)).toInt().coerceIn(0, 255)
    return Color((0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb)
}

private fun mixArgb(a: Int, b: Int, t: Float): Color {
    val ar = (a shr 16) and 0xFF
    val ag = (a shr 8) and 0xFF
    val ab = a and 0xFF
    val br = (b shr 16) and 0xFF
    val bg = (b shr 8) and 0xFF
    val bb = b and 0xFF
    val rr = (ar * (1f - t) + br * t).toInt().coerceIn(0, 255)
    val rg = (ag * (1f - t) + bg * t).toInt().coerceIn(0, 255)
    val rb = (ab * (1f - t) + bb * t).toInt().coerceIn(0, 255)
    return Color((0xFF shl 24) or (rr shl 16) or (rg shl 8) or rb)
}

private fun argbLuminance(color: Int): Double {
    val r = ((color shr 16) and 0xFF) / 255.0
    val g = ((color shr 8) and 0xFF) / 255.0
    val b = (color and 0xFF) / 255.0
    fun channel(v: Double): Double = if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
}

// Discord web module 345815 (Zk/l): compute base/text colors from profile theme colors.
private fun discordThemeBaseAndText(primary: Int, secondary: Int, isDarkTheme: Boolean): Pair<Int, Int> {
    val pLum = argbLuminance(primary)
    val sLum = argbLuminance(secondary)
    var lighter = if (pLum > sLum) primary else secondary
    var darker = if (pLum > sLum) secondary else primary

    val (dh, _, _) = rgbToHsl(darker)
    val darkerIsGray = isGrayColor(darker)
    if (darkerIsGray) darker = lighter

    val (lh, _, _) = rgbToHsl(lighter)
    val (dkh, _, _) = rgbToHsl(darker)

    val base = if (isDarkTheme) {
        hslToArgb(dkh, 1.0, 0.05)
    } else {
        hslToArgb(lh, 1.0, 0.90)
    }

    val textSourceHue = if (isDarkTheme) lh else dkh
    val textL = if (textSourceHue >= 200.0 && textSourceHue <= 300.0) {
        if (isDarkTheme) 0.80 else 0.25
    } else {
        if (isDarkTheme) 0.95 else 0.15
    }
    val text = hslToArgb(textSourceHue, 1.0, textL)
    return base to text
}

// Discord web module 543699 (v2): mix primary+secondary in LAB, clamp lightness by theme.
private fun discordModalBackground(primary: Int, secondary: Int, isDarkTheme: Boolean): Int {
    val mixed = mixLabArgb(primary, secondary, 0.5f)
    val (_, _, l) = rgbToHsl(mixed)
    val roundedL = kotlin.math.round(l * 100.0) / 100.0
    val clampedL = if (isDarkTheme) roundedL.coerceIn(0.0, 0.10) else roundedL.coerceIn(0.80, 1.0)
    val (h, s, _) = rgbToHsl(mixed)
    return hslToArgb(h, s, clampedL)
}

// Discord web module 543699 (wg): contrasting button color against white.
private fun discordButtonColor(primary: Int): Int {
    // Approximate HighContrastText contrast against white (#ffffff).
    val white = 0xFFFFFFFF.toInt()
    if (contrastRatio(primary, white) >= 4.5) return primary
    // Darken until it meets contrast.
    var c = primary
    for (i in 1..20) {
        c = darkenArgbInt(c, i * 0.05f)
        if (contrastRatio(c, white) >= 4.5) return c
    }
    return 0xFF1A1A1A.toInt()
}

private fun contrastRatio(a: Int, b: Int): Double {
    val la = argbLuminance(a) + 0.05
    val lb = argbLuminance(b) + 0.05
    return if (la > lb) la / lb else lb / la
}

private fun darkenArgbInt(color: Int, amount: Float): Int {
    val argb = color or 0xFF000000.toInt()
    val r = ((argb ushr 16) and 0xFF)
    val g = ((argb ushr 8) and 0xFF)
    val b = (argb and 0xFF)
    val nr = (r * (1f - amount)).toInt().coerceIn(0, 255)
    val ng = (g * (1f - amount)).toInt().coerceIn(0, 255)
    val nb = (b * (1f - amount)).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
}

private fun isGrayColor(color: Int): Boolean {
    val r = (color shr 16) and 0xFF
    val g = (color shr 8) and 0xFF
    val b = color and 0xFF
    return r == g && g == b
}

private fun mixLabArgb(a: Int, b: Int, t: Float): Int {
    val (l1, aa1, bb1) = rgbToLab(a)
    val (l2, aa2, bb2) = rgbToLab(b)
    val l = l1 * (1f - t) + l2 * t
    val aa = aa1 * (1f - t) + aa2 * t
    val bb = bb1 * (1f - t) + bb2 * t
    return labToArgb(l, aa, bb)
}

private fun rgbToLab(color: Int): Triple<Double, Double, Double> {
    var r = ((color shr 16) and 0xFF) / 255.0
    var g = ((color shr 8) and 0xFF) / 255.0
    var b = (color and 0xFF) / 255.0
    fun pivot(v: Double): Double = if (v > 0.04045) ((v + 0.055) / 1.055).pow(2.4) else v / 12.92
    r = pivot(r); g = pivot(g); b = pivot(b)
    val x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) / 0.95047
    val y = (r * 0.2126729 + g * 0.7151522 + b * 0.0721750) / 1.00000
    val z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) / 1.08883
    fun f(v: Double): Double = if (v > 0.008856) v.pow(1.0 / 3.0) else (7.787 * v) + 16.0 / 116.0
    val fx = f(x); val fy = f(y); val fz = f(z)
    val l = (116.0 * fy) - 16.0
    val aa = 500.0 * (fx - fy)
    val bb = 200.0 * (fy - fz)
    return Triple(l, aa, bb)
}

private fun labToArgb(l: Double, aa: Double, bb: Double): Int {
    val fy = (l + 16.0) / 116.0
    val fx = aa / 500.0 + fy
    val fz = fy - bb / 200.0
    fun finv(v: Double): Double {
        val v3 = v * v * v
        return if (v3 > 0.008856) v3 else (v - 16.0 / 116.0) / 7.787
    }
    val x = finv(fx) * 0.95047
    val y = finv(fy) * 1.00000
    val z = finv(fz) * 1.08883
    var r = x * 3.2404542 + y * -1.5371385 + z * -0.4985314
    var g = x * -0.9692660 + y * 1.8760108 + z * 0.0415560
    var b = x * 0.0556434 + y * -0.2040259 + z * 1.0572252
    fun gamma(v: Double): Double = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1.0 / 2.4) - 0.055
    r = gamma(r); g = gamma(g); b = gamma(b)
    val rr = (r * 255.0).toInt().coerceIn(0, 255)
    val rg = (g * 255.0).toInt().coerceIn(0, 255)
    val rb = (b * 255.0).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (rr shl 16) or (rg shl 8) or rb
}

private fun rgbToHsl(color: Int): Triple<Double, Double, Double> {
    val r = ((color shr 16) and 0xFF) / 255.0
    val g = ((color shr 8) and 0xFF) / 255.0
    val b = (color and 0xFF) / 255.0
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    var h = 0.0
    val l = (max + min) / 2.0
    val d = max - min
    val s = if (d == 0.0) 0.0 else d / (1.0 - kotlin.math.abs(2.0 * l - 1.0))
    if (d != 0.0) {
        h = when (max) {
            r -> ((g - b) / d) % 6.0
            g -> ((b - r) / d) + 2.0
            else -> ((r - g) / d) + 4.0
        }
        h *= 60.0
        if (h < 0) h += 360.0
    }
    return Triple(h, s, l)
}

private fun hslToArgb(h: Double, s: Double, l: Double): Int {
    val c = (1 - kotlin.math.abs(2 * l - 1)) * s
    val hh = h / 60.0
    val x = c * (1 - kotlin.math.abs(hh % 2 - 1))
    val (r1, g1, b1) = when {
        hh < 1 -> Triple(c, x, 0.0)
        hh < 2 -> Triple(x, c, 0.0)
        hh < 3 -> Triple(0.0, c, x)
        hh < 4 -> Triple(0.0, x, c)
        hh < 5 -> Triple(x, 0.0, c)
        else -> Triple(c, 0.0, x)
    }
    val m = l - c / 2.0
    val rr = ((r1 + m) * 255.0).toInt().coerceIn(0, 255)
    val rg = ((g1 + m) * 255.0).toInt().coerceIn(0, 255)
    val rb = ((b1 + m) * 255.0).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (rr shl 16) or (rg shl 8) or rb
}
