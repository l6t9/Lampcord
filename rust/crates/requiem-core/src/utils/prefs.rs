use crate::gateway::qos;
use crate::utils::dynamic_color::{AccentSource, PaletteStyle};
use std::fs;
use std::path::PathBuf;
use std::process::Command;
use std::sync::Mutex;
use std::sync::OnceLock;
use std::sync::atomic::AtomicBool;
use std::sync::atomic::Ordering;
use std::time;
use std::time::Duration;
use std::time::Instant;
use std::time::SystemTime;

use serde::{Deserialize, Serialize};

#[derive(Default, Serialize, Deserialize, Clone, PartialEq, Debug)]
pub struct Prefs {
    pub language: Option<String>,

    pub time_format: Option<String>,

    pub requiem_emoji: Option<String>,

    pub emoji_skin_tone: Option<u8>,

    pub developer_mode: Option<bool>,

    /// Hosts whose masked links open without the leaving-the-app warning.
    pub trusted_link_domains: Option<Vec<String>>,

    pub theme: Option<String>,

    /// Use wallpaper-derived Material colors instead of Discord's flat greys.
    pub dynamic_color: Option<bool>,

    /// Where the palette seed comes from: discovered wallpaper or a custom hex.
    pub accent_source: Option<String>,

    /// Material scheme used to expand the seed color. `auto` resolves to tonal spot.
    pub palette_style: Option<String>,

    /// Custom `RRGGBB` seed, including the leading `#`.
    pub accent_color: Option<String>,

    /// Optional explicitly chosen wallpaper image, overriding desktop discovery.
    pub wallpaper_path: Option<PathBuf>,

    /// Material contrast level in `-1.0..=1.0`.
    pub contrast: Option<f64>,

    /// Follow the desktop light/dark preference while the theme is `auto`.
    pub sync_theme: Option<bool>,

    /// Save the selected theme to the Discord account so other devices match.
    pub sync_theme_across_devices: Option<bool>,

    /// Disable interface motion effects.
    pub reduce_motion: Option<bool>,

    /// Use Material 3 Expressive switch styling throughout settings.
    pub m3e_switches: Option<bool>,

    /// Show on/off glyphs inside switches, like Discord's accessibility option.
    pub show_on_off_indicators: Option<bool>,

    /// Individually hide collectible cosmetics for people who find them distracting.
    pub show_avatar_decorations: Option<bool>,
    pub show_profile_effects: Option<bool>,
    pub show_profile_frames: Option<bool>,
    pub show_nameplates: Option<bool>,
    pub show_display_name_styles: Option<bool>,

    /// ThemesPlus iconpack id, or `None` for Discord's bundled icons.
    pub iconpack: Option<String>,

    /// Whether the Material default has been applied once. Lets `None` mean
    /// "Discord icons" again after the migration.
    pub iconpack_default_material: Option<bool>,

    /// `cozy` (default) or `compact` message spacing.
    pub message_display: Option<String>,

    /// Discord's Appearance > Messages and Chat Box switches.
    pub inline_embed_media: Option<bool>,
    pub inline_attachment_media: Option<bool>,
    pub render_embeds: Option<bool>,
    pub render_reactions: Option<bool>,
    pub spoiler_content: Option<String>,
    pub open_threads_in_split_view: Option<bool>,
    pub show_user_avatars: Option<bool>,
    pub preview_chat_input: Option<bool>,
    pub convert_emoticons: Option<bool>,
    pub show_stickers_in_autocomplete: Option<bool>,
    pub show_games_in_autocomplete: Option<bool>,
    pub show_send_message_button: Option<bool>,

    /// Appearance > Streamer Mode. The four options only apply while the main
    /// switch is on, mirroring Discord's behavior.
    pub streamer_mode: Option<bool>,
    pub streamer_mode_detection: Option<bool>,
    pub streamer_hide_personal_info: Option<bool>,
    pub streamer_hide_invites: Option<bool>,
    pub streamer_disable_sounds: Option<bool>,
    pub streamer_disable_notifications: Option<bool>,

    pub client_heartbeat_session: Option<qos::ClientSession>,

    pub installation_id: Option<String>,

