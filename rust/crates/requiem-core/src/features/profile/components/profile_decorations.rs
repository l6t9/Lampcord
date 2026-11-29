use serde_json::Value;
use skia_safe::{Canvas, Image, Paint, Rect};
use std::collections::HashSet;
use taffy::{AvailableSpace, Size};

use requiem_ui::components::div;
use requiem_ui::node::Node;
use requiem_ui::style::ComputedStyle;
use requiem_ui::widget::primitives::{ImageWidget, draw_image_filtered};
use requiem_ui::widget::{AbsoluteRect, Widget};

use crate::config::BackendConfig;
use crate::images::ImageCache;
use crate::models::user_profile::{ProfileMeta, UserProfile};
use crate::query::QueryClient;
use crate::rest::endpoints::users;
use crate::rest::{HttpClient, RestError};
use crate::ui::classes::profile_popout as cls;
use crate::ui::emoji_anim::AnimatedUrlWidget;
use crate::utils::prefs;

const COLLECTIBLE_TYPE_EFFECT: i64 = 1;
const COLLECTIBLE_TYPE_FRAME: i64 = 3;
const DEFAULT_FRAME_INNER_WIDTH: i64 = 1200;

/// Discord frames are decorative borders around the whole card, not part of
/// its flow. The whole overlay is absolute, so it can hang past the card
/// without changing the card's measured height.
const PROFILE_FRAMES_ENABLED: bool = true;

/// Geometry for one frame on one surface, derived from the shop product's
/// design canvas and overflow numbers (the same values the mobile client
/// uses). All lengths are in layout pixels.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct FrameMetrics {
    pub side: f32,
    pub over_top: f32,
    pub over_bottom: f32,
    pub rail_top: f32,
    pub omit_bottom: bool,
}

impl FrameMetrics {
    fn from_item(item: &Value, card_width: f32, rail_top: f32, omit_bottom: bool) -> Self {
        let number = |first: &str, second: &str, default: i64| {
            as_i64(item.get(first).or_else(|| item.get(second)))
                .unwrap_or(default)
                .max(0) as f32
        };
        let inner_width = number("inner_width", "innerWidth", DEFAULT_FRAME_INNER_WIDTH).max(1.0);
        let scale = card_width / inner_width;
        Self {
            side: number("overflow_horizontal", "overflowHorizontal", 0) * scale,
            over_top: number("overflow_top", "overflowTop", 0) * scale,
            over_bottom: number("overflow_bottom", "overflowBottom", 0) * scale,
            rail_top,
            omit_bottom,
        }
    }

