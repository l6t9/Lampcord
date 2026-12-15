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

        val isLightProfile = remember(themeColors) {
            if (themeColors == null || themeColors.isEmpty()) return@remember false
            // Match ModernProfiles: light only when BOTH source colors are very light.
            val base1Lum = argbLuminance(themeColors[0])
            val base2Lum = argbLuminance(themeColors.getOrElse(1) { themeColors[0] })
            base1Lum > 0.7 && base2Lum > 0.75
        }

        val isDark = if (themeColors != null && themeColors.size >= 2) !isLightProfile else colorScheme.surface.luminance() < 0.5f

        val profileSeed = remember(themeColors) {
            themeColors?.get(0)?.let { Color(it or 0xFF000000.toInt()) } ?: colorScheme.primary
        }

        val profileScheme = rememberPlatformColorScheme(
            seedColor = profileSeed,
            isDark = isDark,
            paletteStyle = PaletteStyle.TonalSpot,
            useMaterialYou = false
        )

        val theme = remember(themeColors, colorScheme, profileScheme, isLightProfile) {
            if (themeColors != null && themeColors.size >= 2) {
                val primary = Color(themeColors[0] or 0xFF000000.toInt())
                val accent = Color(themeColors[1] or 0xFF000000.toInt())

                if (isLightProfile) {
                    // ModernProfiles-style blending for light mode (same luminance threshold).
                    val base1 = themeColors[0]
                    val base2 = themeColors[1]
                    val (h1, s1, l1) = rgbToHsl(base1)
                    val (h2, s2, l2) = rgbToHsl(base2)

                    val gradColor1 = hslToArgb(h1, (s1 * 0.85).coerceIn(0.0, 1.0), (l1 * 0.88).coerceIn(0.0, 1.0))
                    val gradColor2Raw = hslToArgb(h2, (s2 * 0.75).coerceIn(0.0, 1.0), (l2 * 1.05).coerceIn(0.0, 1.0))
                    val gradColor2 = if (kotlin.math.abs(gradColor1 - gradColor2Raw) < 0x202020) {
                        hslToArgb((h2 + 15.0) % 360.0, (s2 * 0.65).coerceIn(0.0, 1.0), (l2 * 1.15).coerceIn(0.0, 1.0))
                    } else gradColor2Raw

                    // Light mode: keep cards light (same as plugin: cardL = bl).
                    val cardColor = hslToArgb(h1, (s1 * 0.90).coerceIn(0.0, 1.0), l1)
                    val edge1 = hslToArgb(h1, (s1 * 0.85).coerceIn(0.0, 1.0), (l1 * 0.92).coerceIn(0.0, 1.0))
                    val edge2 = hslToArgb(h2, (s2 * 0.75).coerceIn(0.0, 1.0), (l2 * 0.96).coerceIn(0.0, 1.0))

                    ProfileTheme(
                        backgroundBrush = Brush.verticalGradient(listOf(Color(gradColor1), Color(gradColor2))),
                        outerBorderBrush = Brush.verticalGradient(listOf(Color(edge1), Color(edge2))),
                        bodyOverlayColor = Color.White.copy(alpha = 0.10f),
                        cardColor = Color(cardColor).copy(alpha = 0.72f),
                        tagColor = Color(gradColor1).copy(alpha = 0.45f),
                        contentColor = Color(0xFF1A1A1A),
                        cutoutColor = Color(gradColor1),
                        pfpBorderBrush = Brush.verticalGradient(listOf(Color(edge1), Color(edge2))),
                        primaryAccent = primary,
                        buttonColor = Color(cardColor),
                        buttonTextColor = Color(0xFF1A1A1A),
                        isCustom = true,
                        customTextColor = Color(0xFF1A1A1A),
                        themeColors = listOf(primary, accent),
                        chipColor = Color(cardColor).copy(alpha = 0.85f),
                        chipTextColor = Color(0xFF1A1A1A),
                        secondaryTextColor = Color(0xFF3A3A3A),
                    )
                } else {
                    val primaryDark = darkenArgb(themeColors[0], 0.60f)
                    val accentDark = darkenArgb(themeColors[1], 0.60f)

                    ProfileTheme(
                        backgroundBrush = Brush.verticalGradient(0.0f to primaryDark, 0.35f to primaryDark, 1.0f to accentDark),
                        outerBorderBrush = Brush.verticalGradient(listOf(primaryDark, accentDark)),
                        bodyOverlayColor = Color.Black.copy(alpha = 0.22f),
                        cardColor = darkenArgb(themeColors[0], 0.72f).copy(alpha = 0.72f),
                        tagColor = primaryDark.copy(alpha = 0.45f),
                        contentColor = profileScheme.onSurface,
                        cutoutColor = primaryDark,
                        pfpBorderBrush = Brush.verticalGradient(listOf(primaryDark, accentDark)),
                        primaryAccent = primary,
                        buttonColor = profileScheme.secondary,
                        buttonTextColor = profileScheme.onSecondary,
                        isCustom = true,
                        customTextColor = null,
                        themeColors = listOf(primary, accent),
                        chipColor = profileScheme.surfaceContainerHigh,
                        chipTextColor = profileScheme.onSurface,
                        secondaryTextColor = profileScheme.onSurfaceVariant,
                    )
                }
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