    #[serde(skip_serializing_if = "Option::is_none")]
    pub voice_input_device: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub voice_output_device: Option<String>,

    pub voice_settings: Option<super::voice_settings::VoiceSettings>,

    pub notification_settings: Option<super::notification_settings::NotificationSettings>,
}

pub fn config_dir() -> Option<PathBuf> {
    requiem_db::Db::config_dir()
}

fn legacy_path() -> Option<PathBuf> {
    config_dir().map(|dir| dir.join("prefs.json"))
}

fn db() -> &'static requiem_db::Db {
    let db = requiem_db::Db::shared();
    db.import_once("prefs.json", |db| {
        let Some(path) = legacy_path() else {
            return Ok(());
        };
        let Ok(raw) = fs::read_to_string(&path) else {
            return Ok(());
        };
        let serde_json::Value::Object(map) =
            serde_json::from_str(&raw).map_err(|e| e.to_string())?
        else {
            return Err("not an object".into());
        };
        db.set_prefs(&map).map_err(|e| e.to_string())?;
        let _ = fs::rename(&path, path.with_extension("json.imported"));
        Ok(())
    });
    db
}

static DEVELOPER_MODE: OnceLock<AtomicBool> = OnceLock::new();

fn developer_mode_cell() -> &'static AtomicBool {
    DEVELOPER_MODE.get_or_init(|| AtomicBool::new(load().developer_mode.unwrap_or(false)))
}

pub fn developer_mode() -> bool {
    developer_mode_cell().load(Ordering::Relaxed)
}

pub fn set_developer_mode(on: bool) {
    developer_mode_cell().store(on, Ordering::Relaxed);
    let saved = Prefs {
        developer_mode: Some(on),
        ..load()
    };
    save(&saved);
}

pub fn theme() -> String {
    load().theme.unwrap_or_else(|| "dark".to_string())
}

pub fn set_theme(theme: &str) {
    let saved = Prefs {
        theme: Some(theme.to_string()),
        ..load()
    };
    save(&saved);
}

/// Select a theme swatch. `auto` is a real pref value; manual choices turn
/// system following off so the raw pref stays compatible with older installs.
pub fn select_theme(theme: &str) {
    match theme {
        "auto" => {
            set_sync_theme(true);
            set_theme("auto");
        }
        manual => {
            set_sync_theme(false);
            set_theme(manual);
        }
    }
}

pub fn sync_theme() -> bool {
    load().sync_theme.unwrap_or(false)
}

pub fn set_sync_theme(on: bool) {
    let saved = Prefs {
        sync_theme: Some(on),
        ..load()
    };
    save(&saved);
}

/// Whether theme choices are mirrored through the Discord account.
pub fn sync_theme_across_devices() -> bool {
    load().sync_theme_across_devices.unwrap_or(true)
}

pub fn set_sync_theme_across_devices(on: bool) {
    let saved = Prefs {
        sync_theme_across_devices: Some(on),
        ..load()
    };
    save(&saved);
}

pub fn m3e_switches() -> bool {
    load().m3e_switches.unwrap_or(false)
}

pub fn set_m3e_switches(on: bool) {
    let saved = Prefs {
        m3e_switches: Some(on),
        ..load()
    };
    save(&saved);
    requiem_ui::widget::primitives::SwitchWidget::set_m3e_style(on);
}

pub fn show_on_off_indicators() -> bool {
    load().show_on_off_indicators.unwrap_or(false)
}

pub fn set_show_on_off_indicators(on: bool) {
    let saved = Prefs {
        show_on_off_indicators: Some(on),
        ..load()
    };
    save(&saved);
    requiem_ui::widget::primitives::SwitchWidget::set_show_indicators(on);
}

macro_rules! cosmetic_pref {
    ($get:ident, $set:ident, $field:ident) => {
        pub fn $get() -> bool {
            load().$field.unwrap_or(true)
        }

        pub fn $set(on: bool) {
            let saved = Prefs {
                $field: Some(on),
                ..load()
            };
            save(&saved);
        }
    };
}

