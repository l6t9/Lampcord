use crate::svg_icon;
use std::fmt as std_fmt;
use std::rc;
use std::sync::OnceLock;

type Resolver = Box<dyn Fn(&str) -> Option<&'static str> + Send + Sync>;

static RESOLVER: OnceLock<Resolver> = OnceLock::new();

pub fn install_resolver(
    resolver: impl Fn(&str) -> Option<&'static str> + Send + Sync + 'static,
) -> bool {
    RESOLVER.set(Box::new(resolver)).is_ok()
}

static SVG_RESOLVER: OnceLock<Resolver> = OnceLock::new();

pub fn install_svg_resolver(
    resolver: impl Fn(&str) -> Option<&'static str> + Send + Sync + 'static,
) -> bool {
    SVG_RESOLVER.set(Box::new(resolver)).is_ok()
}

type RasterResolver = Box<dyn Fn(&str) -> Option<rc::Rc<svg_icon::ParsedSvg>>>;

thread_local! {
    static RASTER_RESOLVER: std::cell::RefCell<Option<RasterResolver>> =
        const { std::cell::RefCell::new(None) };
}

/// Installed by the desktop shell for ThemesPlus-style iconpacks. Bitmaps win
/// over Discord's bundled vector art for named icons only.
pub fn install_raster_resolver(
    resolver: impl Fn(&str) -> Option<rc::Rc<svg_icon::ParsedSvg>> + 'static,
) -> bool {
    RASTER_RESOLVER.with(|slot| {
        let mut slot = slot.borrow_mut();
        if slot.is_some() {
            return false;
        }
        *slot = Some(Box::new(resolver));
        true
    })
}

/// Look up a bitmap override for a generated icon handle. Widgets call this on
/// every paint: pack images arrive asynchronously, so an icon built before its
/// file has downloaded still needs to switch over once the decode finishes.
pub fn resolve_raster(name: &str) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
    RASTER_RESOLVER.with(|slot| {
        slot.borrow()
            .as_ref()
            .and_then(|resolve| resolve(name))
    })
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Icon {
    Named(&'static str),

    Local(&'static str),
}

impl Icon {
    pub fn path(&self) -> &'static str {
        match self {
            Icon::Local(data) => data,
            Icon::Named(name) => RESOLVER
                .get()
                .and_then(|resolve| resolve(name))
                .unwrap_or(""),
        }
    }
}

impl Icon {
    pub fn svg(&self) -> Option<&'static str> {
        match self {
            Icon::Local(_) => None,
            Icon::Named(name) => SVG_RESOLVER.get().and_then(|resolve| resolve(name)),
        }
    }
}

impl std_fmt::Display for Icon {
    fn fmt(&self, f: &mut std_fmt::Formatter<'_>) -> std_fmt::Result {
        f.write_str(self.path())
    }
}

impl AsRef<str> for Icon {
    fn as_ref(&self) -> &str {
        self.path()
    }
}

impl From<Icon> for String {
    fn from(icon: Icon) -> String {
        icon.path().to_string()
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum IconSpec {
    Handle(Icon),
    Path(String),

    Svg(String),
}

impl From<Icon> for IconSpec {
    fn from(icon: Icon) -> Self {
        IconSpec::Handle(icon)
    }
}

impl From<String> for IconSpec {
    fn from(path: String) -> Self {
        IconSpec::Path(path)
    }
}

impl From<&str> for IconSpec {
    fn from(path: &str) -> Self {
        IconSpec::Path(path.to_string())
    }
}

pub trait IconPath {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>>;

    /// Generated handle name when this icon can be replaced by a bitmap pack.
    fn raster_name(&self) -> Option<&'static str> {
        None
    }

    /// The bundled vector art, without any bitmap override. Widgets keep this
    /// as a fallback and re-check `resolve_raster` on every paint.
    fn vector_art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        self.art()
    }
}

