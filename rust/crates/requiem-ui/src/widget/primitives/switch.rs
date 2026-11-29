use crate::colors::{BACKGROUND_MOD_SUBTLE, BRAND, token};
use crate::icon_handle::Icon;
use skia_safe::{Canvas, Color, Paint, PaintStyle, Path, RRect, Rect};
use std::cell::Cell;
use std::rc::Rc;
use std::time::Duration;

use crate::style::ComputedStyle;
use crate::widget::anim::{ToggleState, keyframe, lerp_color};
use crate::widget::{AbsoluteRect, Widget};

pub struct SwitchWidget {
    state: ToggleState,

    icons: bool,
    m3e: bool,

    press: Rc<Cell<ToggleState>>,
    hovered: Rc<Cell<bool>>,
}

thread_local! {
    static M3E_STYLE: Cell<bool> = const { Cell::new(false) };
    static SHOW_INDICATORS: Cell<bool> = const { Cell::new(false) };
}

// Metrolist's `ExpressiveSwitch` uses Material 3's `Switch` with these two
// filled Material Symbols in a 16dp thumb icon slot.
const THUMB_CHECK: Icon = Icon::Local("M382-240 154-468l57-57 171 171 367-367 57 57-424 424Z");
const THUMB_CLOSE: Icon = Icon::Local(
    "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224Z",
);

const THUMB_ICON_OFF: Color = Color::from_argb(255, 0x2f, 0x30, 0x35);

const OFF_BG: Color = Color::from_argb(0x1f, 0x00, 0x00, 0x00);
const OFF_BORDER: Color = Color::from_argb(0x33, 0x97, 0x97, 0x9f);
const THUMB: Color = Color::WHITE;

const DURATION_SECS: f32 = 0.3;

const S_BREAKS: [f32; 6] = [0.0, 0.1, 0.4, 0.6, 0.9, 1.0];

const N_BREAKS: [f32; 4] = [0.0, 0.1, 0.9, 1.0];

const WIDTH_KEYFRAMES: [f32; 6] = [16.0, 16.0, 19.0, 22.0, 19.0, 16.0];
const HEIGHT_KEYFRAMES: [f32; 6] = [16.0, 10.0, 19.0, 10.0, 19.0, 16.0];

const REFERENCE_BOX: f32 = 24.0;

const COLOR_RAMP: [f32; 4] = [0.0, 0.0, 1.0, 1.0];

const M3E_TRACK_WIDTH: f32 = 52.0;
const M3E_TRACK_HEIGHT: f32 = 32.0;
const M3E_THUMB_CHECKED: f32 = 24.0;
const M3E_THUMB_PRESSED: f32 = 28.0;
const M3E_TRACK_PADDING: f32 = (M3E_TRACK_HEIGHT - M3E_THUMB_CHECKED) / 2.0;
const M3E_ICON_SIZE: f32 = 16.0;
const M3E_ICON_VIEWPORT: f32 = 960.0;
const M3E_OUTLINE_WIDTH: f32 = 2.0;
const M3E_STATE_LAYER: f32 = 40.0;
// Material 3's expressive `FastSpatial` spring: stiffness 800, damping ratio 0.6.
const M3E_SPRING_STIFFNESS: f32 = 800.0;
const M3E_SPRING_DAMPING_RATIO: f32 = 0.6;
const M3E_SPRING_DURATION: Duration = Duration::from_millis(700);
const M3E_SETTLE_THRESHOLD: f32 = 0.01;

/// Analytic underdamped spring. Using elapsed time rather than accumulated
/// state is important: the settings UI rebuilds switch widgets through
/// `Node::reactive`, so incremental spring state would be discarded on every
/// toggle and the switch would snap instead of animating.
fn m3e_spring(t: f32, from: f32, to: f32) -> f32 {
    if t <= 0.0 {
        return from;
    }
    let omega = M3E_SPRING_STIFFNESS.sqrt();
    let zeta = M3E_SPRING_DAMPING_RATIO;
    let omega_d = omega * (1.0 - zeta * zeta).sqrt();
    let phase = omega_d * t;
    let envelope =
        (-zeta * omega * t).exp() * (phase.cos() + (zeta * omega / omega_d) * phase.sin());
    to + (from - to) * envelope
}