cosmetic_pref!(
    show_avatar_decorations,
    set_show_avatar_decorations,
    show_avatar_decorations
);
cosmetic_pref!(show_profile_effects, set_show_profile_effects, show_profile_effects);
cosmetic_pref!(show_profile_frames, set_show_profile_frames, show_profile_frames);
cosmetic_pref!(show_nameplates, set_show_nameplates, show_nameplates);
cosmetic_pref!(
    show_display_name_styles,
    set_show_display_name_styles,
    show_display_name_styles
);

macro_rules! default_pref {
    ($get:ident, $set:ident, $field:ident, $default:expr) => {
        pub fn $get() -> bool {
            load().$field.unwrap_or($default)
        }

        pub fn $set(on: bool) {
            let saved = Prefs {
                $field: Some(on),
                ..load()
            };
            save(&saved);
        }
    };
}

default_pref!(
    inline_embed_media,
    set_inline_embed_media,
    inline_embed_media,
    true
);
default_pref!(
    inline_attachment_media,
    set_inline_attachment_media,
    inline_attachment_media,
    true
);
default_pref!(render_embeds, set_render_embeds, render_embeds, true);
default_pref!(render_reactions, set_render_reactions, render_reactions, true);
default_pref!(
    open_threads_in_split_view,
    set_open_threads_in_split_view,
    open_threads_in_split_view,
    true
);
default_pref!(show_user_avatars, set_show_user_avatars, show_user_avatars, true);
default_pref!(
    preview_chat_input,
    set_preview_chat_input,
    preview_chat_input,
    true
);
default_pref!(convert_emoticons, set_convert_emoticons, convert_emoticons, true);
default_pref!(
    show_stickers_in_autocomplete,
    set_show_stickers_in_autocomplete,
    show_stickers_in_autocomplete,
    false
);
default_pref!(
    show_games_in_autocomplete,
    set_show_games_in_autocomplete,
    show_games_in_autocomplete,
    true
);
default_pref!(
    show_send_message_button,
    set_show_send_message_button,
    show_send_message_button,
    false
);
default_pref!(streamer_mode, set_streamer_mode, streamer_mode, false);
default_pref!(
    streamer_mode_detection,
    set_streamer_mode_detection,
    streamer_mode_detection,
    true
);
default_pref!(
    streamer_hide_personal_info,
    set_streamer_hide_personal_info,
    streamer_hide_personal_info,
    true
);
default_pref!(
    streamer_hide_invites,
    set_streamer_hide_invites,
    streamer_hide_invites,
    true
);
default_pref!(
    streamer_disable_sounds,
    set_streamer_disable_sounds,
    streamer_disable_sounds,
    false
);
default_pref!(
    streamer_disable_notifications,
    set_streamer_disable_notifications,
    streamer_disable_notifications,
    false
);

pub fn spoiler_content() -> &'static str {
    match load().spoiler_content.as_deref() {
        Some("always") => "always",
        Some("moderator") => "moderator",
        _ => "click",
    }
}

pub fn set_spoiler_content(value: &str) {
    let saved = Prefs {
        spoiler_content: Some(match value {
            "always" => "always",
            "moderator" => "moderator",
            _ => "click",
        }
        .to_string()),
        ..load()
    };
    save(&saved);
}

pub fn iconpack() -> Option<String> {
    let prefs = load();
    if prefs.iconpack_default_material != Some(true) {
        return Some("material".to_string());
    }
    super::iconpack::find(prefs.iconpack.as_deref()).map(|pack| pack.id.clone())
}

pub fn set_iconpack(id: Option<&str>) {
    let chosen = super::iconpack::find(id).map(|pack| pack.id.clone());
    let saved = Prefs {
        iconpack: chosen.clone(),
        iconpack_default_material: Some(true),
        ..load()
    };
    save(&saved);
    super::iconpack::select(chosen.as_deref());
}

pub fn dynamic_color() -> bool {
    load().dynamic_color.unwrap_or(true)
}

pub fn set_dynamic_color(on: bool) {
    let saved = Prefs {
        dynamic_color: Some(on),
        ..load()
    };
    save(&saved);
}

pub fn accent_source() -> AccentSource {
    match load().accent_source.as_deref() {
        Some(v) => AccentSource::parse(Some(v)),
        None => AccentSource::Custom,
    }
}

pub fn set_accent_source(source: AccentSource) {
    let saved = Prefs {
        accent_source: Some(source.as_str().to_string()),
        dynamic_color: Some(true),
        ..load()
    };
    save(&saved);
}

