use serde_json::Value;
use skia_safe::Color;

use crate::models::user::DisplayNameStyles;
use crate::models::user_profile::{ProfileMeta, UserProfile};
use crate::ui::author_style::{NameFill, display_name_fill};

#[derive(Clone, Copy, Debug, Default)]
pub struct ProfileColors {
    /// The two colors bought with Nitro. Accent colors and avatar-derived
    /// colors are deliberately excluded: only an explicit profile theme should
    /// tint a profile card.
    pub theme: Option<(Color, Color)>,
    pub name_color: Option<Color>,
}

fn rgb(value: i64) -> Color {
    // Discord writes theme colors as 24-bit values even when the JSON number
    // is negative (e.g. 0xff00ff00 arrives as -16711936).
    let value = (value as u32) & 0x00ff_ffff;
    Color::from_argb(
        255,
        ((value >> 16) & 0xff) as u8,
        ((value >> 8) & 0xff) as u8,
        (value & 0xff) as u8,
    )
}

fn darken(color: Color) -> Color {
    Color::from_argb(
        255,
        (color.r() as u16 * 40 / 100) as u8,
        (color.g() as u16 * 40 / 100) as u8,
        (color.b() as u16 * 40 / 100) as u8,
    )
}

fn lighten(color: Color) -> Color {
    Color::from_argb(
        255,
        (color.r() as u16 + (255 - color.r() as u16) * 12 / 100) as u8,
        (color.g() as u16 + (255 - color.g() as u16) * 12 / 100) as u8,
        (color.b() as u16 + (255 - color.b() as u16) * 12 / 100) as u8,
    )
}

fn theme_from_colors(colors: &[i64]) -> Option<(Color, Color)> {
    let primary = colors.first().copied()?;
    let secondary = colors
        .get(1)
        .copied()
        .map(rgb)
        .unwrap_or_else(|| lighten(rgb(primary)));
    Some((rgb(primary), secondary))
}

fn meta_theme(meta: Option<&ProfileMeta>) -> Option<(Color, Color)> {
    theme_from_colors(meta?.theme_colors.as_deref()?)
}

const THREE_Y_THREE_HEADER: [char; 3] = ['\u{e0033}', '\u{e0079}', '\u{e0033}'];

/// The hidden `3y3` profile payload is stored as Unicode tag characters in a
/// bio. Decode it the same way the mobile client does.
fn decode_three_y_three(bio: &str) -> Option<String> {
    let chars: Vec<char> = bio.chars().collect();
    let start = chars
        .windows(THREE_Y_THREE_HEADER.len())
        .position(|window| window == THREE_Y_THREE_HEADER)?;
    let mut decoded = String::new();
    for ch in chars.iter().skip(start + THREE_Y_THREE_HEADER.len()) {
        let code = *ch as u32;
        if (0xe0000..=0xe007f).contains(&code) {
            decoded.push(char::from_u32(code - 0xe0000)?);
        } else {
            break;
        }
    }
    (!decoded.is_empty()).then_some(decoded)
}

fn json_color(value: Option<&Value>) -> Option<i64> {
    match value? {
        Value::Number(number) => number
            .as_i64()
            .or_else(|| number.as_u64().map(|value| value as i64)),
        Value::String(text) => {
            let raw = text.trim().trim_start_matches('#');
            if raw.is_empty() {
                None
            } else {
                i64::from_str_radix(raw, 16).ok()
            }
        }
        _ => None,
    }
}

