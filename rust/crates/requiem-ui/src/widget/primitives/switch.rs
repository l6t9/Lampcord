use crate::colors::{BACKGROUND_MOD_SUBTLE, BRAND, token};
use crate::icon_handle::Icon;
use skia_safe::{Canvas, Color, Paint, PaintStyle, PathBuilder, RRect, Rect, paint::Cap};
use std::cell::Cell;
use std::rc::Rc;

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
}

const THUMB_X: [Icon; 2] = [
    Icon::Named("shape/switch_thumb_x_a"),
    Icon::Named("shape/switch_thumb_x_b"),
];
const THUMB_CHECK: [Icon; 2] = [
    Icon::Named("shape/switch_thumb_check_a"),
    Icon::Named("shape/switch_thumb_check_b"),
];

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
const M3E_THUMB_UNCHECKED: f32 = 16.0;
const M3E_THUMB_CHECKED: f32 = 24.0;
const M3E_THUMB_PRESSED: f32 = 28.0;
const M3E_STATE_LAYER: f32 = 40.0;
const M3E_ICON_SIZE: f32 = 16.0;
const M3E_STROKE_WIDTH: f32 = 2.0;
const M3E_SPRING_OMEGA: f32 = 12.0;
const M3E_SETTLE_SECS: f32 = 0.75;

#[derive(Clone, Copy, Debug, PartialEq)]
struct IconSegment {
    start_x: f32,
    start_y: f32,
    end_x: f32,
    end_y: f32,
}

impl IconSegment {
    const fn new(sx: f32, sy: f32, ex: f32, ey: f32) -> Self {
        Self {
            start_x: sx,
            start_y: sy,
            end_x: ex,
            end_y: ey,
        }
    }

    fn lerp(self, other: Self, t: f32) -> Self {
        Self {
            start_x: self.start_x + (other.start_x - self.start_x) * t,
            start_y: self.start_y + (other.start_y - self.start_y) * t,
            end_x: self.end_x + (other.end_x - self.end_x) * t,
            end_y: self.end_y + (other.end_y - self.end_y) * t,
        }
    }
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
            let press_elapsed = press.changed_at.elapsed().as_secs_f32();
            if elapsed < M3E_SETTLE_SECS || press_elapsed < M3E_SETTLE_SECS {
                crate::paint::animate_region(
                    canvas,
                    Rect::from_xywh(rect.x, rect.y, rect.width, rect.height),
                );
            }
            paint_m3e(
                canvas,
                rect,
                self.state.on,
                elapsed,
                press,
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
            let (paths, color) = if showing_on {
                (THUMB_CHECK, BRAND)
            } else {
                (THUMB_X, THUMB_ICON_OFF)
            };

            let unit = box_size / 24.0;
            canvas.save();
            canvas.translate((rect.x + box_left + 4.0 * unit, rect.y + 4.0 * unit));
            canvas.scale((unit, unit));
            let mut icon_paint = Paint::default();
            icon_paint.set_color(color);
            icon_paint.set_anti_alias(true);
            for glyph in paths {
                if let Some(path) = skia_safe::Path::from_svg(glyph.path()) {
                    canvas.draw_path(&path, &icon_paint);
                }
            }
            canvas.restore();
        }
    }
}

fn m3e_position(on: bool, elapsed: f32) -> f32 {
    // Critical damping from Kiite's standard spring profile (k=144, c=24).
    let tail = (1.0 + M3E_SPRING_OMEGA * elapsed) * (-M3E_SPRING_OMEGA * elapsed).exp();
    if on { 1.0 - tail } else { tail }.clamp(0.0, 1.0)
}

fn m3e_thumb_geometry(pos: f32, press_pos: f32, icons: bool) -> (f32, f32, f32) {
    let off = if icons {
        M3E_THUMB_CHECKED
    } else {
        M3E_THUMB_UNCHECKED
    };
    let idle = off + (M3E_THUMB_CHECKED - off) * pos;
    let size = idle + (M3E_THUMB_PRESSED - idle) * press_pos;
    let half_h = M3E_TRACK_HEIGHT / 2.0;
    let cx = half_h + (M3E_TRACK_WIDTH - M3E_TRACK_HEIGHT) * pos;
    (cx - size / 2.0, half_h - size / 2.0, size)
}

fn m3e_icon_segments(pos: f32) -> (IconSegment, IconSegment) {
    let unchecked = (
        IconSegment::new(3.5, 3.5, 12.5, 12.5),
        IconSegment::new(3.5, 12.5, 12.5, 3.5),
    );
    let checked = (
        IconSegment::new(2.7, 8.4, 6.0, 11.7),
        IconSegment::new(6.0, 11.7, 13.3, 4.4),
    );
    (
        unchecked.0.lerp(checked.0, pos),
        unchecked.1.lerp(checked.1, pos),
    )
}