pub fn palette_style() -> PaletteStyle {
    PaletteStyle::parse(load().palette_style.as_deref())
}

pub fn set_palette_style(style: PaletteStyle) {
    let saved = Prefs {
        palette_style: Some(style.as_str().to_string()),
        dynamic_color: Some(true),
        ..load()
    };
    save(&saved);
}

pub fn accent_color() -> Option<String> {
    load().accent_color.or_else(|| Some("#5865f2".to_string()))
}

pub fn set_accent_color(color: Option<&str>) {
    let color = color.and_then(|value| {
        let trimmed = value.trim();
        if trimmed.is_empty() {
            return None;
        }
        super::dynamic_color::parse_hex(trimmed)?;
        Some(if trimmed.starts_with('#') {
            trimmed.to_ascii_lowercase()
        } else {
            format!("#{trimmed}").to_ascii_lowercase()
        })
    });
    let has_custom = color.is_some();
    let saved = Prefs {
        accent_color: color,
        accent_source: Some(if has_custom {
            AccentSource::Custom.as_str().to_string()
        } else {
            AccentSource::Auto.as_str().to_string()
        }),
        dynamic_color: Some(true),
        ..load()
    };
    save(&saved);
}

pub fn wallpaper_path() -> Option<PathBuf> {
    load().wallpaper_path
}

pub fn set_wallpaper_path(path: Option<PathBuf>) {
    let saved = Prefs {
        wallpaper_path: path,
        ..load()
    };
    save(&saved);
}

pub fn contrast() -> Option<f64> {
    load().contrast
}

pub fn set_contrast(contrast: Option<f64>) {
    let saved = Prefs { contrast, ..load() };
    save(&saved);
}

pub fn reduce_motion() -> bool {
    load().reduce_motion.unwrap_or(false)
}

pub fn set_reduce_motion(on: bool) {
    requiem_ui::scroll_animation::set_smooth_scrolling(!on);
    let saved = Prefs {
        reduce_motion: Some(on),
        ..load()
    };
    save(&saved);
}

pub fn message_display() -> String {
    load().message_display.unwrap_or_else(|| "cozy".to_string())
}

pub fn set_message_display(value: &str) {
    let saved = Prefs {
        message_display: Some(value.to_string()),
        ..load()
    };
    save(&saved);
}

fn gsettings_value(schema: &str, key: &str) -> Option<String> {
    let output = Command::new("gsettings")
        .args(["get", schema, key])
        .output()
        .ok()?;
    if !output.status.success() {
        return None;
    }
    Some(
        String::from_utf8_lossy(&output.stdout)
            .trim()
            .trim_matches('\'')
            .trim_matches('"')
            .to_ascii_lowercase(),
    )
}

/// Follow the desktop light/dark preference on Linux. `color-scheme` is the
/// modern key; the GTK theme name is the fallback for older desktops.
static SYSTEM_DARK_CACHE: OnceLock<Mutex<Option<(Instant, bool)>>> = OnceLock::new();

pub fn system_prefers_dark() -> bool {
    if let Some(cache) = SYSTEM_DARK_CACHE.get() {
        if let Ok(cache) = cache.lock() {
            if let Some((at, value)) = *cache {
                if at.elapsed() < Duration::from_secs(2) {
                    return value;
                }
            }
        }
    }
    let value = detect_system_prefers_dark();
    if let Ok(mut cache) = SYSTEM_DARK_CACHE
        .get_or_init(|| Mutex::new(None))
        .lock()
    {
        *cache = Some((Instant::now(), value));
    }
    value
}

fn detect_system_prefers_dark() -> bool {
    if let Some(scheme) = gsettings_value("org.gnome.desktop.interface", "color-scheme") {
        if scheme.contains("dark") {
            return true;
        }
        if scheme.contains("light") {
            return false;
        }
    }
    gsettings_value("org.gnome.desktop.interface", "gtk-theme")
        .is_some_and(|theme| theme.contains("dark"))
}