fn custom_theme(profile: &UserProfile) -> Option<(Color, Color)> {
    let bio = profile
        .guild_member_profile
        .as_ref()
        .map(|meta| meta.bio.as_str())
        .filter(|bio| !bio.is_empty())
        .or_else(|| {
            profile
                .user_profile
                .as_ref()
                .map(|meta| meta.bio.as_str())
                .filter(|bio| !bio.is_empty())
        })
        .unwrap_or(profile.user.bio.as_str());
    let payload: Value = serde_json::from_str(&decode_three_y_three(bio)?).ok()?;
    let colors = payload.get("c").and_then(Value::as_array).map(|colors| {
        colors
            .iter()
            .filter_map(|value| json_color(Some(value)))
            .collect::<Vec<_>>()
    });
    if let Some(colors) = colors.filter(|colors| !colors.is_empty()) {
        return theme_from_colors(&colors);
    }
    json_color(payload.get("a"))
        .map(rgb)
        .map(|color| (color, darken(color)))
}

fn name_style_color(styles: Option<&DisplayNameStyles>) -> Option<Color> {
    if !crate::utils::prefs::show_display_name_styles() {
        return None;
    }
    styles
        .and_then(|styles| styles.colors.as_ref())
        .and_then(|colors| colors.first().copied())
        .filter(|value| *value != 0)
        .map(rgb)
}

fn profile_name_styles(profile: &UserProfile) -> Option<&DisplayNameStyles> {
    profile
        .user_profile
        .as_ref()
        .and_then(|meta| meta.display_name_styles.as_ref())
        .or_else(|| {
            profile
                .guild_member
                .as_ref()
                .and_then(|member| member.display_name_styles.as_ref())
        })
        .or_else(|| {
            profile
                .guild_member_profile
                .as_ref()
                .and_then(|meta| meta.display_name_styles.as_ref())
        })
        .or(profile.user.display_name_styles.as_ref())
}

/// The default profile grey, matching the modal's background token.
pub fn default_background() -> Color {
    requiem_ui::colors::token(
        "background-base-lower",
        Color::from_argb(255, 0x1a, 0x1a, 0x1e),
    )
}

/// Every color stop of a Nitro display-name style, for gradient text.
pub fn name_fill(profile: &UserProfile) -> Option<NameFill> {
    display_name_fill(profile_name_styles(profile))
}

fn merge_meta(base: &mut Option<ProfileMeta>, source: Option<&ProfileMeta>) {
    let Some(source) = source else {
        return;
    };
    let target = base.get_or_insert_with(ProfileMeta::default);
    if !source.bio.is_empty() {
        target.bio = source.bio.clone();
    }
    if source.accent_color.is_some() {
        target.accent_color = source.accent_color;
    }
    if source.theme_colors.is_some() {
        target.theme_colors = source.theme_colors.clone();
    }
    if source.display_name_styles.is_some() {
        target.display_name_styles = source.display_name_styles.clone();
    }
    if source.profile_effect.is_some() {
        target.profile_effect = source.profile_effect.clone();
    }
    if source.profile_frame.is_some() {
        target.profile_frame = source.profile_frame.clone();
    }
    if source.collectibles.is_some() {
        target.collectibles = source.collectibles.clone();
    }
}

/// Popout/modal REST views are compact and can omit Nitro theme metadata. The
/// plain view is authoritative for colors, so merge only its cosmetic fields
/// into the compact response instead of replacing the popout payload.
pub fn merge_theme_from(mut base: UserProfile, source: Option<&UserProfile>) -> UserProfile {
    let Some(source) = source else {
        return base;
    };
    if source.user.accent_color.is_some() {
        base.user.accent_color = source.user.accent_color;
    }
    if source.user.display_name_styles.is_some() {
        base.user.display_name_styles = source.user.display_name_styles.clone();
    }
    // Compact popout payloads often omit avatar decorations; the plain profile
    // is authoritative for cosmetics too.
    if source.user.avatar_decoration_data.is_some() {
        base.user.avatar_decoration_data = source.user.avatar_decoration_data.clone();
    }
    if source.user.collectibles.is_some() {
        base.user.collectibles = source.user.collectibles.clone();
    }
    if base.user.banner.is_none() {
        base.user.banner = source.user.banner.clone();
    }
    if let (Some(target), Some(member)) = (base.guild_member.as_mut(), source.guild_member.as_ref()) {
        if member.display_name_styles.is_some() {
            target.display_name_styles = member.display_name_styles.clone();
        }
    }
    merge_meta(&mut base.user_profile, source.user_profile.as_ref());
    merge_meta(&mut base.guild_member_profile, source.guild_member_profile.as_ref());
    base
}