impl SwitchWidget {
    pub fn new(state: ToggleState) -> Self {
        Self {
            state,
            icons: false,
            m3e: Self::m3e_style(),
            press: Rc::new(Cell::new(ToggleState::new(false))),
            hovered: Rc::new(Cell::new(false)),
        }
    }

    pub fn set_m3e_style(on: bool) {
        M3E_STYLE.with(|style| style.set(on));
    }

    pub fn m3e_style() -> bool {
        M3E_STYLE.with(Cell::get)
    }

    /// Discord's "Show on/off indicators" accessibility setting.
    pub fn set_show_indicators(on: bool) {
        SHOW_INDICATORS.with(|slot| slot.set(on));
    }

    pub fn show_indicators() -> bool {
        SHOW_INDICATORS.with(Cell::get)
    }

    pub fn with_icons(mut self) -> Self {
        self.icons = true;
        self
    }

    pub fn with_interaction(
        mut self,
        press: Rc<Cell<ToggleState>>,
        hovered: Rc<Cell<bool>>,
    ) -> Self {
        self.press = press;
        self.hovered = hovered;
        self
    }
}

impl Widget for SwitchWidget {
    fn paint(&self, canvas: &Canvas, rect: AbsoluteRect, _style: &ComputedStyle) {
        if self.m3e {
            let press = self.press.get();
            let pressed = press.on;
            let (offset, size, animating) = self.m3e_motion(pressed, press);
            if animating {
                let pad = (M3E_STATE_LAYER - M3E_TRACK_HEIGHT) / 2.0;
                crate::paint::animate_region(
                    canvas,
                    Rect::from_xywh(
                        rect.x - pad,
                        rect.y - pad,
                        rect.width + pad * 2.0,
                        rect.height + pad * 2.0,
                    ),
                );
            }
            paint_m3e(
                canvas,
                rect,
                self.state.on,
                offset,
                size,
                pressed,
                self.hovered.get(),
                self.icons,
            );
            return;
        }

        let elapsed = self.state.changed_at.elapsed().as_secs_f32();
        let t = (elapsed / DURATION_SECS).min(1.0);

        let brand = token("brand-500", BRAND);
        let off_bg = token("switch-track-off", OFF_BG);
        let off_border = token("switch-border-off", OFF_BORDER);
        let subtle = token("background-mod-subtle", BACKGROUND_MOD_SUBTLE);
        let (bg_from, bg_to, border_from, border_to) = if self.state.on {
            (off_bg, brand, off_border, subtle)
        } else {
            (brand, off_bg, subtle, off_border)
        };
        let color_t = keyframe(t, &N_BREAKS, &COLOR_RAMP);

        let track_bounds = Rect::from_xywh(rect.x, rect.y, rect.width, rect.height);
        let track_radius = rect.height / 2.0;

        let mut bg_paint = Paint::default();
        bg_paint.set_color(lerp_color(bg_from, bg_to, color_t));
        bg_paint.set_anti_alias(true);
        canvas.draw_rrect(
            RRect::new_rect_xy(track_bounds, track_radius, track_radius),
            &bg_paint,
        );

        let mut border_paint = Paint::default();
        border_paint.set_color(lerp_color(border_from, border_to, color_t));
        border_paint.set_anti_alias(true);
        border_paint.set_style(PaintStyle::Stroke);
        border_paint.set_stroke_width(1.0);
        canvas.draw_rrect(
            RRect::new_rect_xy(
                track_bounds.with_inset((0.5, 0.5)),
                track_radius - 0.5,
                track_radius - 0.5,
            ),
            &border_paint,
        );

        let box_size = rect.height;
        let scale = box_size / REFERENCE_BOX;
        let box_off_left = 0.0;
        let box_on_left = rect.width - box_size;
        let position_keyframes = if self.state.on {
            [
                box_off_left,
                box_off_left,
                box_off_left,
                box_on_left,
                box_on_left,
                box_on_left,
            ]
        } else {
            [
                box_on_left,
                box_on_left,
                box_on_left,
                box_off_left,
                box_off_left,
                box_off_left,
            ]
        };
        let box_left = keyframe(t, &S_BREAKS, &position_keyframes);

        let width = keyframe(t, &S_BREAKS, &WIDTH_KEYFRAMES) * scale;
        let height = keyframe(t, &S_BREAKS, &HEIGHT_KEYFRAMES) * scale;

        let corner_radius = height / 2.0;
        let local_x = (box_size - width) / 2.0;
        let local_y = (box_size - height) / 2.0;

        let mut thumb_paint = Paint::default();
        thumb_paint.set_color(THUMB);
        thumb_paint.set_anti_alias(true);
        let thumb_bounds =
            Rect::from_xywh(rect.x + box_left + local_x, rect.y + local_y, width, height);
        canvas.draw_rrect(
            RRect::new_rect_xy(thumb_bounds, corner_radius, corner_radius),
            &thumb_paint,
        );

        if self.icons {
            let showing_on = if t < 0.5 { !self.state.on } else { self.state.on };
            let (icon, color) = if showing_on {
                (THUMB_CHECK, brand)
            } else {
                (THUMB_CLOSE, THUMB_ICON_OFF)
            };
            let thumb = Rect::from_xywh(rect.x + box_left + local_x, rect.y + local_y, width, height);
            draw_legacy_thumb_icon(canvas, thumb, icon, color);
        }
    }
}