fn resolved_theme_from(prefs: &Prefs) -> &'static str {
    let raw = prefs.theme.as_deref().unwrap_or("dark");
    if raw == "auto" {
        return if prefs.sync_theme.unwrap_or(false) && system_prefers_dark() {
            "dark"
        } else if prefs.sync_theme.unwrap_or(false) {
            "light"
        } else {
            "dark"
        };
    }
    match raw {
        "light" => "light",
        "ash" => "ash",
        "onyx" => "onyx",
        _ => "dark",
    }
}

pub fn resolved_theme() -> &'static str {
    resolved_theme_from(&load())
}

/// The CSS class suffix used by `requiem_ui::set_theme_name`. Density is part
/// of the theme name so a density change re-resolves the message row tokens.
fn theme_class_from(prefs: &Prefs) -> &'static str {
    let compact = prefs.message_display.as_deref() == Some("compact");
    let dynamic = prefs.dynamic_color.unwrap_or(true);
    match (dynamic, resolved_theme_from(prefs), compact) {
        (false, "light", false) => "light",
        (false, "light", true) => "light-compact",
        (false, "ash", false) => "ash",
        (false, "ash", true) => "ash-compact",
        (false, "dark", false) => "dark",
        (false, "dark", true) => "dark-compact",
        (false, "onyx", false) => "onyx",
        (false, "onyx", true) => "onyx-compact",
        (true, "light", false) => "dynamic-light",
        (true, "light", true) => "dynamic-light-compact",
        (true, "ash", false) => "dynamic-ash",
        (true, "ash", true) => "dynamic-ash-compact",
        (true, "dark", false) => "dynamic-dark",
        (true, "dark", true) => "dynamic-dark-compact",
        (true, "onyx", false) => "dynamic-onyx",
        (true, "onyx", true) => "dynamic-onyx-compact",
        _ => "dark",
    }
}

pub fn theme_class() -> &'static str {
    theme_class_from(&load())
}

pub fn apply_theme() {
    let prefs = load();
    let overrides = if prefs.dynamic_color.unwrap_or(true) {
        super::dynamic_color::theme_overrides(
            &prefs,
            super::dynamic_color::DiscordTheme::parse(resolved_theme_from(&prefs)),
        )
    } else {
        std::collections::HashMap::new()
    };
    requiem_ui::set_theme_overrides(overrides);
    requiem_ui::set_theme_name(theme_class_from(&prefs));
    requiem_ui::scroll_animation::set_smooth_scrolling(!prefs.reduce_motion.unwrap_or(false));
    requiem_ui::widget::primitives::SwitchWidget::set_m3e_style(
        prefs.m3e_switches.unwrap_or(false),
    );
    requiem_ui::widget::primitives::SwitchWidget::set_show_indicators(
        prefs.show_on_off_indicators.unwrap_or(false),
    );
    super::iconpack::select(iconpack().as_deref());
}

pub fn log_dir() -> Option<PathBuf> {
    let dir = config_dir()?.join("logs");
    fs::create_dir_all(&dir).ok()?;
    Some(dir)
}

pub fn export_logs() -> Option<PathBuf> {
    let dir = log_dir()?;
    let stamp = SystemTime::now()
        .duration_since(time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    let dest = dir.join(format!("requiem-logs-{stamp}.txt"));
    let mut out = String::new();
    for path in [
        dir.join("requiem.log"),
        config_dir()?.join("voice-logs").join("voice.log"),
    ] {
        let Ok(text) = fs::read_to_string(&path) else {
            continue;
        };
        out.push_str(&format!("===== {} =====\n{text}\n", path.display()));
    }
    if out.is_empty() {
        out.push_str("no logs yet\n");
    }
    fs::write(&dest, out).ok()?;
    Some(dest)
}
pub fn load() -> Prefs {
    serde_json::from_value(serde_json::Value::Object(db().prefs())).unwrap_or_else(|err| {
        log::warn!("ignoring unreadable preferences: {err}");
        Prefs::default()
    })
}

pub fn save(prefs: &Prefs) {
    match serde_json::to_value(prefs) {
        Ok(serde_json::Value::Object(map)) => {
            if let Err(err) = db().set_prefs(&map) {
                log::warn!("could not save preferences: {err}");
            }
        }
        Ok(_) => {}
        Err(err) => log::warn!("could not encode prefs: {err}"),
    }
}