/// The global plain profile is authoritative for Nitro colors. Guild-scoped
/// plain responses often omit `user_profile.theme_colors`, so copy the global
/// values after cosmetic merging and stop a stale guild theme from winning.
pub fn merge_colors_from(mut base: UserProfile, global: &UserProfile) -> UserProfile {
    if base.user.avatar_decoration_data.is_none() {
        base.user.avatar_decoration_data = global.user.avatar_decoration_data.clone();
    }
    if base.user.collectibles.is_none() {
        base.user.collectibles = global.user.collectibles.clone();
    }
    if base.user.banner.is_none() {
        base.user.banner = global.user.banner.clone();
    }
    if let Some(global_meta) = global.user_profile.as_ref() {
        let target = base.user_profile.get_or_insert_with(ProfileMeta::default);
        if let Some(theme) = global_meta.theme_colors.clone() {
            target.theme_colors = Some(theme);
            if let Some(member) = base.guild_member_profile.as_mut() {
                member.theme_colors = None;
            }
        }
        if target.display_name_styles.is_none() {
            target.display_name_styles = global_meta.display_name_styles.clone();
        }
    }
    base
}

/// Resolve colors for a real profile. Only explicit Nitro profile colors become
/// a theme; the account accent color is not a substitute for them.
pub fn resolve(profile: &UserProfile) -> ProfileColors {
    // Profile settings previews `theme_colors` directly. Keep that field
    // authoritative everywhere else too: the hidden 3y3 bio payload is only a
    // fallback for old profiles that never stored an explicit theme.
    let theme = meta_theme(profile.guild_member_profile.as_ref())
        .or_else(|| meta_theme(profile.user_profile.as_ref()))
        .or_else(|| custom_theme(profile));
    let name_color = name_style_color(profile_name_styles(profile));

    ProfileColors { theme, name_color }
}