impl SwitchWidget {
    /// Compute the current thumb offset/size from the two toggle timestamps.
    /// Press snaps (Material's `SnapSpec`); toggle and release use the
    /// expressive spring.
    fn m3e_motion(&self, pressed: bool, press: ToggleState) -> (f32, f32, bool) {
        let toggle_elapsed = self.state.changed_at.elapsed();
        let press_elapsed = press.changed_at.elapsed();
        let (target_offset, target_size) = m3e_targets(self.state.on, pressed, self.icons);

        if pressed {
            return (target_offset, target_size, false);
        }

        // Use whichever interaction happened more recently as the spring's
        // starting point. `ToggleState::new` backdates `changed_at` so an
        // untouched switch is already settled.
        let use_press = press_elapsed < toggle_elapsed;
        let (from_offset, from_size) = if use_press {
            m3e_targets(self.state.on, true, self.icons)
        } else {
            m3e_targets(!self.state.on, false, self.icons)
        };
        let elapsed = if use_press {
            press_elapsed
        } else {
            toggle_elapsed
        };

        if elapsed >= M3E_SPRING_DURATION {
            return (target_offset, target_size, false);
        }

        let t = elapsed.as_secs_f32();
        let offset = m3e_spring(t, from_offset, target_offset);
        let size = m3e_spring(t, from_size, target_size);
        let animating = (offset - target_offset).abs() > M3E_SETTLE_THRESHOLD
            || (size - target_size).abs() > M3E_SETTLE_THRESHOLD;
        (offset, size, animating)
    }
}

fn m3e_targets(on: bool, pressed: bool, icons: bool) -> (f32, f32) {
    let size = if pressed {
        M3E_THUMB_PRESSED
    } else if icons || on {
        M3E_THUMB_CHECKED
    } else {
        16.0
    };
    let min_offset = (M3E_TRACK_HEIGHT - size) / 2.0;
    let max_offset = M3E_TRACK_WIDTH - M3E_THUMB_CHECKED - M3E_TRACK_PADDING;
    let offset = if pressed {
        if on {
            max_offset - M3E_OUTLINE_WIDTH
        } else {
            min_offset
        }
    } else if on {
        max_offset
    } else {
        min_offset
    };
    (offset, size)
}

