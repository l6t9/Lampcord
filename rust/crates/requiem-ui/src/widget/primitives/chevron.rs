use crate::colors;
use crate::icon_handle;
use crate::paint;
use crate::svg_icon;
use std::cell::RefCell;
use std::collections::HashMap;
use std::rc;
use std::time::{Duration, Instant};

use skia_safe::{Canvas, Color};

use crate::style::ComputedStyle;
use crate::widget::anim::{ease_out, lerp};
use crate::widget::{AbsoluteRect, Widget};

pub struct ChevronWidget {
    art: Option<rc::Rc<svg_icon::ParsedSvg>>,
    raster_name: Option<&'static str>,
    color: Color,
    hover_color: Option<Color>,
    open: bool,
    from_open: bool,
    opened_at: Instant,
    identity: Option<String>,
    motion_identity: Option<String>,
    direction: ChevronDirection,
}

struct Flip {
    opened_at: Instant,

    alive: u32,

    gone_at: Option<Instant>,
}

#[derive(Clone, Copy)]
struct Motion {
    from_open: bool,
    open: bool,
    changed_at: Instant,
}

thread_local! {
    static FLIPS: RefCell<HashMap<String, Flip>> = RefCell::new(HashMap::new());
    static MOTIONS: RefCell<HashMap<String, Motion>> = RefCell::new(HashMap::new());
}

const REBUILD_GRACE: Duration = Duration::from_millis(150);

const DURATION_SECS: f32 = 0.2;

#[derive(Clone, Copy)]
enum ChevronDirection {
    DownToRight,
    DownToUp,
}

impl ChevronDirection {
    fn rotation(self, open: bool) -> f32 {
        match self {
            Self::DownToRight => if open { 0.0 } else { -90.0 },
            Self::DownToUp => if open { 180.0 } else { 0.0 },
        }
    }
}

fn motion_scale(motion: Motion, now: Instant, direction: ChevronDirection) -> (f32, bool) {
    let elapsed = now.saturating_duration_since(motion.changed_at).as_secs_f32();
    let t = (elapsed / DURATION_SECS).clamp(0.0, 1.0);
    (
        lerp(
            direction.rotation(motion.from_open),
            direction.rotation(motion.open),
            ease_out(t),
        ),
        t < 1.0,
    )
}

impl ChevronWidget {
    pub fn new(icon: impl icon_handle::IconPath, color: Color, open: bool) -> Self {
        Self {
            raster_name: icon.raster_name(),
            art: icon.vector_art().or_else(|| icon.art()),
            color,
            hover_color: None,
            open,
            from_open: false,
            opened_at: Instant::now(),
            identity: None,
            motion_identity: None,
            direction: ChevronDirection::DownToRight,
        }
    }

    pub fn with_down_to_up(mut self) -> Self {
        self.direction = ChevronDirection::DownToUp;
        self
    }

    pub fn animated(
        icon: impl icon_handle::IconPath,
        color: Color,
        open: bool,
        identity: impl Into<String>,
    ) -> Self {
        let identity = identity.into();
        let motion = MOTIONS.with(|motions| {
            let mut motions = motions.borrow_mut();
            let now = Instant::now();
            let entry = motions
                .entry(identity.clone())
                .or_insert(Motion {
                    from_open: false,
                    open,
                    changed_at: now,
                });
            if entry.open != open {
                let current = motion_scale(*entry, now, ChevronDirection::DownToRight).0;
                entry.from_open = current > -45.0;
                entry.open = open;
                entry.changed_at = now;
            }
            *entry
        });
        Self {
            raster_name: icon.raster_name(),
            art: icon.vector_art().or_else(|| icon.art()),
            color,
            hover_color: None,
            open,
            from_open: motion.from_open,
            opened_at: motion.changed_at,
            identity: None,
            motion_identity: Some(identity),
            direction: ChevronDirection::DownToRight,
        }
    }

    pub fn with_hover_color(mut self, hover_color: Color) -> Self {
        self.hover_color = Some(hover_color);
        self
    }

    pub fn set_open(&mut self, open: bool) {
        if open != self.open {
            self.from_open = self.open;
            self.open = open;
            self.opened_at = Instant::now();
        }
    }
}

impl Drop for ChevronWidget {
    fn drop(&mut self) {
        let Some(identity) = &self.identity else {
            return;
        };
        let _ = FLIPS.try_with(|flips| {
            if let Some(flip) = flips.borrow_mut().get_mut(identity) {
                flip.alive = flip.alive.saturating_sub(1);
                if flip.alive == 0 {
                    flip.gone_at = Some(Instant::now());
                }
            }
        });
    }
}

impl Widget for ChevronWidget {
    fn identify(&mut self, identity: &str) {
        if self.motion_identity.is_some() {
            return;
        }
        if !self.open || self.identity.is_some() {
            return;
        }
        self.identity = Some(identity.to_string());
        FLIPS.with(|flips| {
            let mut flips = flips.borrow_mut();
            let flip = flips.entry(identity.to_string()).or_insert(Flip {
                opened_at: self.opened_at,
                alive: 0,
                gone_at: None,
            });
            let continuing = flip.alive > 0
                || flip
                    .gone_at
                    .is_some_and(|gone| gone.elapsed() < REBUILD_GRACE);
            if continuing {
                self.opened_at = flip.opened_at;
            } else {
                flip.opened_at = self.opened_at;
            }
            flip.alive += 1;
            flip.gone_at = None;
        });
    }

    fn paint(&self, canvas: &Canvas, rect: AbsoluteRect, style: &ComputedStyle) {
        let (degrees, animating) = match &self.motion_identity {
            Some(identity) => {
                let motion = MOTIONS.with(|motions| {
                    motions.borrow().get(identity).copied().unwrap_or(Motion {
                        from_open: self.from_open,
                        open: self.open,
                        changed_at: self.opened_at,
                    })
                });
                motion_scale(motion, Instant::now(), self.direction)
            }
            None => motion_scale(
                Motion {
                    from_open: self.from_open,
                    open: self.open,
                    changed_at: self.opened_at,
                },
                Instant::now(),
                self.direction,
            ),
        };
        if animating {
            paint::keep_animating();
        }

        let art = self
            .raster_name
            .and_then(icon_handle::resolve_raster)
            .or_else(|| self.art.clone());
        let Some(art) = art else { return };
        let scale = (rect.width / art.width).min(rect.height / art.height);
        let cx = rect.x + rect.width / 2.0;
        let cy = rect.y + rect.height / 2.0;
        canvas.save();
        canvas.translate((cx, cy));
        canvas.scale((scale, scale));
        canvas.rotate(degrees, None);
        canvas.translate((-art.width / 2.0, -art.height / 2.0));
        let color = colors::live(if let Some(color) = style.text_color {
            color
        } else if style.is_hovered {
            self.hover_color.unwrap_or(self.color)
        } else {
            self.color
        });
        art.draw(canvas, color, 1.0);
        canvas.restore();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn expanded_points_down_and_collapsed_rotates_to_the_right() {
        assert_eq!(ChevronDirection::DownToRight.rotation(true), 0.0);
        assert_eq!(ChevronDirection::DownToRight.rotation(false), -90.0);
    }

    #[test]
    fn down_to_up_points_down_then_up() {
        assert_eq!(ChevronDirection::DownToUp.rotation(false), 0.0);
        assert_eq!(ChevronDirection::DownToUp.rotation(true), 180.0);
    }
}
