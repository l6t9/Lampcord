//! M3E connected `ButtonGroup` with tonal `ToggleButton` segments.
//!
//! Port of Compose's `ButtonGroup` + `ToggleButtonDefaults.tonalToggleButtonColors`
//! using the ConnectedButtonGroupSmall token values.

use std::rc::Rc;

use crate::classes::m3e_button_group as cls;
use crate::components::{ButtonProps, ButtonVariant, div};
use crate::node::Node;

use super::{shapes, tokens};

/// One tonal toggle segment inside a connected group.
pub struct ToggleButtonProps {
    pub content: Node,
    pub checked: bool,
    pub enabled: bool,
    pub on_click: Option<Rc<dyn Fn()>>,
    pub min_width: f32,
}

impl ToggleButtonProps {
    pub fn new(content: Node) -> Self {
        Self {
            content,
            checked: false,
            enabled: true,
            on_click: None,
            min_width: 0.0,
        }
    }

    pub fn checked(mut self, checked: bool) -> Self {
        self.checked = checked;
        self
    }

    pub fn enabled(mut self, enabled: bool) -> Self {
        self.enabled = enabled;
        self
    }

    pub fn on_click(mut self, on_click: impl Fn() + 'static) -> Self {
        self.on_click = Some(Rc::new(on_click));
        self
    }

    pub fn min_width(mut self, min_width: f32) -> Self {
        self.min_width = min_width;
        self
    }
}

/// Builds a connected M3E tonal button group.
pub fn button_group(buttons: Vec<ToggleButtonProps>, height: f32) -> Node {
    let len = buttons.len();
    let children = buttons
        .into_iter()
        .enumerate()
        .map(|(index, props)| {
            let mut classes = vec![cls::TOGGLE_BUTTON.to_string()];
            if props.checked {
                classes.push(cls::TOGGLE_BUTTON_CHECKED.to_string());
            }
            if !props.enabled {
                classes.push(cls::TOGGLE_BUTTON_DISABLED.to_string());
            }
            let radius = shapes::connected_style(
                index,
                len,
                height / 2.0,
                tokens::BUTTON_GROUP_INNER_CORNER,
            );
            let mut button = ButtonProps::default()
                .variant(ButtonVariant::Bare)
                .extra_classes(classes);
            if let Some(on_click) = props.on_click {
                button = button.on_click(move || on_click());
            }
            button
                .build()
                .style(format!(
                    "{radius} height: {height}px; min-width: {}px;",
                    props.min_width
                ))
                .child(props.content)
        })
        .collect::<Vec<_>>();

    div()
        .class(cls::BUTTON_GROUP)
        .style(format!(
            "gap: {}px; height: {height}px;",
            tokens::BUTTON_GROUP_GAP
        ))
        .children(children)
}
