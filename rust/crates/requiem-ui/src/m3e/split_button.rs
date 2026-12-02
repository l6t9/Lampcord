//! M3E split button.
//!
//! Port of Compose's `SplitButtonLayout` with the `SplitButtonSmallTokens`
//! geometry (40dp container, 2dp gap, 4dp inner corner, pill ends).

use std::rc::Rc;

use crate::classes::m3e_split_button as cls;
use crate::components::{ButtonProps, ButtonVariant, TooltipProps, div};
use crate::node::Node;

use super::{shapes, tokens};

/// A two-segment M3E split button.
pub struct SplitButtonProps {
    pub leading: Node,
    pub trailing: Node,
    pub on_leading: Option<Rc<dyn Fn()>>,
    pub on_leading_context: Option<Rc<dyn Fn()>>,
    pub on_trailing: Rc<dyn Fn()>,
    pub height: f32,
    pub danger: bool,
    pub leading_tooltip: Option<String>,
    pub trailing_tooltip: Option<String>,
}

impl SplitButtonProps {
    pub fn new(leading: Node, trailing: Node, on_trailing: impl Fn() + 'static) -> Self {
        Self {
            leading,
            trailing,
            on_leading: None,
            on_leading_context: None,
            on_trailing: Rc::new(on_trailing),
            height: tokens::SPLIT_BUTTON_HEIGHT,
            danger: false,
            leading_tooltip: None,
            trailing_tooltip: None,
        }
    }

    pub fn on_leading(mut self, on_leading: impl Fn() + 'static) -> Self {
        self.on_leading = Some(Rc::new(on_leading));
        self
    }

    pub fn on_leading_context(
        mut self,
        on_context: impl Fn() + 'static,
    ) -> Self {
        self.on_leading_context = Some(Rc::new(on_context));
        self
    }

    pub fn height(mut self, height: f32) -> Self {
        self.height = height;
        self
    }

    pub fn danger(mut self, danger: bool) -> Self {
        self.danger = danger;
        self
    }

    pub fn leading_tooltip(mut self, tooltip: impl Into<String>) -> Self {
        self.leading_tooltip = Some(tooltip.into());
        self
    }

    pub fn trailing_tooltip(mut self, tooltip: impl Into<String>) -> Self {
        self.trailing_tooltip = Some(tooltip.into());
        self
    }
}

pub fn split_button(props: SplitButtonProps) -> Node {
    let height = props.height.max(1.0);
    let leading_radius =
        shapes::split_style(true, height, tokens::SPLIT_BUTTON_INNER_CORNER);
    let trailing_radius =
        shapes::split_style(false, height, tokens::SPLIT_BUTTON_INNER_CORNER);

    let mut leading_classes = vec![cls::SPLIT_LEADING.to_string()];
    let mut trailing_classes = vec![cls::SPLIT_TRAILING.to_string()];
    if props.danger {
        leading_classes.push(cls::SPLIT_DANGER.to_string());
        trailing_classes.push(cls::SPLIT_DANGER.to_string());
    }

    let mut leading = ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .extra_classes(leading_classes);
    if let Some(on_click) = props.on_leading {
        leading = leading.on_click(move || on_click());
    }
    let leading_pad_start = height * 0.4;
    let leading_pad_end = height * 0.3;
    let trailing_width = height * 0.55;
    let mut leading = leading
        .build()
        .style(format!(
            "{leading_radius} height: {height}px; padding-left: {leading_pad_start}px; padding-right: {leading_pad_end}px;"
        ))
        .child(props.leading);
    if let Some(on_context) = props.on_leading_context.as_ref() {
        let on_context = on_context.clone();
        leading = leading.on_context_menu(move |_, _| on_context());
    }
    if let Some(tooltip) = props.leading_tooltip {
        leading = TooltipProps::default().text(tooltip).build(leading);
    }

    let on_trailing = props.on_trailing;
    let mut trailing = ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .extra_classes(trailing_classes)
        .on_click(move || on_trailing())
        .build()
        .style(format!(
            "{trailing_radius} height: {height}px; width: {trailing_width}px;"
        ))
        .child(props.trailing);
    if let Some(tooltip) = props.trailing_tooltip {
        trailing = TooltipProps::default().text(tooltip).build(trailing);
    }

    div()
        .class(cls::SPLIT)
        .style(format!("gap: {}px;", tokens::SPLIT_BUTTON_GAP))
        .children([leading, trailing])
}
