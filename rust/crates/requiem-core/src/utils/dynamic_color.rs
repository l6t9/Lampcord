//! Wallpaper-derived Material colors for the desktop UI.
//!
//! The extraction algorithm and scheme variants mirror KiiteShell's theme
//! module. Wallpaper discovery deliberately tries desktop-provided sources and
//! time-limited commands instead of depending on one installation-specific
//! path.

use std::collections::HashMap;
use std::env;
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant, SystemTime};

use image::RgbaImage;
use material_colors::color::Argb;
use material_colors::dynamic_color::DynamicScheme;
use material_colors::hct::Hct;
use material_colors::quantize::{Quantizer, QuantizerCelebi};
use material_colors::score::Score;
use material_colors::scheme::variant::{
    SchemeContent, SchemeExpressive, SchemeFidelity, SchemeFruitSalad, SchemeMonochrome,
    SchemeNeutral, SchemeRainbow, SchemeTonalSpot,
};
use percent_encoding::percent_decode_str;

use super::prefs::Prefs;

const MAX_EXTRACTION_SIZE: u32 = 128;
const COMMAND_TIMEOUT: Duration = Duration::from_millis(1500);

pub const GOOGLE_BLUE: Argb = Argb::new(0xff, 0x58, 0x65, 0xf2); // Lampcord/Discord blurple default

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AccentSource {
    Auto,
    Wallpaper,
    Custom,
}

impl AccentSource {
    pub fn parse(value: Option<&str>) -> Self {
        match value.unwrap_or("auto").trim().to_ascii_lowercase().as_str() {
            "wallpaper" => Self::Wallpaper,
            "custom" | "hex" => Self::Custom,
            _ => Self::Auto,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Auto => "auto",
            Self::Wallpaper => "wallpaper",
            Self::Custom => "custom",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PaletteStyle {
    Auto,
    TonalSpot,
    Content,
    Expressive,
    Fidelity,
    FruitSalad,
    Monochrome,
    Neutral,
    Rainbow,
}

impl PaletteStyle {
    /// UI order. The first entry is the default and resolves to Tonal Spot.
    pub const ALL: [(&'static str, &'static str); 9] = [
        ("auto", "Auto"),
        ("tonal-spot", "Tonal Spot"),
        ("content", "Content"),
        ("expressive", "Expressive"),
        ("fidelity", "Fidelity"),
        ("fruit-salad", "Fruit Salad"),
        ("monochrome", "Monochrome"),
        ("neutral", "Neutral"),
        ("rainbow", "Rainbow"),
    ];

    pub fn parse(value: Option<&str>) -> Self {
        match value.unwrap_or("auto").trim().to_ascii_lowercase().replace('_', "-").as_str() {
            "tonal-spot" | "tonal" => Self::TonalSpot,
            "content" => Self::Content,
            "expressive" => Self::Expressive,
            "fidelity" => Self::Fidelity,
            "fruit-salad" => Self::FruitSalad,
            "monochrome" | "monochromatic" => Self::Monochrome,
            "neutral" | "spritz" => Self::Neutral,
            "rainbow" => Self::Rainbow,
            _ => Self::Auto,
        }
    }

    pub fn as_str(self) -> &'static str {
        match self {
            Self::Auto => "auto",
            Self::TonalSpot => "tonal-spot",
            Self::Content => "content",
            Self::Expressive => "expressive",
            Self::Fidelity => "fidelity",
            Self::FruitSalad => "fruit-salad",
            Self::Monochrome => "monochrome",
            Self::Neutral => "neutral",
            Self::Rainbow => "rainbow",
        }
    }

    fn scheme(self, source: Argb, is_dark: bool, contrast: Option<f64>) -> DynamicScheme {
        let hct = Hct::new(source);
        match self {
            Self::Auto | Self::TonalSpot => SchemeTonalSpot::new(hct, is_dark, contrast).scheme,
            Self::Content => SchemeContent::new(hct, is_dark, contrast).scheme,
            Self::Expressive => SchemeExpressive::new(hct, is_dark, contrast).scheme,
            Self::Fidelity => SchemeFidelity::new(hct, is_dark, contrast).scheme,
            Self::FruitSalad => SchemeFruitSalad::new(hct, is_dark, contrast).scheme,
            Self::Monochrome => SchemeMonochrome::new(hct, is_dark, contrast).scheme,
            Self::Neutral => SchemeNeutral::new(hct, is_dark, contrast).scheme,
            Self::Rainbow => SchemeRainbow::new(hct, is_dark, contrast).scheme,
        }
    }
}

/// The four Discord-named theme variants. Dynamic color uses the Material 3
/// Expressive scheme for each, shifting only the neutral surface tones so Ash
/// is lighter and Onyx deeper than Dark.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DiscordTheme {
    Light,
    Ash,
    Dark,
    Onyx,
}

impl DiscordTheme {
    /// Accepts both the resolved theme (`onyx`) and the CSS class
    /// (`dynamic-onyx-compact`) so callers can pass either form.
    pub fn parse(value: &str) -> Self {
        let raw = value
            .trim()
            .trim_start_matches("dynamic-")
            .trim_end_matches("-compact");
        match raw {
            "light" => Self::Light,
            "ash" => Self::Ash,
            "onyx" => Self::Onyx,
            _ => Self::Dark,
        }
    }

