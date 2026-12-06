//! ThemesPlus-compatible iconpacks.
//!
//! The catalog is a checked-in copy of ThemesPlus' `iconpacks/list.json`. Each
//! pack stores bitmaps at
//! `<load>/design/components/Icon/native/redesign/generated/images/<Name><suffix>.png`,
//! using Discord's icon asset names. Requiem's generated `Icon::Named` handles
//! ask this module for a bitmap through requiem-ui's raster resolver, so every
//! named icon in the app picks up the selected pack without per-widget wiring.

use std::cell::RefCell;
use std::collections::HashMap;
use std::rc::Rc;
use std::sync::OnceLock;

use requiem_ui::paint;
use requiem_ui::svg_icon::ParsedSvg;

use super::super::images::ImageCache;

const LIST: &str = include_str!("iconpacks.json");
const ICON_PATH: &str = "design/components/Icon/native/redesign/generated/images/";

#[derive(Clone, Debug, serde::Deserialize)]
struct PackList {
    list: Vec<IconPack>,
}

#[derive(Clone, Debug, serde::Deserialize)]
pub struct IconPack {
    pub id: String,
    pub name: String,
    pub description: String,
    #[serde(default)]
    pub suffix: String,
    #[serde(default)]
    pub load: String,
}

thread_local! {
    static SELECTED: RefCell<Option<String>> = const { RefCell::new(None) };
    static CACHE: RefCell<Option<ImageCache>> = const { RefCell::new(None) };
    static ART: RefCell<HashMap<String, Rc<ParsedSvg>>> = RefCell::new(HashMap::new());
}

static CATALOG: OnceLock<Vec<IconPack>> = OnceLock::new();

fn catalog() -> &'static [IconPack] {
    CATALOG
        .get_or_init(|| {
            let mut list = vec![IconPack {
                id: "material".to_string(),
                name: "Material".to_string(),
                description: "Google Material Symbols".to_string(),
                suffix: String::new(),
                load: String::new(),
            }];
            list.extend(
                serde_json::from_str::<PackList>(LIST)
                    .expect("the checked-in iconpack list is valid JSON")
                    .list,
            );
            list
        })
        .as_slice()
}

pub fn packs() -> &'static [IconPack] {
    catalog()
}

pub fn find(id: Option<&str>) -> Option<&'static IconPack> {
    let id = id?;
    catalog().iter().find(|pack| pack.id == id)
}

pub fn selected() -> Option<String> {
    SELECTED.with(|slot| slot.borrow().clone())
}

pub fn selected_pack() -> Option<&'static IconPack> {
    let id = selected()?;
    find(Some(&id))
}

pub fn is_discord() -> bool {
    selected().is_none()
}

/// Choose an iconpack by catalog id. `None` restores Discord's vector icons.
pub fn select(id: Option<&str>) {
    let next = find(id).map(|pack| pack.id.clone());
    let changed = SELECTED.with(|slot| {
        let mut slot = slot.borrow_mut();
        let changed = *slot != next;
        *slot = next;
        changed
    });
    if changed {
        ART.with(|slot| slot.borrow_mut().clear());
        paint::request_repaint();
    }
}

/// Installed once by the desktop shell. The cache is shared with avatars and
/// attachments, so icon requests dedupe and decode on the same runtime.
pub fn install(images: Option<ImageCache>) {
    CACHE.with(|slot| *slot.borrow_mut() = images);
    requiem_ui::icon_handle::install_raster_resolver(|name| raster(name));
}