impl IconPath for Icon {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        if let Some(raster) = self.raster_name().and_then(resolve_raster) {
            return Some(raster);
        }
        self.vector_art()
    }

    fn raster_name(&self) -> Option<&'static str> {
        match self {
            Icon::Named(name) => Some(name),
            Icon::Local(_) => None,
        }
    }

    fn vector_art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        match self.svg() {
            Some(svg) => svg_icon::parse(svg),
            None => svg_icon::from_path_data(self.path()),
        }
    }
}

impl IconPath for &Icon {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        (*self).art()
    }

    fn raster_name(&self) -> Option<&'static str> {
        (*self).raster_name()
    }

    fn vector_art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        (*self).vector_art()
    }
}

impl IconPath for IconSpec {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        match self {
            IconSpec::Handle(icon) => icon.art(),
            IconSpec::Path(path) => svg_icon::from_path_data(path),
            IconSpec::Svg(svg) => svg_icon::parse(svg),
        }
    }

    fn raster_name(&self) -> Option<&'static str> {
        match self {
            IconSpec::Handle(icon) => icon.raster_name(),
            _ => None,
        }
    }

    fn vector_art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        match self {
            IconSpec::Handle(icon) => icon.vector_art(),
            IconSpec::Path(path) => svg_icon::from_path_data(path),
            IconSpec::Svg(svg) => svg_icon::parse(svg),
        }
    }
}

impl IconPath for &IconSpec {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        (*self).art()
    }

    fn raster_name(&self) -> Option<&'static str> {
        (*self).raster_name()
    }

    fn vector_art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        (*self).vector_art()
    }
}

impl IconPath for &str {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        svg_icon::from_path_data(self)
    }
}

impl IconPath for String {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        svg_icon::from_path_data(self)
    }
}

impl IconPath for &String {
    fn art(&self) -> Option<rc::Rc<svg_icon::ParsedSvg>> {
        svg_icon::from_path_data(self)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn local_icons_need_no_resolver_and_named_ones_degrade_to_empty() {
        assert_eq!(Icon::Local("M0 0h24").path(), "M0 0h24");
        assert_eq!(Icon::Named("icon/unknown").path(), "");
        assert_eq!(String::from(Icon::Local("M2 2")), "M2 2");
    }

    #[test]
    fn raster_resolver_only_replaces_named_icons() {
        let mut surface = skia_safe::surfaces::raster_n32_premul((1, 1)).expect("surface");
        let bitmap = rc::Rc::new(svg_icon::ParsedSvg::raster(rc::Rc::new(
            surface.image_snapshot(),
        )));
        let override_art = bitmap.clone();
        // The resolver is a one-shot thread-local; sequential test runs may
        // already have installed one, and both tests use the same handle.
        let _ = install_raster_resolver(move |name| {
            (name == "icon/BellIcon").then(|| override_art.clone())
        });

        let named = Icon::Named("icon/BellIcon")
            .art()
            .expect("bitmap icon");
        assert!(named.image.is_some());
        assert_eq!(named.width, 1.0);

        let local = Icon::Local("M0 0h1v1h-1Z").art().expect("vector icon");
        assert!(local.image.is_none());
        assert!(!local.parts.is_empty());
    }

    #[test]
    fn named_icons_keep_a_vector_fallback_while_the_resolver_changes() {
        let named = Icon::Named("icon/BellIcon");
        let mut surface = skia_safe::surfaces::raster_n32_premul((1, 1)).expect("surface");
        let bitmap = rc::Rc::new(svg_icon::ParsedSvg::raster(rc::Rc::new(
            surface.image_snapshot(),
        )));
        let _ = install_raster_resolver(move |_| Some(bitmap.clone()));

        assert_eq!(named.raster_name(), Some("icon/BellIcon"));
        assert!(named.art().expect("bitmap").image.is_some());
        assert!(resolve_raster("icon/BellIcon").is_some());

        // Widgets paint this instead while a pack file is still downloading.
        let fallback = named.vector_art().expect("vector fallback");
        assert!(fallback.image.is_none());
        assert!(!fallback.parts.is_empty());

        let spec = IconSpec::Handle(Icon::Named("icon/BellIcon"));
        assert_eq!(spec.raster_name(), Some("icon/BellIcon"));
        assert!(spec.vector_art().expect("spec fallback").image.is_none());
    }
}