fn draw_legacy_thumb_icon(canvas: &Canvas, thumb: Rect, icon: Icon, color: Color) {
    // Icons are 960x960 Material symbols; scale to fit inside the thumb.
    let icon_size = thumb.width().min(thumb.height()) * 0.65;
    let scale = icon_size / M3E_ICON_VIEWPORT;
    let left = thumb.x() + (thumb.width() - icon_size) / 2.0;
    let top = thumb.y() + (thumb.height() - icon_size) / 2.0;
    canvas.save();
    canvas.translate((left, top));
    canvas.scale((scale, scale));
    canvas.translate((0.0, M3E_ICON_VIEWPORT));
    let mut paint = Paint::default();
    paint.set_color(color);
    paint.set_anti_alias(true);
    if let Some(path) = Path::from_svg(icon.path()) {
        canvas.draw_path(&path, &paint);
    }
    canvas.restore();
}

fn draw_thumb_icon(canvas: &Canvas, thumb: Rect, icon: Icon, color: Color) {
    let scale = M3E_ICON_SIZE / M3E_ICON_VIEWPORT;
    let left = thumb.x() + (thumb.width() - M3E_ICON_SIZE) / 2.0;
    let top = thumb.y() + (thumb.height() - M3E_ICON_SIZE) / 2.0;
    canvas.save();
    canvas.translate((left, top));
    canvas.scale((scale, scale));
    canvas.translate((0.0, M3E_ICON_VIEWPORT));
    let mut paint = Paint::default();
    paint.set_color(color);
    paint.set_anti_alias(true);
    if let Some(path) = Path::from_svg(icon.path()) {
        canvas.draw_path(&path, &paint);
    }
    canvas.restore();
}

