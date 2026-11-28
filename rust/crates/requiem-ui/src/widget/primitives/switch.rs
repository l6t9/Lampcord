use crate::colors::{BACKGROUND_MOD_SUBTLE, BRAND, token};
use crate::icon_handle::Icon;
use skia_safe::{Canvas, Color, Paint, PaintStyle, Path, RRect, Rect};
use std::cell::{Cell, RefCell};
use std::rc::Rc;
use std::time::Instant;

use crate::style::ComputedStyle;
use crate::widget::anim::{ToggleState, keyframe, lerp_color};
use crate::widget::{AbsoluteRect, Widget};

pub struct SwitchWidget {
    state: ToggleState,

    icons: bool,
    m3e: bool,

    press: Rc<Cell<ToggleState>>,
    hovered: Rc<Cell<bool>>,
    m3e_motion: RefCell<M3eMotion>,
}

thread_local! {
    static M3E_STYLE: Cell<bool> = const { Cell::new(false) };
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
const M3E_SETTLE_THRESHOLD: f32 = 0.01;
const M3E_MAX_DELTA: f32 = 1.0 / 30.0;

#[derive(Clone, Copy, Debug)]
struct SpringValue {
    value: f32,
    velocity: f32,
    target: f32,
}

impl SpringValue {
    fn new(value: f32) -> Self {
        Self {
            value,
            velocity: 0.0,
            target: value,
        }
    }

    fn snap_to(&mut self, target: f32) {
        self.value = target;
        self.velocity = 0.0;
        self.target = target;
    }

    fn step(&mut self, dt: f32) -> bool {
        let damping = 2.0 * M3E_SPRING_DAMPING_RATIO * M3E_SPRING_STIFFNESS.sqrt();
        let acceleration =
            -M3E_SPRING_STIFFNESS * (self.value - self.target) - damping * self.velocity;
        self.velocity += acceleration * dt;
        self.value += self.velocity * dt;

        if (self.value - self.target).abs() < M3E_SETTLE_THRESHOLD
            && self.velocity.abs() < M3E_SETTLE_THRESHOLD
        {
            self.snap_to(self.target);
            false
        } else {
            true
        }
    }
}

#[derive(Clone, Copy, Debug)]
struct M3eMotion {
    offset: SpringValue,
    size: SpringValue,
    last: Option<Instant>,
}

impl M3eMotion {
    fn advance(&mut self, offset_target: f32, size_target: f32, snap: bool) -> bool {
        let now = Instant::now();
        let Some(last) = self.last else {
            self.last = Some(now);
            self.offset.snap_to(offset_target);
            self.size.snap_to(size_target);
            return false;
        };
        self.last = Some(now);

        if snap {
            self.offset.snap_to(offset_target);
            self.size.snap_to(size_target);
            self.last = Some(now);
            return false;
        }

        let target_changed = self.offset.target != offset_target || self.size.target != size_target;
        if target_changed {
            // The UI can sit idle for a long time. Keep the current value and
            // velocity, but do not integrate the whole idle gap into the spring.
            self.offset.target = offset_target;
            self.size.target = size_target;
            self.last = Some(now);
            return (self.offset.value - offset_target).abs() > M3E_SETTLE_THRESHOLD
                || (self.size.value - size_target).abs() > M3E_SETTLE_THRESHOLD;
        }

        let elapsed = (now - last).as_secs_f32();
        if elapsed > M3E_MAX_DELTA * 4.0 {
            self.offset.snap_to(offset_target);
            self.size.snap_to(size_target);
            return false;
        }

        let elapsed = elapsed.min(M3E_MAX_DELTA);
        let steps = ((elapsed / (1.0 / 120.0)).ceil() as usize).clamp(1, 8);
        let step = elapsed / steps as f32;
        let mut animating = false;
        for _ in 0..steps {
            animating |= self.offset.step(step);
            animating |= self.size.step(step);
        }
        animating
    }
}

impl SwitchWidget {
    pub fn new(state: ToggleState) -> Self {
        let (offset, size) = m3e_targets(state.on, false, false);
        Self {
            state,
            icons: false,
            m3e: Self::m3e_style(),
            press: Rc::new(Cell::new(ToggleState::new(false))),
            hovered: Rc::new(Cell::new(false)),
            m3e_motion: RefCell::new(M3eMotion {
                offset: SpringValue::new(offset),
                size: SpringValue::new(size),
                last: None,
            }),
        }
    }

    pub fn set_m3e_style(on: bool) {
        M3E_STYLE.with(|style| style.set(on));
    }

    pub fn m3e_style() -> bool {
        M3E_STYLE.with(Cell::get)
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
        let elapsed = self.state.changed_at.elapsed().as_secs_f32();
        if self.m3e {
            let press = self.press.get();
            let pressed = press.on;
            let (offset_target, size_target) = m3e_targets(self.state.on, pressed, self.icons);
            let animating =
                self.m3e_motion
                    .borrow_mut()
                    .advance(offset_target, size_target, pressed);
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
            let motion = self.m3e_motion.borrow();
            paint_m3e(
                canvas,
                rect,
                self.state.on,
                motion.offset.value,
                motion.size.value,
                pressed,
                self.hovered.get(),
                self.icons,
            );
            return;
        }

        let t = (elapsed / DURATION_SECS).min(1.0);

        let (bg_from, bg_to, border_from, border_to) = if self.state.on {
            (OFF_BG, BRAND, OFF_BORDER, BACKGROUND_MOD_SUBTLE)
        } else {
            (BRAND, OFF_BG, BACKGROUND_MOD_SUBTLE, OFF_BORDER)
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
            let showing_on = if t < 0.5 {
                !self.state.on
            } else {
                self.state.on
            };
            let (icon, color) = if showing_on {
                (THUMB_CHECK, BRAND)
            } else {
                (THUMB_CLOSE, THUMB_ICON_OFF)
            };

            let unit = box_size / 24.0;
            canvas.save();
            canvas.translate((rect.x + box_left + 4.0 * unit, rect.y + 4.0 * unit));
            canvas.scale((unit, unit));
            let mut icon_paint = Paint::default();
            icon_paint.set_color(color);
            icon_paint.set_anti_alias(true);
            if let Some(path) = Path::from_svg(icon.path()) {
                canvas.draw_path(&path, &icon_paint);
            }
            canvas.restore();
        }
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
        "background-surface-highest",
        Color::from_argb(255, 0x2b, 0x2d, 0x31),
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
    fn m3e_motion_uses_the_expressive_fast_spatial_spring() {
        let mut motion = M3eMotion {
            offset: SpringValue::new(4.0),
            size: SpringValue::new(24.0),
            last: None,
        };
        motion.last = Some(Instant::now());
        assert!(motion.advance(24.0, 24.0, false));
        assert_eq!(motion.offset.value, 4.0);

        let mut animating = false;
        for _ in 0..12 {
            motion.last = Some(Instant::now() - std::time::Duration::from_millis(16));
            animating |= motion.advance(24.0, 24.0, false);
        }
        assert!(animating);
        assert!(motion.offset.value > 4.0);

        motion.advance(2.0, 28.0, true);
        assert_eq!(motion.offset.value, 2.0);
        assert_eq!(motion.size.value, 28.0);
    }
}