    /// Frames that omit their foot must still have an area that ends at the
    /// card bottom; the negative bottom inset is what paints below the footer.
    fn bottom_inset(&self) -> f32 {
        if self.omit_bottom {
            0.0
        } else {
            self.over_bottom
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum FrameAnchor {
    Top,
    Center,
    Bottom,
}

impl FrameAnchor {
    fn parse(raw: Option<&str>) -> Self {
        let normalized = raw.map(str::trim).map(str::to_ascii_lowercase);
        match normalized.as_deref() {
            Some("1") | Some("bottom") => Self::Bottom,
            Some("2") | Some("center") | Some("middle") => Self::Center,
            _ => Self::Top,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq)]
struct FrameLayerMeta {
    id: String,
    anchor: FrameAnchor,
    rail: bool,
    front: bool,
}

/// One decoded still of a profile frame, with the geometry Discord gives it.
struct LoadedFrameLayer {
    image: Image,
    meta: FrameLayerMeta,
}

fn meta_sku(meta: Option<&ProfileMeta>, kind: i64) -> Option<String> {
    let meta = meta?;
    let direct = if kind == COLLECTIBLE_TYPE_EFFECT {
        meta.profile_effect
            .as_ref()
            .and_then(|effect| effect.sku_id.as_deref())
    } else {
        meta.profile_frame
            .as_ref()
            .and_then(|frame| frame.sku_id.as_deref())
    };
    if let Some(sku) = direct.filter(|sku| !sku.trim().is_empty()) {
        return Some(sku.to_string());
    }
    meta.collectibles
        .as_ref()?
        .iter()
        .find(|item| item.kind == Some(kind as u8))
        .and_then(|item| item.sku_id.as_deref())
        .filter(|sku| !sku.trim().is_empty())
        .map(str::to_string)
}

/// Guild cosmetics win over the user's own, matching the mobile client.
pub fn effect_sku(profile: &UserProfile) -> Option<String> {
    meta_sku(profile.guild_member_profile.as_ref(), COLLECTIBLE_TYPE_EFFECT)
        .or_else(|| meta_sku(profile.user_profile.as_ref(), COLLECTIBLE_TYPE_EFFECT))
}

pub fn frame_sku(profile: &UserProfile) -> Option<String> {
    meta_sku(profile.guild_member_profile.as_ref(), COLLECTIBLE_TYPE_FRAME)
        .or_else(|| meta_sku(profile.user_profile.as_ref(), COLLECTIBLE_TYPE_FRAME))
}

fn load_product(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    sku: &str,
) -> Option<Value> {
    let key = format!("collectible-product:{sku}");
    if let Some(http) = http {
        let http = http.clone();
        let owned = sku.to_string();
        let result = queries.query_default::<Value, _, RestError>(&key, move || async move {
            users::get_collectible_product(&http, &owned).await
        });
        result.data.as_deref().cloned()
    } else {
        queries.peek::<Value>(&key).as_deref().cloned()
    }
}

fn as_i64(value: Option<&Value>) -> Option<i64> {
    match value? {
        Value::Number(number) => number.as_i64(),
        Value::String(text) => text.parse().ok(),
        _ => None,
    }
}

fn as_text(value: Option<&Value>) -> Option<&str> {
    value
        .and_then(Value::as_str)
        .filter(|text| !text.trim().is_empty() && *text != "null")
}

fn as_bool(value: Option<&Value>) -> bool {
    matches!(value, Some(Value::Bool(true)))
        || as_text(value).is_some_and(|text| {
            text.eq_ignore_ascii_case("true") || text.trim() == "1"
        })
}

fn item_of_kind(product: &Value, kind: i64) -> Option<&Value> {
    product
        .get("items")?
        .as_array()?
        .iter()
        .find(|item| as_i64(item.get("type")) == Some(kind))
}

fn frame_item(product: &Value) -> Option<&Value> {
    item_of_kind(product, COLLECTIBLE_TYPE_FRAME).or_else(|| {
        product
            .get("items")?
            .as_array()?
            .iter()
            .find(|item| {
                item.get("layers")
                    .and_then(Value::as_array)
                    .is_some_and(|layers| !layers.is_empty())
            })
    })
}

/// Discord's frame layers: `{id, anchor, order, type, responsive}` plus the
/// product's `{inner_width, overflow_*}` metrics. This mirrors the mobile
/// client's parser so both surfaces draw the same frame.
fn parse_frame_layers(item: &Value) -> Vec<FrameLayerMeta> {
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for layer in item
        .get("layers")
        .and_then(Value::as_array)
        .into_iter()
        .flatten()
    {
        let Some(id) = as_text(layer.get("id")) else {
            continue;
        };
        if !seen.insert(id.to_string()) {
            continue;
        }
        let anchor = FrameAnchor::parse(as_text(layer.get("anchor")));
        let kind = as_text(layer.get("type").or_else(|| layer.get("layer_type")));
        let order = as_text(layer.get("order"))
            .map(str::to_ascii_lowercase)
            .unwrap_or_default();
        out.push(FrameLayerMeta {
            id: id.to_string(),
            rail: as_bool(layer.get("responsive"))
                || kind.is_some_and(|kind| kind.eq_ignore_ascii_case("rail"))
                || anchor == FrameAnchor::Center,
            front: order == "front" || order == "0",
            anchor,
        });
    }
    out
}

fn load_frame(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    profile: &UserProfile,
    card_width: f32,
    rail_top: f32,
    omit_bottom: bool,
) -> Option<(FrameMetrics, Vec<FrameLayerMeta>)> {
    let sku = frame_sku(profile)?;
    let product = load_product(queries, http, &sku)?;
    let item = frame_item(&product)?;
    Some((
        FrameMetrics::from_item(item, card_width, rail_top, omit_bottom),
        parse_frame_layers(item),
    ))
}

fn media_url(backend: &BackendConfig, raw: &str) -> String {
    let raw = raw.trim();
    if raw.starts_with("http://") || raw.starts_with("https://") {
        raw.to_string()
    } else if let Some(rest) = raw.strip_prefix("//") {
        format!("https://{rest}")
    } else {
        format!(
            "{}/{}",
            backend.cdn_base_url.trim_end_matches('/'),
            raw.trim_start_matches('/')
        )
    }
}

fn image_node(image: Image, class: &'static str) -> Node {
    Node::new("div", ImageWidget::new(Some(image)).with_cover_centered()).class(class)
}

/// The collectible nameplate shown behind account and row surfaces at 40% opacity.
pub fn nameplate_node(
    asset: Option<&str>,
    sku: Option<&str>,
    images: &ImageCache,
    backend: &BackendConfig,
    class: &'static str,
) -> Option<Node> {
    if !prefs::show_nameplates() {
        return None;
    }
    if let Some(sku) = sku.filter(|sku| !sku.is_empty()) {
        let still = backend.collectible_asset_url(sku, "static");
        let animated = backend.collectible_asset_url(sku, "animated");
        return Some(
            Node::new(
                "div",
                AnimatedUrlWidget::new(images, &still, &animated).frame_edge(256),
            )
            .class(class),
        );
    }
    let asset = asset?;
    let image = images.get_or_decode_image(&backend.nameplate_url(asset))?;
    Some(image_node(image, class))
}

/// A single still of a profile frame. Its box is the whole frame surface, so
/// the layer can hang past the card without changing the card's measured size.
pub struct ProfileFrameLayerWidget {
    image: Image,
    meta: FrameLayerMeta,
    metrics: FrameMetrics,
}

impl Widget for ProfileFrameLayerWidget {
    fn debug_props(&self) -> Vec<(&'static str, String)> {
        vec![
            ("frame-anchor", format!("{:?}", self.meta.anchor)),
            ("frame-rail", self.meta.rail.to_string()),
            ("frame-layer", if self.meta.front { "front" } else { "back" }.into()),
        ]
    }

    fn measure(
        &self,
        _known_dimensions: Size<Option<f32>>,
        _available_space: Size<AvailableSpace>,
    ) -> Size<f32> {
        Size::ZERO
    }

    fn paint(&self, canvas: &Canvas, rect: AbsoluteRect, _style: &ComputedStyle) {
        if self.metrics.omit_bottom && self.meta.anchor == FrameAnchor::Bottom {
            return;
        }
        let source_width = self.image.width() as f32;
        let source_height = self.image.height() as f32;
        if source_width <= 0.0 || source_height <= 0.0 || rect.width <= 0.0 {
            return;
        }
        let art_height = rect.width * source_height / source_width;
        if art_height <= 0.0 {
            return;
        }

        // The frame surface starts `over_top` above the card and ends
        // `over_bottom` below it. Rails begin at the banner rather than the
        // card top; staples hang past whichever end they are anchored to.
        let y = if self.meta.anchor == FrameAnchor::Bottom {
            rect.y + rect.height - art_height
        } else if self.meta.rail {
            rect.y + self.metrics.over_top + self.metrics.rail_top
        } else {
            rect.y
        };
        let mut paint = Paint::default();
        paint.set_anti_alias(true);
        // Frame art is intentionally allowed to overhang its layer, but never
        // past the layer/card bounds. Clip explicitly as a second guard in
        // addition to `overflow: hidden` on `.profile-frame-area`.
        canvas.save();
        canvas.clip_rect(
            Rect::from_xywh(rect.x, rect.y, rect.width, rect.height),
            None,
            true,
        );
        draw_image_filtered(
            canvas,
            &self.image,
            None,
            Rect::from_xywh(rect.x, y, rect.width, art_height),
            &paint,
        );
        canvas.restore();
    }
}

/// Static effects that play over the card. On Skia desktop an animated effect
/// is rendered as its first frame.
pub fn effect_layers(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    profile: &UserProfile,
    images: &ImageCache,
    backend: &BackendConfig,
) -> Vec<Node> {
    let mut out = Vec::new();
    if !prefs::show_profile_effects() {
        return out;
    }
    let Some(product) = effect_sku(profile)
        .as_deref()
        .and_then(|sku| load_product(queries, http, sku))
    else {
        return out;
    };
    let Some(item) = item_of_kind(&product, COLLECTIBLE_TYPE_EFFECT) else {
        return out;
    };
    let source = as_text(item.get("reducedMotionSrc"))
        .or_else(|| as_text(item.get("reduced_motion_src")))
        .or_else(|| as_text(item.get("staticFrameSrc")))
        .or_else(|| as_text(item.get("static_frame_src")))
        .or_else(|| {
            item.get("effects")?
                .as_array()?
                .first()?
                .get("src")
                .and_then(Value::as_str)
        });
    if let Some(image) = source
        .map(|url| media_url(backend, url))
        .and_then(|url| images.get_or_decode_image(&url))
    {
        out.push(image_node(image, cls::PROFILE_EFFECT));
    }
    out
}

/// The back and front halves of a profile frame. Both are absolute siblings of
/// the card: the back sits under the surface and the front over its content,
/// while neither contributes to the card's intrinsic height.
pub fn frame_area_nodes(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    profile: &UserProfile,
    images: &ImageCache,
    backend: &BackendConfig,
    card_width: f32,
    rail_top: f32,
    omit_bottom: bool,
) -> Option<(Node, Node)> {
    if !PROFILE_FRAMES_ENABLED || !prefs::show_profile_frames() {
        return None;
    }
    let (metrics, layers) =
        load_frame(queries, http, profile, card_width, rail_top, omit_bottom)?;
    let sku = frame_sku(profile)?;
    let layers: Vec<LoadedFrameLayer> = layers
        .into_iter()
        .filter_map(|meta| {
            let image = images
                .get_or_decode_image(&backend.collectible_media_url(&sku, &meta.id))?;
            Some(LoadedFrameLayer { image, meta })
        })
        .collect();
    if layers.is_empty() {
        return None;
    }

    let mut back = Vec::new();
    let mut front = Vec::new();
    for layer in layers {
        let is_front = layer.meta.front;
        let node = Node::new(
            "div",
            ProfileFrameLayerWidget {
                image: layer.image,
                meta: layer.meta,
                metrics,
            },
        )
        .class(cls::PROFILE_FRAME_LAYER)
        .style("position: absolute; inset: 0px;");
        if is_front {
            front.push(node);
        } else {
            back.push(node);
        }
    }

    let area_style = format!(
        "left: -{}px; right: -{}px; top: -{}px; bottom: -{}px;",
        metrics.side,
        metrics.side,
        metrics.over_top,
        metrics.bottom_inset()
    );
    let back_area = div()
        .class(cls::PROFILE_FRAME_AREA)
        .class(cls::PROFILE_FRAME_BACK)
        .style(&area_style)
        .children(back);
    let front_area = div()
        .class(cls::PROFILE_FRAME_AREA)
        .class(cls::PROFILE_FRAME_FRONT)
        .style(&area_style)
        .children(front);
    Some((back_area, front_area))
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn a_frame_reads_each_layers_anchor_rail_and_front_flag() {
        let item = json!({
            "layers": [
                { "id": "1", "anchor": "2", "order": "back", "type": "border" },
                { "id": "2", "anchor": "1", "order": "front", "responsive": true },
                { "id": "3", "anchor": "top", "order": "0", "type": "staple" },
                { "id": "3", "anchor": "top", "order": "front" },
            ],
        });
        assert_eq!(
            parse_frame_layers(&item),
            vec![
                FrameLayerMeta {
                    id: "1".into(),
                    anchor: FrameAnchor::Center,
                    rail: true,
                    front: false,
                },
                FrameLayerMeta {
                    id: "2".into(),
                    anchor: FrameAnchor::Bottom,
                    rail: true,
                    front: true,
                },
                FrameLayerMeta {
                    id: "3".into(),
                    anchor: FrameAnchor::Top,
                    rail: false,
                    front: true,
                },
            ]
        );
    }

    #[test]
    fn frame_metrics_scale_the_shop_overflow_to_the_card() {
        let item = json!({
            "inner_width": 1200,
            "overflow_top": 304,
            "overflow_bottom": 212,
            "overflow_horizontal": 56,
        });
        let metrics = FrameMetrics::from_item(&item, 296.0, 105.0, false);
        assert!(!metrics.omit_bottom);
        assert_eq!(metrics.rail_top, 105.0);
        assert!((metrics.over_top - 74.99).abs() < 0.05);
        assert!((metrics.over_bottom - 52.29).abs() < 0.05);
        assert!((metrics.side - 13.81).abs() < 0.05);

        assert!((metrics.bottom_inset() - 52.29).abs() < 0.05);

        let full = FrameMetrics::from_item(&item, 400.0, 140.0, true);
        assert!(full.omit_bottom);
        assert_eq!(full.rail_top, 140.0);
        assert!((full.over_top - 101.33).abs() < 0.05);
        assert_eq!(full.bottom_inset(), 0.0);
        assert!((full.side - metrics.side * (400.0 / 296.0) as f32).abs() < 0.05);
    }
}