fn raster(name: &str) -> Option<Rc<ParsedSvg>> {
    let pack = selected_pack()?;
    if pack.id == "material" {
        let asset = icon_file(name)?;
        let key = format!("material:{asset}");
        if let Some(art) = ART.with(|slot| slot.borrow().get(&key).cloned()) {
            return Some(art);
        }
        let path = crate::utils::material_icons::resolve(asset)?;
        let svg = format!(
            "<svg width=\"24\" height=\"24\" viewBox=\"0 0 960 960\"><g transform=\"translate(0 960)\"><path d=\"{path}\"/></g></svg>"
        );
        let art = requiem_ui::svg_icon::parse_tinted(&svg)?;
        ART.with(|slot| slot.borrow_mut().insert(key, art.clone()));
        return Some(art);
    }
    let url = icon_url(pack, name)?;
    if let Some(art) = ART.with(|slot| slot.borrow().get(&url).cloned()) {
        return Some(art);
    }
    let image = CACHE.with(|slot| {
        slot.borrow()
            .as_ref()?
            .get_or_decode_image_capped(&url, 128)
    })?;
    let art = Rc::new(ParsedSvg::raster(Rc::new(image)));
    ART.with(|slot| slot.borrow_mut().insert(url, art.clone()));
    Some(art)
}

/// Resolve a generated icon handle to the Discord asset name used by packs.
/// Handles that only exist in Requiem (window controls, voice pings, and a few
/// custom glyphs) have no pack counterpart, so they keep their vector art.
fn icon_file(name: &str) -> Option<&str> {
    let raw = name.strip_prefix("icon/").unwrap_or(name);
    Some(match raw {
        "arrow_up_right" => "ArrowAngleRightUpIcon",
        "channel_forum" => "ForumIcon",
        "channel_forum_lock" => "ForumLockIcon",
        "channel_text_lock" => "TextLockIcon",
        "channel_voice_lock" => "VoiceLockIcon",
        "checkmark_small" => "CheckmarkSmallIcon",
        "double_checkmark" => "DoubleCheckmarkIcon",
        "keybind_arrow" => "ArrowSmallRightIcon",
        "person_shield" => "ShieldUserIcon",
        "server_deafen" => "HeadphonesSlashIcon",
        "server_mute" => "MicrophoneSlashIcon",
        "slash_box" => "SlashBoxIcon",
        "ThreadSpine" => "ThreadIcon",
        other if other.ends_with("Icon") => other,
        _ => return None,
    })
}

fn icon_url(pack: &IconPack, name: &str) -> Option<String> {
    if pack.load.is_empty() {
        return None;
    }
    let file = icon_file(name)?;
    Some(format!(
        "{}{}{file}{}.png",
        pack.load, ICON_PATH, pack.suffix
    ))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn catalog_contains_the_themesplus_packs() {
        assert_eq!(packs().len(), 11);
        assert!(find(Some("solar")).is_some());
        assert!(find(Some("rosiecord-plumpy")).is_some());
    }

    #[test]
    fn icon_names_follow_the_discord_icon_tree() {
        let pack = find(Some("solar")).expect("solar");
        assert_eq!(
            icon_url(pack, "icon/BellIcon").as_deref(),
            Some("https://raw.githubusercontent.com/mudrhiod/discord-iconpacks/master/plus/solar/design/components/Icon/native/redesign/generated/images/BellIcon.png")
        );
        assert_eq!(
            icon_url(pack, "icon/checkmark_small").as_deref(),
            Some("https://raw.githubusercontent.com/mudrhiod/discord-iconpacks/master/plus/solar/design/components/Icon/native/redesign/generated/images/CheckmarkSmallIcon.png")
        );
    }

    #[test]
    fn ios_style_suffix_goes_after_the_icon_name() {
        let pack = find(Some("rosiecord-iconsax")).expect("iconsax");
        assert!(icon_url(pack, "icon/BellIcon")
            .expect("url")
            .ends_with("BellIcon@2x.png"));
    }

    #[test]
    fn custom_handles_without_a_pack_asset_keep_vector_art() {
        let pack = find(Some("solar")).expect("solar");
        assert_eq!(icon_url(pack, "icon/win_close"), None);
        assert_eq!(icon_url(pack, "icon/discord_status"), None);
    }
}