/// Keep the single-color accent path for callers that deliberately render
/// accent-derived surfaces, such as the legacy profile preview.
pub fn accent_theme(profile: &UserProfile) -> Option<(Color, Color)> {
    let accent = rgb(profile.user.accent_color?);
    Some((accent, darken(accent)))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn encode_three_y_three(data: &str) -> String {
        let mut encoded: String = THREE_Y_THREE_HEADER.iter().collect();
        for byte in data.bytes() {
            encoded.push(char::from_u32(0xe0000 + u32::from(byte)).unwrap());
        }
        encoded
    }

    #[test]
    fn guild_theme_wins_over_user_metadata() {
        let profile: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a", "accent_color": 255 },
            "user_profile": { "theme_colors": [16711680, 65280], "display_name_styles": { "colors": [65280] } },
            "guild_member_profile": { "theme_colors": [16776960], "display_name_styles": { "colors": [16776960] } },
        }))
        .unwrap();
        let colors = resolve(&profile);
        let (primary, secondary) = colors.theme.unwrap();
        assert_eq!((primary.r(), primary.g(), primary.b()), (255, 255, 0));
        assert_eq!((secondary.r(), secondary.g(), secondary.b()), (255, 255, 30));
        let name = colors.name_color.unwrap();
        assert_eq!((name.r(), name.g(), name.b()), (0, 255, 0));
    }

    #[test]
    fn three_y_three_theme_colors_survive_negative_json_numbers() {
        let bio = format!("about me {}", encode_three_y_three(r#"{"c":[-16711936,-65536]}"#));
        let profile: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a", "bio": bio },
        }))
        .unwrap();
        let (primary, secondary) = resolve(&profile).theme.unwrap();
        assert_eq!((primary.r(), primary.g(), primary.b()), (0, 255, 0));
        assert_eq!((secondary.r(), secondary.g(), secondary.b()), (255, 0, 0));
    }

    #[test]
    fn explicit_theme_colors_beat_a_hidden_bio_theme() {
        let bio = format!("about me {}", encode_three_y_three(r#"{"c":[255,255]}"#));
        let profile: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a", "bio": bio },
            "user_profile": { "theme_colors": [16711680, 65280] },
        }))
        .unwrap();
        let (primary, secondary) = resolve(&profile).theme.unwrap();
        assert_eq!((primary.r(), primary.g(), primary.b()), (255, 0, 0));
        assert_eq!((secondary.r(), secondary.g(), secondary.b()), (0, 255, 0));
    }

    #[test]
    fn accent_color_is_not_a_nitro_profile_theme() {
        let profile: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a", "accent_color": 3368601 },
        }))
        .unwrap();
        let colors = resolve(&profile);
        assert!(colors.theme.is_none());
        assert!(colors.name_color.is_none());
        let accent = accent_theme(&profile).unwrap();
        assert_eq!((accent.0.r(), accent.0.g(), accent.0.b()), (0x33, 0x66, 0x99));
    }

    #[test]
    fn global_plain_colors_win_over_guild_scoped_profile_payload() {
        let popout: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a" },
            "guild_member_profile": { "theme_colors": [16776960] },
        }))
        .unwrap();
        let guild_plain: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a" },
            "guild_member_profile": { "theme_colors": [16776960] },
        }))
        .unwrap();
        let global_plain: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a" },
            "user_profile": { "theme_colors": [16711680, 65280] },
        }))
        .unwrap();
        let merged = merge_colors_from(
            merge_theme_from(popout, Some(&guild_plain)),
            &global_plain,
        );
        let (primary, secondary) = resolve(&merged).theme.unwrap();
        assert_eq!((primary.r(), primary.g(), primary.b()), (255, 0, 0));
        assert_eq!((secondary.r(), secondary.g(), secondary.b()), (0, 255, 0));
    }

    #[test]
    fn plain_view_theme_colors_merge_into_compact_popout_payload() {
        let popout: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a" },
            "mutual_friends_count": 4,
        }))
        .unwrap();
        let plain: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a" },
            "user_profile": { "theme_colors": [16711680, 65280] },
        }))
        .unwrap();
        let merged = merge_theme_from(popout, Some(&plain));
        assert_eq!(merged.mutual_friends_count, Some(4));
        let (primary, secondary) = resolve(&merged).theme.unwrap();
        assert_eq!((primary.r(), primary.g(), primary.b()), (255, 0, 0));
        assert_eq!((secondary.r(), secondary.g(), secondary.b()), (0, 255, 0));
    }

    #[test]
    fn plain_avatar_decorations_reach_compact_payloads() {
        let popout: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a" },
            "mutual_friends_count": 2,
        }))
        .unwrap();
        let plain: UserProfile = serde_json::from_value(serde_json::json!({
            "user": {
                "id": "1",
                "username": "a",
                "avatar_decoration_data": { "asset": "decor_asset", "sku_id": "1" },
            },
        }))
        .unwrap();
        let merged = merge_theme_from(popout, Some(&plain));
        assert_eq!(merged.user.avatar_decoration_asset(), Some("decor_asset"));
    }

    #[test]
    fn display_name_styles_keep_every_gradient_stop() {
        let profile: UserProfile = serde_json::from_value(serde_json::json!({
            "user": { "id": "1", "username": "a", "display_name_styles": { "colors": [16711680, 65280, 255] } },
        }))
        .unwrap();
        assert_eq!(
            name_fill(&profile),
            Some(NameFill::Gradient(vec![
                Color::from_argb(255, 255, 0, 0),
                Color::from_argb(255, 0, 255, 0),
                Color::from_argb(255, 0, 0, 255),
                Color::from_argb(255, 255, 0, 0),
            ]))
        );
    }
}