    pub fn is_dark(self) -> bool {
        !matches!(self, Self::Light)
    }
}

pub fn parse_hex(hex: &str) -> Option<Argb> {
    let raw = hex.trim().trim_start_matches('#');
    if raw.len() != 6 || !raw.bytes().all(|b| b.is_ascii_hexdigit()) {
        return None;
    }
    Some(Argb::from_u32(0xff00_0000 | u32::from_str_radix(raw, 16).ok()?))
}

fn hex(color: Argb) -> String {
    format!("#{:02x}{:02x}{:02x}", color.red, color.green, color.blue)
}

fn blend(base: Argb, overlay: Argb, alpha: f32) -> Argb {
    let mix = |b: u8, o: u8| {
        ((o as f32 * alpha) + (b as f32 * (1.0 - alpha))).round() as u8
    };
    Argb::new(
        0xff,
        mix(base.red, overlay.red),
        mix(base.green, overlay.green),
        mix(base.blue, overlay.blue),
    )
}

fn hex_with_alpha(color: Argb, alpha: u8) -> String {
    format!(
        "#{:02x}{:02x}{:02x}{:02x}",
        color.red, color.green, color.blue, alpha
    )
}

fn home_dir() -> Option<PathBuf> {
    env::var_os("HOME").map(PathBuf::from).filter(|p| p.is_dir())
}

fn config_home() -> Option<PathBuf> {
    env::var_os("XDG_CONFIG_HOME")
        .map(PathBuf::from)
        .filter(|p| p.is_dir())
        .or_else(|| home_dir().map(|home| home.join(".config")))
}

fn cache_home() -> Option<PathBuf> {
    env::var_os("XDG_CACHE_HOME")
        .map(PathBuf::from)
        .filter(|p| p.is_dir())
        .or_else(|| home_dir().map(|home| home.join(".cache")))
}

fn normalize_wallpaper_path(raw: &str) -> Option<PathBuf> {
    let trimmed = raw.trim().trim_matches(['\'', '"']).trim();
    if trimmed.is_empty() {
        return None;
    }
    let without_uri = trimmed.strip_prefix("file://").unwrap_or(trimmed);
    let decoded = percent_decode_str(without_uri).decode_utf8_lossy();
    let candidate = PathBuf::from(decoded.as_ref());
    candidate.is_file().then_some(candidate)
}

fn run_command(args: &[&str]) -> Option<String> {
    let (program, rest) = args.split_first()?;
    let mut child = Command::new(program)
        .args(rest)
        .stdout(Stdio::piped())
        .stderr(Stdio::null())
        .spawn()
        .ok()?;
    let started = Instant::now();
    loop {
        match child.try_wait() {
            Ok(Some(status)) => {
                if !status.success() {
                    return None;
                }
                let mut output = String::new();
                child.stdout.take()?.read_to_string(&mut output).ok()?;
                return Some(output.trim().to_string());
            }
            Ok(None) if started.elapsed() >= COMMAND_TIMEOUT => {
                let _ = child.kill();
                let _ = child.wait();
                return None;
            }
            Ok(None) => std::thread::sleep(Duration::from_millis(25)),
            Err(_) => {
                let _ = child.kill();
                return None;
            }
        }
    }
}

fn gsettings(schema: &str, key: &str) -> Option<String> {
    run_command(&["gsettings", "get", schema, key]).map(|value| {
        value
            .trim_matches(['\'', '"'])
            .trim()
            .to_ascii_lowercase()
    })
}

fn read_first(path: &Path, prefix: &str) -> Option<String> {
    let raw = fs::read_to_string(path).ok()?;
    raw.lines().find_map(|line| {
        let line = line.trim();
        let value = line.strip_prefix(prefix)?;
        Some(value.trim().trim_matches(['\'', '"']).to_string())
    })
}

fn gsettings_wallpaper() -> Option<PathBuf> {
    let dark = gsettings("org.gnome.desktop.interface", "color-scheme")
        .is_some_and(|scheme| scheme.contains("dark"));
    let key = if dark { "picture-uri-dark" } else { "picture-uri" };
    if let Some(value) = gsettings("org.gnome.desktop.background", key) {
        if let Some(path) = normalize_wallpaper_path(&value) {
            return Some(path);
        }
    }
    if let Some(value) = gsettings("org.gnome.desktop.background", "picture-uri") {
        if let Some(path) = normalize_wallpaper_path(&value) {
            return Some(path);
        }
    }
    if let Some(value) = gsettings("org.cinnamon.desktop.background", "picture-uri") {
        if let Some(path) = normalize_wallpaper_path(&value) {
            return Some(path);
        }
    }
    gsettings("org.mate.background", "picture-filename")
        .and_then(|value| normalize_wallpaper_path(&value))
}

fn kde_wallpaper() -> Option<PathBuf> {
    let config = config_home()?.join("plasma-org.kde.plasma.desktop-appletsrc");
    let raw = fs::read_to_string(&config).ok()?;
    let value = raw.lines().find_map(|line| {
        let line = line.trim();
        Some(
            line.strip_prefix("Image=file:")?
                .trim()
                .trim_matches(['\'', '"'])
                .to_string(),
        )
    })?;
    normalize_wallpaper_path(&value).or_else(|| {
        for tool in ["kreadconfig6", "kreadconfig5"] {
            let output = run_command(&[
                tool,
                "--file",
                "plasma-org.kde.plasma.desktop-appletsrc",
                "--group",
                "Containments/1/Wallpaper/org.kde.image/General",
                "--key",
                "Image",
            ]);
            if let Some(value) = output.and_then(|value| normalize_wallpaper_path(&value)) {
                return Some(value);
            }
        }
        None
    })
}

fn xfce_wallpaper() -> Option<PathBuf> {
    if let Some(value) = run_command(&[
        "xfconf-query",
        "-c",
        "xfce4-desktop",
        "-p",
        "/backdrop/screen0/monitor0/workspace0/last-image",
    ]) {
        if let Some(path) = normalize_wallpaper_path(&value) {
            return Some(path);
        }
    }
    let config = config_home()?.join("xfce4/xfconf/xfce-perchannel-xml/xfce4-desktop.xml");
    let raw = fs::read_to_string(&config).ok()?;
    let value = raw
        .lines()
        .find(|line| line.contains("last-image") && line.contains("value="))?
        .split("value=\"")
        .nth(1)?
        .split('"')
        .next()?
        .to_string();
    normalize_wallpaper_path(&value)
}

fn hyprland_wallpaper() -> Option<PathBuf> {
    if let Some(output) = run_command(&["hyprctl", "hyprpaper", "listloaded"]) {
        for line in output.lines().rev() {
            if let Some(path) = normalize_wallpaper_path(line) {
                return Some(path);
            }
        }
    }
    let config = config_home()?.join("hypr/hyprpaper.conf");
    let raw = fs::read_to_string(&config).ok()?;
    for line in raw.lines().rev() {
        let value = line
            .strip_prefix("wallpaper")
            .and_then(|rest| rest.trim_start().split_whitespace().nth(1))
            .or_else(|| line.strip_prefix("preload"));
        if let Some(path) = value.and_then(normalize_wallpaper_path) {
            return Some(path);
        }
    }
    None
}

fn sway_wallpaper() -> Option<PathBuf> {
    if let Some(output) = run_command(&["swww", "query"]) {
        for line in output.lines() {
            let Some(value) = line.split("image:").nth(1) else {
                continue;
            };
            if let Some(path) = normalize_wallpaper_path(value.trim()) {
                return Some(path);
            }
        }
    }
    let config = config_home()?.join("sway/config");
    let raw = fs::read_to_string(&config).ok()?;
    for line in raw.lines() {
        let mut words = line.split_whitespace();
        if words.next() == Some("output") {
            words.next();
            if words.next() == Some("bg") {
                if let Some(path) = words.next().and_then(normalize_wallpaper_path) {
                    return Some(path);
                }
            }
        }
    }
    None
}

fn nitrogen_wallpaper() -> Option<PathBuf> {
    let config = config_home()?.join("nitrogen/bg-saved.cfg");
    read_first(&config, "file=").and_then(|value| normalize_wallpaper_path(&value))
}

fn kiite_wallpaper() -> Option<PathBuf> {
    let cache = cache_home()?.join("kiite/active_wallpaper.json");
    let raw: serde_json::Value = serde_json::from_str(&fs::read_to_string(&cache).ok()?).ok()?;
    normalize_wallpaper_path(raw.get("path")?.as_str()?)
}

fn pywal_wallpaper() -> Option<PathBuf> {
    let cache = cache_home()?.join("wal/wal");
    let raw = fs::read_to_string(&cache).ok()?;
    normalize_wallpaper_path(raw.lines().next()?)
}

/// Find the active wallpaper without depending on one desktop or distro path.
static AUTO_WALLPAPER: OnceLock<Option<PathBuf>> = OnceLock::new();

pub fn discover_wallpaper(prefs: &Prefs) -> Option<PathBuf> {
    if let Some(path) = prefs.wallpaper_path.as_deref() {
        if path.is_file() {
            return Some(path.to_path_buf());
        }
    }
    // Desktop probing shells out to gsettings/KDE/etc. (each with a timeout).
    // Doing that on every settings rebuild caused multi-second UI stalls, so
    // resolve the auto-detected wallpaper once per process.
    AUTO_WALLPAPER
        .get_or_init(|| {
            kiite_wallpaper()
                .or_else(pywal_wallpaper)
                .or_else(gsettings_wallpaper)
                .or_else(kde_wallpaper)
                .or_else(xfce_wallpaper)
                .or_else(hyprland_wallpaper)
                .or_else(sway_wallpaper)
                .or_else(nitrogen_wallpaper)
        })
        .clone()
}

static SEED_CACHE: OnceLock<Mutex<HashMap<String, u32>>> = OnceLock::new();

fn seed_cache() -> &'static Mutex<HashMap<String, u32>> {
    SEED_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn wallpaper_cache_key(path: &Path) -> String {
    let metadata = fs::metadata(path).ok();
    let len = metadata.as_ref().map(|m| m.len()).unwrap_or(0);
    let modified = metadata
        .and_then(|m| m.modified().ok())
        .and_then(|time| time.duration_since(SystemTime::UNIX_EPOCH).ok())
        .map(|duration| duration.as_secs())
        .unwrap_or(0);
    format!("{}:{}:{}", path.display(), len, modified)
}

/// Kiite's extraction pipeline: downscale, quantize, score, fall back safely.
pub fn extract_seed(image: &RgbaImage) -> Argb {
    let resized = prepare_extraction_image(image);
    let pixels: Vec<Argb> = resized
        .pixels()
        .filter(|pixel| pixel.0[3] >= 128)
        .map(|pixel| Argb::new(pixel.0[3], pixel.0[0], pixel.0[1], pixel.0[2]))
        .collect();
    if pixels.is_empty() {
        return GOOGLE_BLUE;
    }

    let quantized = QuantizerCelebi::quantize(&pixels, 128);
    let mut ranked = Score::score(
        &quantized.color_to_count,
        Some(4),
        Some(GOOGLE_BLUE),
        Some(true),
    );
    if ranked.len() == 1 && ranked[0] == GOOGLE_BLUE {
        let unfiltered = Score::score(
            &quantized.color_to_count,
            Some(4),
            Some(GOOGLE_BLUE),
            Some(false),
        );
        if !unfiltered.is_empty() && (unfiltered.len() > 1 || unfiltered[0] != GOOGLE_BLUE) {
            ranked = unfiltered;
        } else if let Some((most_populous, _)) =
            quantized.color_to_count.iter().max_by_key(|(_, count)| **count)
        {
            ranked = vec![*most_populous];
        }
    }
    ranked.first().copied().unwrap_or(GOOGLE_BLUE)
}

fn prepare_extraction_image(source: &RgbaImage) -> RgbaImage {
    let (width, height) = source.dimensions();
    if width <= MAX_EXTRACTION_SIZE && height <= MAX_EXTRACTION_SIZE {
        return source.clone();
    }
    let scale = (MAX_EXTRACTION_SIZE as f32 / width.max(height) as f32).min(1.0);
    let new_width = ((width as f32 * scale).round() as u32).max(1);
    let new_height = ((height as f32 * scale).round() as u32).max(1);
    image::imageops::resize(
        source,
        new_width,
        new_height,
        image::imageops::FilterType::Triangle,
    )
}

fn argb_to_u32(color: Argb) -> u32 {
    (u32::from(color.alpha) << 24)
        | (u32::from(color.red) << 16)
        | (u32::from(color.green) << 8)
        | u32::from(color.blue)
}

fn seed_from_path(path: &Path) -> Option<Argb> {
    let key = wallpaper_cache_key(path);
    if let Some(seed) = seed_cache().lock().ok()?.get(&key).copied() {
        return Some(Argb::from_u32(seed));
    }
    let image = image::open(path).ok()?.to_rgba8();
    let seed = extract_seed(&image);
    if let Ok(mut cache) = seed_cache().lock() {
        cache.insert(key, argb_to_u32(seed));
    }
    Some(seed)
}

fn resolve_seed(prefs: &Prefs) -> Argb {
    let source = AccentSource::parse(prefs.accent_source.as_deref());
    if source == AccentSource::Custom {
        if let Some(color) = prefs.accent_color.as_deref().and_then(parse_hex) {
            return color;
        }
    }
    discover_wallpaper(prefs)
        .and_then(|path| seed_from_path(&path))
        .unwrap_or(GOOGLE_BLUE)
}

/// Display value for the Appearance swatch: the custom seed or discovered wallpaper color.
pub fn seed_hex(prefs: &Prefs) -> String {
    hex(resolve_seed(prefs))
}

fn insert_color(out: &mut HashMap<String, String>, name: &str, color: Argb) {
    out.insert(name.to_string(), hex(color));
}

fn insert_alpha(out: &mut HashMap<String, String>, name: &str, color: Argb, alpha: u8) {
    out.insert(name.to_string(), hex_with_alpha(color, alpha));
}

static OVERRIDE_CACHE: OnceLock<Mutex<Option<(String, HashMap<String, String>)>>> =
    OnceLock::new();

/// Material role values translated into the CSS custom properties the UI uses.
pub fn theme_overrides(prefs: &Prefs, theme: DiscordTheme) -> HashMap<String, String> {
    let seed = resolve_seed(prefs);
    let cache_key = format!(
        "{:?}:{}:{:?}:{}:{:?}:{}",
        theme,
        prefs.palette_style.as_deref().unwrap_or(""),
        prefs.accent_source.as_deref(),
        prefs.accent_color.as_deref().unwrap_or(""),
        prefs.contrast,
        hex(seed)
    );
    if let Some(cache) = OVERRIDE_CACHE.get() {
        if let Ok(cache) = cache.lock() {
            if let Some((key, overrides)) = cache.as_ref() {
                if *key == cache_key {
                    return overrides.clone();
                }
            }
        }
    }
    let scheme = PaletteStyle::parse(prefs.palette_style.as_deref())
        .scheme(seed, theme.is_dark(), prefs.contrast);
    let mut out = HashMap::new();

    // Discord's dynamic themes always fill brand controls with the tone-40
    // primary color; only foreground text flips to the scheme's `primary()`
    // (tone 80 in dark themes).
    let brand = scheme.primary_palette.tone(40);
    let brand_hover = scheme.primary_palette.tone(35);
    let brand_active = scheme.primary_palette.tone(30);
    let brand_text = scheme.primary();
    let on_surface = scheme.on_surface();
    let on_surface_variant = scheme.on_surface_variant();
    let error = scheme.error_palette.tone(40);
    let error_hover = scheme.error_palette.tone(35);
    // Discord's ping highlight is a warning tint. Dynamic palettes do not have
    // a dedicated warning role, so use the tertiary identity for it.
    let warning = scheme.tertiary_palette.tone(40);
    // Match the Kotlin frontend's Material 3 Expressive role mapping: the
    // generated scheme provides the roles, and only the neutral surface ladder
    // is shifted per Discord-named variant (Ash lighter, Onyx deeper).
    let surface_shift = match theme {
        DiscordTheme::Light | DiscordTheme::Dark => 0.0,
        DiscordTheme::Ash => 7.0,
        DiscordTheme::Onyx => -3.0,
    };
    let shift_color = |color: Argb| -> Argb {
        if surface_shift == 0.0 {
            return color;
        }
        let mut hct = Hct::new(color);
        hct.set_tone((hct.get_tone() + surface_shift).clamp(2.0, 100.0));
        Argb::from(hct)
    };

    // Lampcord logic (M3): root/chat = background, lists = surfaceContainerLow,
    // bars/panels = surfaceContainer, high surfaces = surfaceContainerHigh.
    let background = shift_color(scheme.background());
    let surface = shift_color(scheme.surface());
    let container_low = shift_color(scheme.surface_container_low());
    let container = shift_color(scheme.surface_container());
    let container_high = shift_color(scheme.surface_container_high());
    let container_highest = shift_color(scheme.surface_container_highest());

    insert_color(&mut out, "background-base-lowest", background);
    insert_color(&mut out, "background-base-lower", container_low);
    insert_color(&mut out, "background-base-low", container);
    insert_color(&mut out, "background-surface-high", container_high);
    insert_color(&mut out, "background-surface-higher", container_high);
    insert_color(&mut out, "background-surface-highest", container_highest);
    insert_color(&mut out, "chat-background-default", background);
    insert_color(&mut out, "background-primary", surface);
    insert_color(&mut out, "m3-secondary-container", scheme.secondary_container());
    insert_color(&mut out, "m3-on-secondary-container", scheme.on_secondary_container());
    insert_color(&mut out, "m3-secondary", scheme.secondary());
    insert_color(&mut out, "m3-on-secondary", scheme.on_secondary());
    insert_color(&mut out, "m3-error-container", scheme.error_container());
    insert_color(&mut out, "m3-on-error-container", scheme.on_error_container());
    // M3E state layers: onSurface at 8% (hover) and 10% (pressed) over the role.
    let on_surface_layer = scheme.on_surface();
    let secondary_container = scheme.secondary_container();
    let secondary = scheme.secondary();
    let error_container = scheme.error_container();
    insert_color(
        &mut out,
        "m3-secondary-container-hover",
        blend(secondary_container, on_surface_layer, 0.08),
    );
    insert_color(
        &mut out,
        "m3-secondary-container-pressed",
        blend(secondary_container, on_surface_layer, 0.10),
    );
    insert_color(
        &mut out,
        "m3-secondary-hover",
        blend(secondary, on_surface_layer, 0.08),
    );
    insert_color(
        &mut out,
        "m3-secondary-pressed",
        blend(secondary, on_surface_layer, 0.10),
    );
    insert_color(
        &mut out,
        "m3-error-container-hover",
        blend(error_container, on_surface_layer, 0.08),
    );
    insert_color(
        &mut out,
        "m3-error-container-pressed",
        blend(error_container, on_surface_layer, 0.10),
    );
    insert_color(&mut out, "background-secondary", container);
    insert_color(&mut out, "background-tertiary", background);
    insert_color(&mut out, "modal-surface", container_low);
    insert_color(&mut out, "call-background-surface-high", container_high);
    insert_color(&mut out, "user-profile-overlay-background", container_high);
    insert_color(&mut out, "user-profile-toolbar-background", container_high);
    insert_color(&mut out, "user-profile-note-background-focus", container_highest);

    // Brand-filled controls and the translucent hover/selected tints.
    insert_color(&mut out, "background-brand", brand);
    insert_color(&mut out, "brand-500", brand);
    insert_color(&mut out, "text-brand", brand_text);
    insert_color(&mut out, "text-link", brand_text);
    insert_color(&mut out, "control-brand-foreground", brand);
    insert_color(&mut out, "control-primary-background-default", brand);
    insert_color(&mut out, "control-primary-background-hover", brand_hover);
    insert_color(&mut out, "control-primary-background-active", brand_active);
    // Foreground on the brand fill (tooltips and primary buttons).
    insert_color(&mut out, "control-primary-text-default", scheme.on_primary());
    // Material 3 switch roles, matching Metrolist's MaterialTheme colors.
    insert_color(
        &mut out,
        "control-primary-container-text-default",
        scheme.on_primary_container(),
    );
    insert_color(&mut out, "outline", scheme.outline());
    insert_color(&mut out, "switch-track-off", scheme.surface_container_highest());
    insert_color(&mut out, "switch-border-off", scheme.outline());
    insert_color(&mut out, "switch-surface-highest", scheme.surface_container_highest());
    // Scrollbar thumbs follow the scheme's neutral foreground instead of the
    // fixed Discord grays.
    insert_alpha(&mut out, "scrollbar-thin-thumb", scheme.on_surface_variant(), 0x99);
    insert_alpha(&mut out, "scrollbar-auto-thumb", scheme.on_surface_variant(), 0x99);
    // Unread/new-message dividers use the Material error role under dynamic color.
    insert_color(&mut out, "material-error", scheme.error());
    insert_color(&mut out, "gif-category-fade-blurple", brand);
    insert_alpha(&mut out, "mention-background", brand, 0x2e);
    // M3/Lampcord interaction states: neutral on-surface overlays, selected = secondary container.
    let selected_bg = shift_color(scheme.secondary_container());
    let _selected_fg = shift_color(scheme.on_secondary_container());
    insert_alpha(&mut out, "background-mod-subtle", scheme.on_surface(), 0x14);
    insert_alpha(&mut out, "background-mod-muted", scheme.on_surface(), 0x1a);
    insert_alpha(&mut out, "background-mod-normal", scheme.on_surface(), 0x1f);
    insert_alpha(&mut out, "background-mod-strong", scheme.on_surface(), 0x29);
    insert_alpha(&mut out, "interactive-background-hover", scheme.on_surface(), 0x14);
    insert_color(&mut out, "interactive-background-selected", selected_bg);
    insert_alpha(&mut out, "interactive-background-active", scheme.on_surface(), 0x1f);
    insert_alpha(&mut out, "input-background-default", scheme.on_surface(), 0x0f);
    insert_alpha(&mut out, "user-profile-border", scheme.outline_variant(), 0x66);
    insert_alpha(&mut out, "custom-status-bubble-background-hover", scheme.on_surface(), 0x1f);
    insert_alpha(&mut out, "border-subtle", scheme.outline_variant(), 0x59);
    insert_alpha(&mut out, "border-muted", scheme.outline_variant(), 0x73);
    insert_alpha(&mut out, "border-normal", scheme.outline_variant(), 0x8f);
    insert_alpha(&mut out, "border-strong", scheme.outline(), 0xb3);
    insert_alpha(&mut out, "option-pill-focus-border", brand, 0x73);
    insert_alpha(&mut out, "background-message-hover", scheme.on_surface(), 0x0f);
    insert_alpha(&mut out, "background-modifier-hover", scheme.on_surface(), 0x14);
    insert_alpha(&mut out, "background-modifier-active", scheme.on_surface(), 0x1f);
    insert_color(&mut out, "background-modifier-selected", selected_bg);
    insert_color(&mut out, "interactive-text-active", on_surface);
    insert_color(&mut out, "interactive-text-default", on_surface_variant);

    // Text and icons follow the scheme polarity so onyx never keeps dark
    // foreground tokens from a light scheme.
    insert_color(&mut out, "text-strong", on_surface);
    insert_color(&mut out, "text-default", on_surface);
    insert_color(&mut out, "text-muted", on_surface_variant);
    insert_color(&mut out, "text-subtle", on_surface_variant);
    insert_color(&mut out, "channels-default", on_surface_variant);
    insert_alpha(&mut out, "input-placeholder-text-default", on_surface_variant, 0x99);
    insert_color(&mut out, "icon-strong", on_surface);
    insert_color(&mut out, "icon-default", on_surface_variant);
    insert_color(&mut out, "icon-muted", on_surface_variant);
    insert_color(&mut out, "icon-subtle", on_surface_variant);
    insert_color(&mut out, "interactive-text-active", on_surface);
    insert_color(&mut out, "interactive-text-hover", on_surface);
    insert_color(&mut out, "interactive-text-default", on_surface_variant);
    insert_color(&mut out, "interactive-icon-default", on_surface_variant);
    insert_color(&mut out, "control-icon-only-icon-active", on_surface);
    insert_color(&mut out, "control-icon-only-icon-default", on_surface_variant);
    insert_color(&mut out, "control-icon-only-icon-hover", on_surface);
    insert_alpha(&mut out, "input-border-default", on_surface_variant, 0x66);
    insert_alpha(&mut out, "checkbox-border-default", on_surface_variant, 0x66);
    insert_alpha(&mut out, "user-profile-toolbar-border", on_surface_variant, 0x33);
    insert_alpha(&mut out, "user-profile-overlay-background-hover", on_surface_variant, 0x1f);
    insert_alpha(&mut out, "control-secondary-background-default", on_surface_variant, 0x1f);
    insert_alpha(&mut out, "control-secondary-background-hover", on_surface_variant, 0x29);
    insert_alpha(&mut out, "control-secondary-background-active", on_surface_variant, 0x3d);
    insert_alpha(&mut out, "control-icon-only-background-hover", on_surface_variant, 0x29);
    insert_alpha(&mut out, "control-icon-only-background-active", on_surface_variant, 0x3d);
    insert_alpha(&mut out, "control-icon-only-border-hover", on_surface_variant, 0x33);
    insert_alpha(&mut out, "control-icon-only-border-active", on_surface_variant, 0x33);

    // Discord feedback tints are tone-40 palettes with alpha, not Material's
    // opaque error-container role.
    insert_alpha(&mut out, "background-feedback-critical", error, 0x14);
    insert_color(&mut out, "text-feedback-critical", scheme.error());
    insert_alpha(&mut out, "background-feedback-warning", warning, 0x14);
    insert_color(&mut out, "text-feedback-warning", scheme.tertiary());
    insert_color(&mut out, "icon-feedback-warning", scheme.tertiary());
    insert_color(&mut out, "red-400", error);
    insert_alpha(&mut out, "background-feedback-positive", scheme.tertiary_palette.tone(40), 0x14);
    insert_color(&mut out, "text-feedback-positive", scheme.tertiary());
    insert_color(&mut out, "control-critical-primary-background-default", error);
    insert_color(&mut out, "control-critical-primary-background-hover", error_hover);
    insert_color(&mut out, "badge-notification-background", error);
    insert_color(&mut out, "background-feedback-notification", error);

    if let Ok(mut cache) = OVERRIDE_CACHE
        .get_or_init(|| Mutex::new(None))
        .lock()
    {
        *cache = Some((cache_key, out.clone()));
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::Rgba;
    use material_colors::dynamic_color::Variant;

    fn fixed_prefs() -> Prefs {
        Prefs {
            accent_source: Some("custom".to_string()),
            accent_color: Some("#1b6ef3".to_string()),
            ..Prefs::default()
        }
    }

    fn brightness(value: &str) -> u32 {
        let raw = value.trim_start_matches('#');
        let red = u32::from_str_radix(&raw[0..2], 16).unwrap();
        let green = u32::from_str_radix(&raw[2..4], 16).unwrap();
        let blue = u32::from_str_radix(&raw[4..6], 16).unwrap();
        red + green + blue
    }

    #[test]
    fn parses_six_digit_hex() {
        assert_eq!(parse_hex("#6750a4").map(argb_to_u32), Some(0xff67_50a4));
        assert!(parse_hex("6750a").is_none());
    }

    #[test]
    fn auto_style_resolves_to_tonal_spot_colors() {
        let auto = PaletteStyle::Auto.scheme(GOOGLE_BLUE, true, None);
        let tonal = PaletteStyle::TonalSpot.scheme(GOOGLE_BLUE, true, None);
        assert_eq!(argb_to_u32(auto.primary()), argb_to_u32(tonal.primary()));
    }

    #[test]
    fn fidelity_uses_its_own_scheme_variant() {
        assert!(
            PaletteStyle::Fidelity.scheme(GOOGLE_BLUE, false, None).variant == Variant::Fidelity
        );
    }

    #[test]
    fn a_solid_image_extracts_its_color() {
        let mut image = RgbaImage::new(32, 32);
        for pixel in image.pixels_mut() {
            *pixel = Rgba([0xe8, 0x1a, 0x3c, 0xff]);
        }
        assert_eq!(argb_to_u32(extract_seed(&image)), 0xffe8_1a3c);
    }

    #[test]
    fn theme_parse_and_polarity_follow_discord_themes() {
        assert_eq!(DiscordTheme::parse("light"), DiscordTheme::Light);
        assert_eq!(DiscordTheme::parse("dynamic-light-compact"), DiscordTheme::Light);
        assert_eq!(DiscordTheme::parse("ash"), DiscordTheme::Ash);
        assert_eq!(DiscordTheme::parse("onyx"), DiscordTheme::Onyx);
        assert_eq!(DiscordTheme::parse("unknown"), DiscordTheme::Dark);
        assert!(!DiscordTheme::Light.is_dark());
        assert!(DiscordTheme::Ash.is_dark());
        assert!(DiscordTheme::Dark.is_dark());
        assert!(DiscordTheme::Onyx.is_dark());
    }

    #[test]
    fn dark_themes_never_keep_light_scheme_surfaces() {
        for theme in [DiscordTheme::Ash, DiscordTheme::Dark, DiscordTheme::Onyx] {
            let overrides = theme_overrides(&fixed_prefs(), theme);
            assert!(
                brightness(&overrides["text-default"]) > brightness(&overrides["chat-background-default"]),
                "{theme:?} should use light foreground on a dark surface"
            );
            assert!(
                brightness(&overrides["background-surface-highest"])
                    > brightness(&overrides["background-base-lowest"]),
                "{theme:?} should preserve elevated surfaces"
            );
        }
        let light = theme_overrides(&fixed_prefs(), DiscordTheme::Light);
        assert!(
            brightness(&light["text-default"]) < brightness(&light["chat-background-default"])
        );
    }

    #[test]
    fn surface_lightness_ladder_matches_selected_theme() {
        let mut chat = Vec::new();
        for theme in [
            DiscordTheme::Light,
            DiscordTheme::Ash,
            DiscordTheme::Dark,
            DiscordTheme::Onyx,
        ] {
            let overrides = theme_overrides(&fixed_prefs(), theme);
            assert!(
                brightness(&overrides["background-base-lowest"])
                    <= brightness(&overrides["background-base-low"])
            );
            assert!(
                brightness(&overrides["background-base-low"])
                    <= brightness(&overrides["background-surface-highest"])
            );
            chat.push(brightness(&overrides["chat-background-default"]));
        }
        assert!(chat[0] > chat[1]);
        assert!(chat[1] > chat[2]);
        assert!(chat[2] > chat[3]);
    }

    #[test]
    fn brand_fill_stays_tone_forty_while_brand_text_follows_scheme() {
        let dark = theme_overrides(&fixed_prefs(), DiscordTheme::Dark);
        assert!(
            brightness(&dark["control-primary-background-default"])
                < brightness(&dark["text-brand"])
        );
        assert!(
            brightness(&dark["control-primary-background-active"])
                < brightness(&dark["control-primary-background-hover"])
        );
        assert!(
            brightness(&dark["control-primary-background-hover"])
                < brightness(&dark["control-primary-background-default"])
        );
        let light = theme_overrides(&fixed_prefs(), DiscordTheme::Light);
        assert_eq!(
            light["control-primary-background-default"],
            light["text-brand"]
        );
    }

    #[test]
    fn feedback_and_override_values_are_well_formed() {
        let overrides = theme_overrides(&fixed_prefs(), DiscordTheme::Onyx);
        assert_eq!(overrides["background-feedback-critical"].len(), 9);
        assert!(!overrides.contains_key("primary-400"));
        assert!(!overrides.contains_key("primary-500"));
        assert!(overrides.contains_key("background-mod-normal"));
        assert!(overrides.contains_key("interactive-background-hover"));
        assert_ne!(overrides["control-brand-foreground"], "#6750a4");
        for (name, value) in &overrides {
            let raw = value.trim_start_matches('#');
            assert!(
                (raw.len() == 6 || raw.len() == 8)
                    && raw.bytes().all(|byte| byte.is_ascii_hexdigit()),
                "{name} has invalid color value {value}"
            );
        }
    }

    #[test]
    fn density_does_not_change_override_colors() {
        let cozy = theme_overrides(&fixed_prefs(), DiscordTheme::Onyx);
        let compact = theme_overrides(
            &Prefs {
                message_display: Some("compact".to_string()),
                ..fixed_prefs()
            },
            DiscordTheme::Onyx,
        );
        assert_eq!(cozy, compact);
    }
}