#[allow(clippy::too_many_arguments)]
fn paint_m3e(
    canvas: &Canvas,
    rect: AbsoluteRect,
    on: bool,
    offset: f32,
    size: f32,
    pressed: bool,
    hovered: bool,
    icons: bool,
) {
    let track_width = rect.width.max(M3E_TRACK_WIDTH);
    let track_height = rect.height.max(M3E_TRACK_HEIGHT);
    let track = Rect::from_xywh(
        rect.x + (rect.width - track_width) / 2.0,
        rect.y + (rect.height - track_height) / 2.0,
        track_width,
        track_height,
    );
    let radius = track_height / 2.0;

    let primary = token("control-primary-background-default", BRAND);
    let on_primary = token("control-primary-text-default", Color::WHITE);
    let surface_highest = token(
        "switch-surface-highest",
        token(
            "background-surface-highest",
            Color::from_argb(255, 0x2b, 0x2d, 0x31),
        ),
    );
    let outline = token("outline", token("text-muted", OFF_BORDER));

    let mut track_paint = Paint::default();
    track_paint.set_color(if on { primary } else { surface_highest });
    track_paint.set_anti_alias(true);
    canvas.draw_rrect(RRect::new_rect_xy(track, radius, radius), &track_paint);

    if !on {
        let mut border_paint = Paint::default();
        border_paint.set_color(outline);
        border_paint.set_anti_alias(true);
        border_paint.set_style(PaintStyle::Stroke);
        border_paint.set_stroke_width(M3E_OUTLINE_WIDTH);
        canvas.draw_rrect(
            RRect::new_rect_xy(
                track.with_inset((M3E_OUTLINE_WIDTH / 2.0, M3E_OUTLINE_WIDTH / 2.0)),
                radius - M3E_OUTLINE_WIDTH / 2.0,
                radius - M3E_OUTLINE_WIDTH / 2.0,
            ),
            &border_paint,
        );
    }

    let thumb_bounds = Rect::from_xywh(
        track.x() + offset,
        track.y() + (M3E_TRACK_HEIGHT - size) / 2.0,
        size,
        size,
    );

    let state_opacity: f32 = if pressed {
        0.1
    } else if hovered {
        0.08
    } else {
        0.0
    };
    if state_opacity > 0.0 {
        let state_color = if on { on_primary } else { outline };
        let layer_radius = M3E_STATE_LAYER / 2.0;
        let cx = thumb_bounds.x() + size / 2.0;
        let cy = thumb_bounds.y() + size / 2.0;
        let layer = Rect::from_xywh(
            cx - layer_radius,
            cy - layer_radius,
            M3E_STATE_LAYER,
            M3E_STATE_LAYER,
        );
        let mut layer_paint = Paint::default();
        layer_paint.set_color(state_color.with_a((255.0 * state_opacity).round() as u8));
        layer_paint.set_anti_alias(true);
        canvas.draw_rrect(
            RRect::new_rect_xy(layer, layer_radius, layer_radius),
            &layer_paint,
        );
    }

    let thumb_color = if on { on_primary } else { outline };
    let mut thumb_paint = Paint::default();
    thumb_paint.set_color(thumb_color);
    thumb_paint.set_anti_alias(true);
    canvas.draw_rrect(
        RRect::new_rect_xy(thumb_bounds, size / 2.0, size / 2.0),
        &thumb_paint,
    );

    if icons {
        let icon_color = if on {
            token("control-primary-container-text-default", primary)
        } else {
            surface_highest
        };
        draw_thumb_icon(
            canvas,
            thumb_bounds,
            if on { THUMB_CHECK } else { THUMB_CLOSE },
            icon_color,
        );
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn m3e_geometry_matches_material_switch() {
        assert_eq!(m3e_targets(false, false, true), (4.0, 24.0));
        assert_eq!(m3e_targets(true, false, true), (24.0, 24.0));
        assert_eq!(m3e_targets(false, true, true), (2.0, 28.0));
        assert_eq!(m3e_targets(true, true, true), (22.0, 28.0));
        assert_eq!(m3e_targets(false, false, false), (8.0, 16.0));
        assert_eq!(m3e_targets(true, false, false), (24.0, 24.0));
        assert!(Path::from_svg(THUMB_CHECK.path()).is_some());
        assert!(Path::from_svg(THUMB_CLOSE.path()).is_some());
    }

    #[test]
    fn m3e_spring_moves_and_settles() {
        assert_eq!(m3e_spring(0.0, 4.0, 24.0), 4.0);
        let mid = m3e_spring(0.12, 4.0, 24.0);
        assert!(mid > 4.0 && mid < 30.0);
        let settled = m3e_spring(0.7, 4.0, 24.0);
        assert!((settled - 24.0).abs() < M3E_SETTLE_THRESHOLD);
    }

    #[test]
    fn m3e_motion_animates_after_toggle() {
        let pressed = ToggleState::new(false);
        let mut state = ToggleState::new(false).set(true);
        state.changed_at = std::time::Instant::now() - Duration::from_millis(60);
        let widget = SwitchWidget {
            state,
            icons: true,
            m3e: true,
            press: Rc::new(Cell::new(pressed)),
            hovered: Rc::new(Cell::new(false)),
        };
        let (offset, size, animating) = widget.m3e_motion(false, pressed);
        assert!(animating);
        assert!(offset > 4.0 && offset < 24.0);
        assert_eq!(size, 24.0);

        let (offset, _, animating) = widget.m3e_motion(true, pressed.set(true));
        assert_eq!(offset, 22.0);
        assert!(!animating);
    }

    #[test]
    fn on_off_indicators_are_independent_from_m3e_style() {
        let m3e_before = SwitchWidget::m3e_style();
        let indicators_before = SwitchWidget::show_indicators();
        SwitchWidget::set_m3e_style(true);
        SwitchWidget::set_show_indicators(false);
        assert!(SwitchWidget::m3e_style());
        assert!(!SwitchWidget::show_indicators());
        SwitchWidget::set_show_indicators(true);
        assert!(SwitchWidget::show_indicators());
        SwitchWidget::set_show_indicators(indicators_before);
        SwitchWidget::set_m3e_style(m3e_before);
    }
}