fn draw_m3e_icon(
    canvas: &Canvas,
    thumb: Rect,
    first: IconSegment,
    second: IconSegment,
    color: Color,
    icon_box: f32,
) {
    let scale = icon_box / M3E_ICON_SIZE;
    let origin_x = thumb.x() + (thumb.width() - icon_box) / 2.0;
    let origin_y = thumb.y() + (thumb.height() - icon_box) / 2.0;
    let mut builder = PathBuilder::new();
    builder.move_to((
        origin_x + first.start_x * scale,
        origin_y + first.start_y * scale,
    ));
    builder.line_to((
        origin_x + first.end_x * scale,
        origin_y + first.end_y * scale,
    ));
    builder.move_to((
        origin_x + second.start_x * scale,
        origin_y + second.start_y * scale,
    ));
    builder.line_to((
        origin_x + second.end_x * scale,
        origin_y + second.end_y * scale,
    ));
    let path = builder.detach();

    let mut paint = Paint::default();
    paint.set_color(color);
    paint.set_anti_alias(true);
    paint.set_style(PaintStyle::Stroke);
    paint.set_stroke_width(M3E_STROKE_WIDTH * scale);
    paint.set_stroke_cap(Cap::Round);
    canvas.draw_path(&path, &paint);
}

#[allow(clippy::too_many_arguments)]
fn paint_m3e(
    canvas: &Canvas,
    rect: AbsoluteRect,
    on: bool,
    elapsed: f32,
    press: ToggleState,
    hovered: bool,
    icons: bool,
) {
    let pos = m3e_position(on, elapsed);
    let press_pos = m3e_position(press.on, press.changed_at.elapsed().as_secs_f32());
    let (left, top, size) = m3e_thumb_geometry(pos, press_pos, icons);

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
    let unchecked = token(
        "background-surface-highest",
        Color::from_argb(255, 0x2b, 0x2d, 0x31),
    );
    let outline = token("text-muted", OFF_BORDER);
    let track_color = lerp_color(unchecked, primary, pos);

    let mut track_paint = Paint::default();
    track_paint.set_color(track_color);
    track_paint.set_anti_alias(true);
    canvas.draw_rrect(RRect::new_rect_xy(track, radius, radius), &track_paint);

    let mut border_paint = Paint::default();
    border_paint.set_color(outline.with_a((255.0 * (1.0 - pos)).round() as u8));
    border_paint.set_anti_alias(true);
    border_paint.set_style(PaintStyle::Stroke);
    border_paint.set_stroke_width(M3E_STROKE_WIDTH);
    canvas.draw_rrect(
        RRect::new_rect_xy(
            track.with_inset((M3E_STROKE_WIDTH / 2.0, M3E_STROKE_WIDTH / 2.0)),
            radius - M3E_STROKE_WIDTH / 2.0,
            radius - M3E_STROKE_WIDTH / 2.0,
        ),
        &border_paint,
    );

    let thumb_bounds = Rect::from_xywh(track.x() + left, track.y() + top, size, size);

    let active = hovered || press.on;
    let state_opacity: f32 = if press.on {
        0.1
    } else if hovered {
        0.08
    } else {
        0.0
    };
    if state_opacity > 0.0 {
        let state_color = if on {
            primary
        } else {
            token("text-strong", Color::WHITE)
        };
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

    let thumb_color = if on {
        if active {
            token("control-primary-background-hover", BRAND)
        } else {
            token("control-primary-text-default", Color::WHITE)
        }
    } else if active {
        token("text-strong", Color::WHITE)
    } else {
        outline
    };
    let mut thumb_paint = Paint::default();
    thumb_paint.set_color(thumb_color);
    thumb_paint.set_anti_alias(true);
    canvas.draw_rrect(
        RRect::new_rect_xy(thumb_bounds, size / 2.0, size / 2.0),
        &thumb_paint,
    );

    if icons {
        let icon_color = if on {
            primary
        } else {
            token("background-surface-highest", THUMB_ICON_OFF)
        };
        let icon_box = M3E_ICON_SIZE * (size / M3E_THUMB_CHECKED).min(1.0);
        let (first, second) = m3e_icon_segments(pos);
        draw_m3e_icon(canvas, thumb_bounds, first, second, icon_color, icon_box);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn m3e_geometry_matches_kiite() {
        assert_eq!(m3e_thumb_geometry(0.0, 0.0, false), (8.0, 8.0, 16.0));
        assert_eq!(m3e_thumb_geometry(0.0, 0.0, true), (4.0, 4.0, 24.0));
        assert_eq!(m3e_thumb_geometry(1.0, 0.0, false), (24.0, 4.0, 24.0));
        assert_eq!(m3e_thumb_geometry(1.0, 1.0, true), (22.0, 2.0, 28.0));
    }

    #[test]
    fn m3e_spring_starts_at_the_old_state_and_settles() {
        assert_eq!(m3e_position(true, 0.0), 0.0);
        assert_eq!(m3e_position(false, 0.0), 1.0);
        assert!(m3e_position(true, M3E_SETTLE_SECS) > 0.99);
        assert!(m3e_position(false, M3E_SETTLE_SECS) < 0.01);
    }
}
