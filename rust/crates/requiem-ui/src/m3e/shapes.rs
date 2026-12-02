//! Shape helpers for M3E connected surfaces.

/// Inline `border-radius` for a connected group item.
///
/// `outer` is the pill radius (usually `height / 2` for buttons or 20dp for
/// cards); `inner` is the shared corner between neighbours.
pub fn connected_style(index: usize, len: usize, outer: f32, inner: f32) -> String {
    if len <= 1 {
        return format!("border-radius: {outer}px;");
    }
    let (top_start, bottom_start) = if index == 0 {
        (outer, outer)
    } else {
        (inner, inner)
    };
    let (top_end, bottom_end) = if index + 1 == len {
        (outer, outer)
    } else {
        (inner, inner)
    };
    format!(
        "border-radius: {top_start}px {top_end}px {bottom_end}px {bottom_start}px;"
    )
}

/// Inline `border-radius` for a split-button segment.
pub fn split_style(leading: bool, height: f32, inner: f32) -> String {
    let pill = height / 2.0;
    if leading {
        format!(
            "border-radius: {pill}px {inner}px {inner}px {pill}px;"
        )
    } else {
        format!(
            "border-radius: {inner}px {pill}px {pill}px {inner}px;"
        )
    }
}

/// Inline `border-radius` for a standalone pill button.
pub fn pill_style(height: f32) -> String {
    let pill = height / 2.0;
    format!("border-radius: {pill}px;")
}
