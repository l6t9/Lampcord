use super::settings_page::Anchors;
use crate::features::voice::voice_settings;
use crate::shell::classes::profile_settings;
use crate::shell::classes::settings_modal;
use requiem_core::plugins;
use requiem_core::rest::endpoints::auth;
use requiem_core::ui;
use requiem_core::ui::account_popout;
use requiem_core::ui::context_menu;
use requiem_core::ui::emoji_picker;
use requiem_core::ui::language_settings as ls;
use requiem_core::ui::plugin_install;
use requiem_core::ui::plugins_settings;
use requiem_core::utils::dynamic_color::{self, AccentSource, PaletteStyle};
use requiem_core::utils::iconpack;
use requiem_core::utils::link;
use requiem_core::utils::notification_settings;
use requiem_core::utils::prefs;
use requiem_core::utils::time::TimeFormat;
use requiem_ui::classes::modal;
use requiem_ui::colors::{TEXT_ANCHOR, TEXT_LINK, TEXT_MUTED};
use requiem_ui::components::FormItemProps;
use requiem_ui::components::ModalSize;
use requiem_ui::components::RadioGroupProps;
use requiem_ui::components::RadioOption;
use requiem_ui::components::SelectOption;
use requiem_ui::components::SelectProps;
use requiem_ui::components::SwitchProps;
use requiem_ui::components::{Align, Justify, Padding, StackProps};
use requiem_ui::widget::anim::ToggleState;
use requiem_ui::widget::primitives::PopoverPanelWidget;

use requiem_ui::components::{HeadingLevel, TextVariant};
use requiem_ui::icons::Icon;
use requiem_ui::reveal;
use requiem_ui::scroll_animation;
use requiem_ui::signal as requiem_ui_signal;
use requiem_ui::widget::anim::ToggleMemo;
use std::cell::{Cell, RefCell};
use std::collections::HashMap;
use std::rc::Rc;

use requiem_ui::components::{
    ButtonProps, ButtonSize, ButtonVariant, ColorPickerProps, ConfirmModalProps, HeadingProps,
    HelpMessageProps, ModalProps, ScrollViewProps, TextProps, TooltipProps, div,
    help_message_warning, icon, modal_search_box, parse_hex_color, scroll_view, scroll_view_with,
};
use requiem_ui::node::Node;
use requiem_ui::signal::Signal;
use skia_safe::Color;

use requiem_core::config::BackendConfig;
use requiem_core::images::ImageCache;
use requiem_core::models::User;
use requiem_core::query::QueryClient;
use requiem_core::rest::endpoints::auth::{AuthSession, SessionsResponse};
use requiem_core::rest::endpoints::user_settings as account_settings;
use requiem_core::rest::{HttpClient, RestError};
use requiem_core::state::AppState;
use requiem_core::ui::{
    Fonts, SettingsSubPage, SettingsUiState, TEXT_DEFAULT, TEXT_SECONDARY, TEXT_STRONG,
};
use requiem_ui::icons::{
    ACCESSIBILITY, ANGLE_BRACKETS, APPS, ARROW_SMALL_LEFT, BELL, BOOST_GEM,
    CHECKMARK_SMALL, CHEVRON_LARGE_RIGHT, CIRCLE_QUESTION, CREDIT_CARD, DOOR_EXIT, DOWNLOAD, GIFT,
    KEYBOARD, LANGUAGE, LINK, MICROPHONE, NITRO_WHEEL, PAINT_PALETTE, PENCIL, PUZZLE_PIECE, SCREEN,
    SHIELD_LOCK, SHIELD_USER, SUBSCRIPTION, USER, USER_PLATFORM, X_LARGE, X_SMALL,
};

const SESSIONS_QUERY_KEY: &str = "auth/sessions";

/// Discord's Auto theme glyph: two curved arrows chasing each other.
const THEME_AUTO_ICON: &str = concat!(
    "M21 2a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-6a1 1 0 1 1 0-2h3.93A8 8 0 0 0 6.97 5.78",
    "a1 1 0 0 1-1.26-1.56A9.98 9.98 0 0 1 20 6V3a1 1 0 0 1 1-1Z",
    "M3 22a1 1 0 0 1-1-1v-6a1 1 0 0 1 1-1h6a1 1 0 1 1 0 2H5.07a8 8 0 0 0 11.96 2.22",
    "a1 1 0 1 1 1.26 1.56A9.99 9.99 0 0 1 4 18v3a1 1 0 0 1-1 1Z",
);

const LOG_OUT_LABEL: &str = requiem_i18n::key!("settings-modal-log-out");

struct NavItem {
    key: &'static str,
    icon_path: Icon,
}

const fn item(key: &'static str, icon_path: Icon) -> NavItem {
    NavItem { key, icon_path }
}

fn nav_sections() -> Vec<(Option<&'static str>, Vec<NavItem>)> {
    vec![
        (
            None,
            vec![
                item(requiem_i18n::key!("settings-modal-account"), USER),
                item(
                    requiem_i18n::key!("settings-modal-content-social"),
                    SHIELD_USER,
                ),
                item(
                    requiem_i18n::key!("settings-modal-data-privacy"),
                    SHIELD_LOCK,
                ),
                item(requiem_i18n::key!("settings-modal-authorized-apps"), APPS),
                item(requiem_i18n::key!("settings-modal-connections"), LINK),
                item(requiem_i18n::key!("settings-modal-notifications"), BELL),
            ],
        ),
        (
            Some(requiem_i18n::key!("settings-modal-billing")),
            vec![
                item(requiem_i18n::key!("settings-modal-nitro"), NITRO_WHEEL),
                item(requiem_i18n::key!("settings-modal-server-boost"), BOOST_GEM),
                item(
                    requiem_i18n::key!("settings-modal-subscriptions"),
                    SUBSCRIPTION,
                ),
                item(requiem_i18n::key!("settings-modal-gift-inventory"), GIFT),
                item(requiem_i18n::key!("settings-modal-billing"), CREDIT_CARD),
            ],
        ),
        (
            Some(requiem_i18n::key!("settings-modal-experience")),
            vec![
                item(requiem_i18n::key!("settings-modal-voice-video"), MICROPHONE),
                item(
                    requiem_i18n::key!("settings-modal-appearance"),
                    PAINT_PALETTE,
                ),
                item(
                    requiem_i18n::key!("settings-modal-accessibility"),
                    ACCESSIBILITY,
                ),
                item(requiem_i18n::key!("settings-modal-system"), KEYBOARD),
                item(requiem_i18n::key!("settings-modal-language-time"), LANGUAGE),
            ],
        ),
        (
            Some(requiem_i18n::key!("settings-modal-activity")),
            vec![item(
                requiem_i18n::key!("settings-modal-activity-privacy"),
                USER_PLATFORM,
            )],
        ),
        (
            None,
            vec![
                item(requiem_i18n::key!("settings-modal-plugins"), PUZZLE_PIECE),
                item(requiem_i18n::key!("settings-modal-app-updates"), DOWNLOAD),
            ],
        ),
        (
            None,
            vec![item(
                requiem_i18n::key!("settings-modal-developer"),
                ANGLE_BRACKETS,
            )],
        ),
        (
            None,
            vec![item(
                requiem_i18n::key!("settings-modal-log-out"),
                DOOR_EXIT,
            )],
        ),
    ]
}

const ACCOUNT_CATEGORY: &str = requiem_i18n::key!("settings-modal-account");
const ACCESSIBILITY_CATEGORY: &str = requiem_i18n::key!("settings-modal-accessibility");
const LANGUAGE_CATEGORY: &str = requiem_i18n::key!("settings-modal-language-time");
const DEVELOPER_CATEGORY: &str = requiem_i18n::key!("settings-modal-developer");
const PLUGINS_CATEGORY: &str = requiem_i18n::key!("settings-modal-plugins");
const APP_UPDATES_CATEGORY: &str = requiem_i18n::key!("settings-modal-app-updates");
const VOICE_CATEGORY: &str = requiem_i18n::key!("settings-modal-voice-video");
const NOTIFICATIONS_CATEGORY: &str = requiem_i18n::key!("settings-modal-notifications");
const APPEARANCE_CATEGORY: &str = requiem_i18n::key!("settings-modal-appearance");
const SYSTEM_CATEGORY: &str = requiem_i18n::key!("settings-modal-system");

const ACCOUNT_SUBNAV: &[&str] = &[
    requiem_i18n::key!("settings-modal-account-info"),
    requiem_i18n::key!("settings-modal-password-security"),
    requiem_i18n::key!("settings-modal-account-standing"),
    requiem_i18n::key!("settings-modal-family-center"),
];

const APPEARANCE_SUBNAV: &[&str] = &[
    requiem_i18n::key!("settings-modal-theme"),
    requiem_i18n::key!("settings-modal-iconpacks"),
    requiem_i18n::key!("settings-modal-app-icon"),
    requiem_i18n::key!("settings-modal-messages"),
    requiem_i18n::key!("settings-modal-chat-box"),
    requiem_i18n::key!("settings-modal-search"),
    requiem_i18n::key!("settings-modal-streamer-mode"),
];

const ACCESSIBILITY_SUBNAV: &[&str] = &[
    requiem_i18n::key!("settings-modal-text-readability"),
    requiem_i18n::key!("settings-modal-visual-density"),
    requiem_i18n::key!("settings-modal-color-contrast"),
    requiem_i18n::key!("settings-modal-reduced-motion-section"),
    requiem_i18n::key!("settings-modal-audio-screen-reader"),
    requiem_i18n::key!("settings-modal-profile-collectibles"),
];

const SYSTEM_SUBNAV: &[&str] = &[
    requiem_i18n::key!("settings-modal-general"),
    requiem_i18n::key!("settings-modal-custom-keybinds"),
    requiem_i18n::key!("settings-modal-default-keybinds"),
    requiem_i18n::key!("settings-modal-advanced"),
];

thread_local! {
    static APPEARANCE_ANCHORS: &'static Anchors = Anchors::leak(APPEARANCE_SUBNAV.len());
    static ACCOUNT_ANCHORS: &'static Anchors = Anchors::leak(ACCOUNT_SUBNAV.len());
    static ACCESSIBILITY_ANCHORS: &'static Anchors = Anchors::leak(ACCESSIBILITY_SUBNAV.len());
    static SYSTEM_ANCHORS: &'static Anchors = Anchors::leak(SYSTEM_SUBNAV.len());
}

fn appearance_anchors() -> &'static Anchors {
    APPEARANCE_ANCHORS.with(|anchors| *anchors)
}

fn reset_appearance_scroll() {
    appearance_anchors().reset();
}

fn active_appearance_subnav() -> usize {
    appearance_anchors().active()
}

fn jump_appearance_to(index: usize, rebuild: impl FnOnce()) {
    appearance_anchors().jump_to(index, rebuild);
}

fn appearance_scroll_view(class: &'static str, page: Node) -> Node {
    appearance_anchors().scroll_view(class, page)
}

fn appearance_anchored(index: usize, node: Node) -> Node {
    appearance_anchors().anchored(index, node)
}

fn account_anchors() -> &'static Anchors {
    ACCOUNT_ANCHORS.with(|anchors| *anchors)
}

fn reset_account_scroll() {
    account_anchors().reset();
}

fn active_account_subnav() -> usize {
    account_anchors().active()
}

fn jump_account_to(index: usize, rebuild: impl FnOnce()) {
    account_anchors().jump_to(index, rebuild);
}

fn account_scroll_view(class: &'static str, page: Node) -> Node {
    account_anchors().scroll_view(class, page)
}

fn account_anchored(index: usize, node: Node) -> Node {
    account_anchors().anchored(index, node)
}

fn accessibility_anchors() -> &'static Anchors {
    ACCESSIBILITY_ANCHORS.with(|anchors| *anchors)
}

fn reset_accessibility_scroll() {
    accessibility_anchors().reset();
}

fn active_accessibility_subnav() -> usize {
    accessibility_anchors().active()
}

fn jump_accessibility_to(index: usize, rebuild: impl FnOnce()) {
    accessibility_anchors().jump_to(index, rebuild);
}

fn accessibility_scroll_view(class: &'static str, page: Node) -> Node {
    accessibility_anchors().scroll_view(class, page)
}

fn accessibility_anchored(index: usize, node: Node) -> Node {
    accessibility_anchors().anchored(index, node)
}

fn system_anchors() -> &'static Anchors {
    SYSTEM_ANCHORS.with(|anchors| *anchors)
}

fn reset_system_scroll() {
    system_anchors().reset();
}

fn active_system_subnav() -> usize {
    system_anchors().active()
}

fn jump_system_to(index: usize, rebuild: impl FnOnce()) {
    system_anchors().jump_to(index, rebuild);
}

fn system_scroll_view(class: &'static str, page: Node) -> Node {
    system_anchors().scroll_view(class, page)
}

fn system_anchored(index: usize, node: Node) -> Node {
    system_anchors().anchored(index, node)
}

#[allow(clippy::too_many_arguments)]
pub fn build_logout_confirm(
    open: ToggleState,
    settings_ui: &Signal<SettingsUiState>,
    on_log_out: Rc<dyn Fn()>,
) -> Node {
    let settings_ui = settings_ui.clone();
    let close = move || settings_ui.update(|ui| ui.logout_confirm = ui.logout_confirm.set(false));
    ConfirmModalProps::new(
        requiem_i18n::t!("settings-modal-log-out"),
        requiem_i18n::t!("settings-modal-log-out"),
        close,
        open,
    )
    .message(requiem_i18n::t!("settings-modal-are-you-sure-you-want-to"))
    .critical()
    .on_confirm(move || on_log_out())
    .build()
}

pub fn build(
    state: &AppState,
    fonts: &Fonts,
    images: &ImageCache,
    backend: &BackendConfig,
    open: ToggleState,
    on_dismiss: Rc<dyn Fn()>,
    settings_ui: &Signal<SettingsUiState>,
    queries: &QueryClient,
    http: Option<&HttpClient>,
    account_popout: &account_popout::AccountPopoutState,
    emoji_picker: &emoji_picker::EmojiPickerState,
) -> Node {
    let category = settings_ui.get().category;
    let sidebar = build_sidebar(state, fonts, images, backend, &category, settings_ui);

    let sub_page = settings_ui.get().sub_page;

    let page = match sub_page {
        Some(SettingsSubPage::LoggedInDevices) => build_devices_page(state, queries, http),
        None if category == super::profile_settings::PROFILES_CATEGORY => {
            super::profile_settings::build_page(
                state,
                fonts,
                images,
                backend,
                settings_ui,
                queries,
                http,
                account_popout,
                emoji_picker,
            )
        }
        None if category == ACCOUNT_CATEGORY => {
            build_account_page(state, settings_ui, queries, http)
        }
        None if category == ACCESSIBILITY_CATEGORY => build_accessibility_page(settings_ui),
        None if category == APPEARANCE_CATEGORY => {
            build_appearance_page(settings_ui, queries, http)
        }
        None if category == SYSTEM_CATEGORY => build_system_page(),
        None if category == VOICE_CATEGORY => voice_settings::build_page(settings_ui),
        None if category == NOTIFICATIONS_CATEGORY => {
            super::notification_settings::build_page(settings_ui)
        }
        None if category == APP_UPDATES_CATEGORY => super::update_settings::build_page(),
        None if category == LANGUAGE_CATEGORY => build_language_page(),
        None if category == DEVELOPER_CATEGORY => build_developer_page(),
        None if category == PLUGINS_CATEGORY => div()
            .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
            .class(settings_modal::SETTINGS_PAGE_WIDE)
            .child(plugins_settings::build_page(
                state,
                Some({
                    let install = settings_ui.peek().plugin_install;
                    Rc::new(move || pick_plugin_folder(&install))
                }),
            )),
        None => build_unimplemented_page(&category),
    };

    let content_page = if sub_page.is_none() && category == VOICE_CATEGORY {
        voice_settings::scroll_view(settings_modal::SETTINGS_CONTENT_SCROLL, page)
    } else if sub_page.is_none() && category == NOTIFICATIONS_CATEGORY {
        voice_settings::on_leave();
        super::notification_settings::scroll_view(settings_modal::SETTINGS_CONTENT_SCROLL, page)
    } else if sub_page.is_none() && category == APPEARANCE_CATEGORY {
        voice_settings::on_leave();
        appearance_scroll_view(settings_modal::SETTINGS_CONTENT_SCROLL, page)
    } else if sub_page.is_none() && category == ACCOUNT_CATEGORY {
        voice_settings::on_leave();
        account_scroll_view(settings_modal::SETTINGS_CONTENT_SCROLL, page)
    } else if sub_page.is_none() && category == ACCESSIBILITY_CATEGORY {
        voice_settings::on_leave();
        accessibility_scroll_view(settings_modal::SETTINGS_CONTENT_SCROLL, page)
    } else if sub_page.is_none() && category == SYSTEM_CATEGORY {
        voice_settings::on_leave();
        system_scroll_view(settings_modal::SETTINGS_CONTENT_SCROLL, page)
    } else {
        voice_settings::on_leave();

        scroll_view()
            .class(settings_modal::SETTINGS_CONTENT_SCROLL)
            .dom_id(format!(
                "settings-content-{category}-{}",
                sub_page.is_some()
            ))
            .child(page)
    };

    let on_back: Option<Rc<dyn Fn()>> = sub_page.map(|_| {
        let settings_ui = settings_ui.clone();
        Rc::new(move || {
            settings_ui.update(|ui| ui.sub_page = None);
        }) as Rc<dyn Fn()>
    });

    let mut content = div().class(settings_modal::SETTINGS_CONTENT).children([
        build_content_header(&category, sub_page, on_back, on_dismiss.clone()),
        content_page,
    ]);

    if sub_page.is_none() && category == super::profile_settings::PROFILES_CATEGORY {
        content = content.child(
            div().class(profile_settings::BAR_WRAP).child(
                super::profile_settings::build_bottom_bar(state, settings_ui, queries, http)
                    .class(profile_settings::BAR_HOST),
            ),
        );
    }
    let body = div()
        .class(settings_modal::SETTINGS_BODY)
        .children([sidebar, content]);

    ModalProps::default()
        .size(ModalSize::Bare)
        .panel_class(settings_modal::SETTINGS_MODAL.to_string())
        .header(false)
        .dismissable(true)
        .on_dismiss(move || on_dismiss())
        .open(open)
        .body(body)
        .build()
}

pub(super) fn build_content_header(
    title: &str,
    sub_page: Option<SettingsSubPage>,
    on_back: Option<Rc<dyn Fn()>>,
    on_dismiss: Rc<dyn Fn()>,
) -> Node {
    let mut title_children: Vec<Node> = Vec::new();
    if let Some(back) = on_back {
        let arrow =
            icon(ARROW_SMALL_LEFT, TEXT_SECONDARY).class(settings_modal::SETTINGS_CLOSE_ICON);
        title_children.push(
            ButtonProps::default()
                .variant(ButtonVariant::Bare)
                .extra_classes(vec![
                    modal::MODAL_CLOSE_BTN.to_string(),
                    settings_modal::SETTINGS_CLOSE_BTN.to_string(),
                ])
                .on_click(move || back())
                .build()
                .child(arrow),
        );
    }
    match sub_page {
        Some(sub_page) => {
            title_children.push(
                TextProps::styled(requiem_i18n::text(title), TextVariant::TEXT_MD_NORMAL)
                    .color(TEXT_SECONDARY)
                    .build(),
            );
            title_children.push(
                TextProps::styled("/".to_string(), TextVariant::TEXT_MD_NORMAL)
                    .color(TEXT_SECONDARY)
                    .build(),
            );
            title_children.push(
                TextProps::styled(sub_page.title().to_string(), TextVariant::TEXT_MD_MEDIUM)
                    .color(TEXT_DEFAULT)
                    .build(),
            );
        }
        None => {
            title_children.push(
                TextProps::styled(requiem_i18n::text(title), TextVariant::TEXT_MD_MEDIUM)
                    .color(TEXT_STRONG)
                    .build(),
            );
        }
    }
    let title_row = div()
        .class(settings_modal::SETTINGS_CONTENT_TITLE)
        .children(title_children);

    let close_icon = icon(X_LARGE, TEXT_SECONDARY)
        .classes([modal::MODAL_CLOSE_ICON, settings_modal::SETTINGS_CLOSE_ICON]);
    let close_btn = ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .extra_classes(vec![
            modal::MODAL_CLOSE_BTN.to_string(),
            settings_modal::SETTINGS_CLOSE_BTN.to_string(),
        ])
        .on_click(move || on_dismiss())
        .build()
        .child(close_icon);

    div()
        .class(settings_modal::SETTINGS_CONTENT_HEADER)
        .children([title_row, close_btn])
}

fn build_account_page(
    state: &AppState,
    settings_ui: &Signal<SettingsUiState>,
    queries: &QueryClient,
    http: Option<&HttpClient>,
) -> Node {
    let user = state.users.current.get();
    let user = user.as_ref();
    let username = user.map_or_else(|| "—".to_string(), |u| u.username.clone());

    let email = user.and_then(|u| u.email.clone());
    let phone = user.and_then(|u| u.phone.clone());
    let email_verified = user.and_then(|u| u.verified).unwrap_or(false);

    let revealed = settings_ui.get().email_revealed;

    let mut account_info_rows = Vec::new();

    if !email_verified {
        account_info_rows.push(build_unverified_email_banner());
    }
    account_info_rows.push(build_info_row(
        &requiem_i18n::t!("settings-modal-username"),
        &username,
        None,
        &requiem_i18n::t!("settings-modal-edit"),
        settings_modal::SETTINGS_FIELD_ROW_USERNAME,
    ));
    account_info_rows.push(build_email_row(email.as_deref(), revealed, settings_ui));
    account_info_rows.push(build_phone_row(phone.as_deref(), settings_ui));

    let account_info = build_section_group(
        &requiem_i18n::t!("settings-modal-account-info"),
        account_info_rows,
    );

    let mfa_enabled = user.and_then(|u| u.mfa_enabled).unwrap_or(false);
    let password_security = build_section_group(
        &requiem_i18n::t!("settings-modal-password-security"),
        vec![
            build_info_row(
                &requiem_i18n::t!("settings-modal-password"),
                "",
                None,
                &requiem_i18n::t!("settings-modal-edit"),
                settings_modal::SETTINGS_FIELD_ROW_PASSWORD,
            ),
            build_chevron_row(
                &requiem_i18n::t!("settings-modal-multi-factor-authentication"),
                None,
                &if mfa_enabled {
                    requiem_i18n::t!("settings-modal-manage")
                } else {
                    requiem_i18n::t!("settings-modal-set-up")
                },
            ),
            build_devices_row(queries, http, settings_ui),
        ],
    );

    let account_standing = build_account_standing_section();

    let family_center = build_section_group(
        &requiem_i18n::t!("settings-modal-family-center"),
        vec![build_chevron_row(
            &requiem_i18n::t!("settings-modal-set-up-family-center"),
            Some(&requiem_i18n::t!(
                "settings-modal-stay-informed-about-your-teen-s"
            )),
            "",
        )],
    );

    let sections = [
        account_anchored(0, account_info),
        account_anchored(1, password_security),
        account_anchored(2, account_standing),
        account_anchored(3, family_center),
    ];
    let mut children = Vec::with_capacity(sections.len() * 2);
    for (index, section) in sections.into_iter().enumerate() {
        if index > 0 {
            children.push(divider());
        }
        children.push(section);
    }
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .children(children)
}

fn build_account_standing_section() -> Node {
    let leading = build_leading_icon(CIRCLE_QUESTION, TEXT_MUTED);
    let row = build_chevron_row_with_leading(
        Some(leading),
        &requiem_i18n::t!("settings-modal-loading"),
        Some(&requiem_i18n::t!(
            "settings-modal-loading-your-account-standing"
        )),
        "",
    );
    build_section_group(
        &requiem_i18n::t!("settings-modal-account-standing"),
        vec![row],
    )
}

fn build_leading_icon(path: Icon, color: Color) -> Node {
    let glyph = icon(path, color).class(settings_modal::SETTINGS_INFO_ROW_LEADING_ICON);
    div()
        .class(settings_modal::SETTINGS_INFO_ROW_LEADING)
        .child(glyph)
}

fn divider() -> Node {
    div().class(settings_modal::SETTINGS_SECTION_DIVIDER)
}

fn build_section_group(title: &str, rows: Vec<Node>) -> Node {
    let heading_node = TextProps::new(title.to_string(), 24.0_f32)
        .color(TEXT_STRONG)
        .build()
        .class(settings_modal::SETTINGS_SECTION_HEADING);
    let heading_divider = div().class(settings_modal::SETTINGS_SECTION_HEADING_DIVIDER);
    let rows_container = div()
        .class(settings_modal::SETTINGS_SECTION_ROWS)
        .children(rows);
    StackProps::vertical()
        .gap(0)
        .full_width(false)
        .build()
        .children([heading_node, heading_divider, rows_container])
}

fn build_unverified_email_banner() -> Node {
    let title = TextProps::styled(
        requiem_i18n::t!("settings-modal-unverified-email").to_string(),
        TextVariant::TEXT_MD_MEDIUM,
    )
    .color(TEXT_STRONG)
    .build();

    let body = TextProps::styled(
        requiem_i18n::t!("settings-modal-please-check-your-email-and-follow").to_string(),
        TextVariant::TEXT_SM_MEDIUM,
    )
    .color(TEXT_DEFAULT)
    .build();
    let text_col = div()
        .class(settings_modal::SETTINGS_WARNING_TEXT)
        .children([title, body]);
    let resend_btn = ButtonProps::new(
        ButtonVariant::Secondary,
        requiem_i18n::t!("settings-modal-resend-verification-email"),
        || {},
    )
    .build();
    help_message_warning(
        HelpMessageProps::default().content(
            StackProps::horizontal()
                .align(Align::Center)
                .full_width(false)
                .build()
                .children([text_col, resend_btn]),
        ),
    )
}

fn build_info_row(
    label: &str,
    value: &str,
    link: Option<&str>,
    action_label: &str,
    column_class: &str,
) -> Node {
    let link = link.map(|label| (label, Rc::new(|| {}) as Rc<dyn Fn()>));
    build_info_row_with_link(label, value, link, action_label, column_class)
}

fn build_info_row_with_link(
    label: &str,
    value: &str,
    link: Option<(&str, Rc<dyn Fn()>)>,
    action_label: &str,
    column_class: &str,
) -> Node {
    let label_node = TextProps::styled(label.to_string(), TextVariant::TEXT_MD_MEDIUM)
        .color(TEXT_STRONG)
        .build();

    let mut value_group_children = Vec::new();
    if !value.is_empty() {
        value_group_children.push(
            TextProps::styled(value.to_string(), TextVariant::TEXT_MD_MEDIUM)
                .color(TEXT_DEFAULT)
                .build(),
        );
    }
    if let Some((link_label, on_click)) = link {
        value_group_children.push(build_link(link_label, on_click));
    }
    let value_group = StackProps::horizontal()
        .align(Align::Center)
        .gap(4)
        .full_width(false)
        .build()
        .children(value_group_children);

    let edit_btn = ButtonProps::default()
        .variant(ButtonVariant::Secondary)
        .label(action_label.to_string())
        .build();
    let control = StackProps::horizontal()
        .align(Align::Center)
        .justify(Justify::End)
        .gap(16)
        .full_width(false)
        .build()
        .children([value_group, edit_btn]);

    div()
        .classes(vec![
            settings_modal::SETTINGS_FIELD_ROW.to_string(),
            column_class.to_string(),
        ])
        .children([label_node, control])
}

fn build_email_row(
    email: Option<&str>,
    revealed: bool,
    settings_ui: &Signal<SettingsUiState>,
) -> Node {
    let Some(email) = email else {
        return build_info_row(
            &requiem_i18n::t!("settings-modal-email"),
            &requiem_i18n::t!("settings-modal-you-haven-t-added-an-email"),
            None,
            &requiem_i18n::t!("settings-modal-add"),
            settings_modal::SETTINGS_FIELD_ROW_EMAIL,
        );
    };

    let displayed = if revealed {
        email.to_string()
    } else {
        User::censor_email(email)
    };
    let link_label = if revealed {
        requiem_i18n::t!("settings-modal-hide")
    } else {
        requiem_i18n::t!("settings-modal-reveal")
    };

    let on_toggle: Rc<dyn Fn()> = {
        let settings_ui = settings_ui.clone();
        Rc::new(move || {
            settings_ui.update(|ui| ui.email_revealed = !ui.email_revealed);
        })
    };

    build_info_row_with_link(
        &requiem_i18n::t!("settings-modal-email"),
        &displayed,
        Some((link_label.as_str(), on_toggle)),
        &requiem_i18n::t!("settings-modal-edit"),
        settings_modal::SETTINGS_FIELD_ROW_EMAIL,
    )
}

/// Never leak a phone number by accident: only the last four digits survive,
/// and revealing them is an explicit, per-row action just like email.
fn censor_phone(phone: &str) -> String {
    let digits: String = phone.chars().filter(char::is_ascii_digit).collect();
    if digits.len() <= 4 {
        return "•".repeat(digits.len());
    }
    let visible = digits.chars().rev().take(4).collect::<Vec<_>>();
    let hidden = digits.len() - visible.len();
    format!(
        "{}{}",
        "•".repeat(hidden),
        visible.into_iter().rev().collect::<String>()
    )
}

fn build_phone_row(phone: Option<&str>, settings_ui: &Signal<SettingsUiState>) -> Node {
    let Some(phone) = phone else {
        return build_info_row(
            &requiem_i18n::t!("settings-modal-phone-number"),
            &requiem_i18n::t!("settings-modal-you-haven-t-added-a-phone"),
            None,
            &requiem_i18n::t!("settings-modal-add"),
            settings_modal::SETTINGS_FIELD_ROW_PHONE,
        );
    };

    let revealed = settings_ui.get().phone_revealed;
    let displayed = if revealed {
        phone.to_string()
    } else {
        censor_phone(phone)
    };
    let link_label = if revealed {
        requiem_i18n::t!("settings-modal-hide")
    } else {
        requiem_i18n::t!("settings-modal-reveal")
    };
    let on_toggle: Rc<dyn Fn()> = {
        let settings_ui = settings_ui.clone();
        Rc::new(move || {
            settings_ui.update(|ui| ui.phone_revealed = !ui.phone_revealed);
        })
    };

    build_info_row_with_link(
        &requiem_i18n::t!("settings-modal-phone-number"),
        &displayed,
        Some((link_label.as_str(), on_toggle)),
        &requiem_i18n::t!("settings-modal-edit"),
        settings_modal::SETTINGS_FIELD_ROW_PHONE,
    )
}

fn build_devices_row(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    settings_ui: &Signal<SettingsUiState>,
) -> Node {
    let trailing = match http {
        Some(http) => {
            let http = http.clone();
            let result = queries.query_default::<SessionsResponse, _, RestError>(
                SESSIONS_QUERY_KEY,
                move || async move { auth::get_sessions(&http).await },
            );
            match (result.data.as_deref(), result.is_loading) {
                (Some(sessions), _) => device_count_label(sessions.user_sessions.len()),
                (None, true) => String::new(),
                (None, false) => requiem_i18n::t!("settings-modal-manage").to_string(),
            }
        }

        None => match queries.peek::<SessionsResponse>(SESSIONS_QUERY_KEY) {
            Some(sessions) => device_count_label(sessions.user_sessions.len()),
            None => requiem_i18n::t!("settings-modal-manage").to_string(),
        },
    };

    let on_click: Rc<dyn Fn()> = {
        let settings_ui = settings_ui.clone();
        Rc::new(move || {
            settings_ui.update(|ui| ui.sub_page = Some(SettingsSubPage::LoggedInDevices));
        })
    };

    build_chevron_row_with(
        None,
        &requiem_i18n::t!("settings-modal-logged-in-devices"),
        None,
        &trailing,
        Some(on_click),
    )
}

fn build_devices_page(state: &AppState, queries: &QueryClient, http: Option<&HttpClient>) -> Node {
    let heading = TextProps::new(
        SettingsSubPage::LoggedInDevices.title().to_string(),
        24.0_f32,
    )
    .color(TEXT_STRONG)
    .build();
    let description = TextProps::styled(
        requiem_i18n::t!("settings-modal-these-are-all-the-devices-that").to_string(),
        TextVariant::TEXT_SM_NORMAL,
    )
    .color(TEXT_SECONDARY)
    .build();
    let intro = StackProps::vertical()
        .full_width(false)
        .build()
        .children([heading, description]);

    let mut children = vec![intro];

    let sessions = match http {
        Some(http) => {
            let http_for_query = http.clone();
            queries
                .query_default::<SessionsResponse, _, RestError>(
                    SESSIONS_QUERY_KEY,
                    move || async move { auth::get_sessions(&http_for_query).await },
                )
                .data
        }

        None => queries.peek::<SessionsResponse>(SESSIONS_QUERY_KEY),
    };

    match sessions {
        Some(sessions) => {
            let auth_session_id_hash = state.connection.auth_session_id_hash.get();
            let current_hash = auth_session_id_hash.as_deref();
            let (current, others): (Vec<_>, Vec<_>) = sessions
                .user_sessions
                .iter()
                .partition(|s| current_hash.is_some_and(|hash| hash == s.id_hash));

            if let Some(session) = current.first() {
                children.push(build_device_group(
                    &requiem_i18n::t!("settings-modal-current-device"),
                    vec![build_device_row(session, None)],
                ));
            }

            let note = build_older_devices_note();
            if others.is_empty() {
                children.push(note);
            } else {
                let mut rows: Vec<Node> = others
                    .iter()
                    .map(|session| {
                        let on_revoke =
                            revoke_handler(queries, http, vec![session.id_hash.clone()]);
                        build_device_row(session, Some(on_revoke))
                    })
                    .collect();
                rows.push(note);
                children.push(build_device_group(
                    &requiem_i18n::t!("settings-modal-other-devices"),
                    rows,
                ));
            }
            children.push(build_logout_all_section(queries, http, &sessions));
        }
        None => {
            children.push(
                TextProps::styled(
                    requiem_i18n::t!("settings-modal-loading-your-devices").to_string(),
                    TextVariant::TEXT_MD_NORMAL,
                )
                .color(TEXT_SECONDARY)
                .build(),
            );
        }
    }

    div()
        .class(settings_modal::SETTINGS_DEVICES_PAGE)
        .children(children)
}

fn revoke_handler(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    hashes: Vec<String>,
) -> Rc<dyn Fn()> {
    let Some(http) = http.cloned() else {
        return Rc::new(|| {});
    };
    let queries = queries.clone();
    Rc::new(move || {
        let http = http.clone();
        let hashes = hashes.clone();
        queries.mutate(vec![SESSIONS_QUERY_KEY.to_string()], move || async move {
            auth::revoke_sessions(&http, &hashes).await
        });
    })
}

fn build_device_group(label: &str, rows: Vec<Node>) -> Node {
    let label_node = TextProps::styled(label.to_string(), TextVariant::TEXT_MD_SEMIBOLD)
        .color(TEXT_MUTED)
        .build();
    let list = StackProps::vertical()
        .gap(24)
        .full_width(false)
        .build()
        .children(rows);
    StackProps::vertical()
        .gap(24)
        .full_width(false)
        .build()
        .children([label_node, list])
}

fn build_device_row(session: &AuthSession, on_revoke: Option<Rc<dyn Fn()>>) -> Node {
    let icon_node = icon(SCREEN, TEXT_DEFAULT).class(settings_modal::SETTINGS_DEVICE_ICON);

    let os = session
        .client_info
        .os
        .clone()
        .unwrap_or_else(|| requiem_i18n::t!("settings-modal-unknown").to_string());
    let mut title_children = vec![
        TextProps::styled(os, TextVariant::TEXT_MD_SEMIBOLD)
            .color(TEXT_STRONG)
            .build(),
    ];
    if let Some(platform) = session.client_info.platform.as_deref() {
        title_children.push(
            TextProps::styled("•".to_string(), TextVariant::TEXT_MD_MEDIUM)
                .color(TEXT_SECONDARY)
                .build(),
        );
        title_children.push(
            TextProps::styled(platform.to_string(), TextVariant::TEXT_MD_MEDIUM)
                .color(TEXT_SECONDARY)
                .build(),
        );
    }
    let title = StackProps::horizontal()
        .align(Align::Center)
        .full_width(false)
        .build()
        .children(title_children);

    let subtitle_text = session
        .client_info
        .location
        .clone()
        .unwrap_or_else(|| requiem_i18n::t!("settings-modal-unknown-location").to_string());
    let subtitle = TextProps::styled(subtitle_text, TextVariant::TEXT_SM_NORMAL)
        .color(TEXT_MUTED)
        .build();
    let stack = div()
        .class(settings_modal::SETTINGS_DEVICE_STACK)
        .children([title, subtitle]);

    let mut row_children = vec![icon_node, stack];
    if let Some(on_revoke) = on_revoke {
        let glyph =
            icon(X_SMALL, TEXT_SECONDARY).class(settings_modal::SETTINGS_DEVICE_REVOKE_ICON);
        row_children.push(
            ButtonProps::default()
                .variant(ButtonVariant::Bare)
                .extra_classes(vec![settings_modal::SETTINGS_DEVICE_REVOKE.to_string()])
                .on_click(move || on_revoke())
                .build()
                .child(glyph),
        );
    }

    div()
        .class(settings_modal::SETTINGS_DEVICE_ROW)
        .children(row_children)
}

fn build_older_devices_note() -> Node {
    let icon_node = icon(SCREEN, TEXT_SECONDARY).class(settings_modal::SETTINGS_DEVICE_ICON);
    let title = TextProps::styled(
        requiem_i18n::t!("settings-modal-some-older-devices-may-not-be").to_string(),
        TextVariant::TEXT_MD_SEMIBOLD,
    )
    .color(TEXT_STRONG)
    .build();

    let lead = TextProps::styled(
        requiem_i18n::t!("settings-modal-to-log-them-out-please").to_string(),
        TextVariant::TEXT_SM_NORMAL,
    )
    .color(TEXT_MUTED)
    .build();
    let link = TextProps::styled(
        requiem_i18n::t!("settings-modal-change-your-password").to_string(),
        TextVariant::TEXT_SM_NORMAL,
    )
    .color(TEXT_ANCHOR)
    .build();
    let sub = StackProps::horizontal()
        .align(Align::Center)
        .gap(0)
        .full_width(false)
        .build()
        .children([lead, link]);
    let stack = div()
        .class(settings_modal::SETTINGS_DEVICE_STACK)
        .children([title, sub]);
    div()
        .class(settings_modal::SETTINGS_DEVICE_ROW)
        .children([icon_node, stack])
}

fn build_logout_all_section(
    queries: &QueryClient,
    http: Option<&HttpClient>,
    sessions: &SessionsResponse,
) -> Node {
    let title = TextProps::styled(
        requiem_i18n::t!("settings-modal-log-out-of-all-known-devices").to_string(),
        TextVariant::TEXT_MD_MEDIUM,
    )
    .color(TEXT_STRONG)
    .build();
    let body = TextProps::styled(
        requiem_i18n::t!("settings-modal-you-ll-have-to-log-back").to_string(),
        TextVariant::TEXT_SM_NORMAL,
    )
    .color(TEXT_MUTED)
    .build();

    let all_hashes: Vec<String> = sessions
        .user_sessions
        .iter()
        .map(|s| s.id_hash.clone())
        .collect();
    let on_click = revoke_handler(queries, http, all_hashes);

    let button_node = ButtonProps::default()
        .variant(ButtonVariant::CriticalPrimary)
        .size(ButtonSize::Small)
        .label(requiem_i18n::t!("settings-modal-log-out-all-known-devices").to_string())
        .on_click(move || on_click())
        .build();

    div()
        .class(settings_modal::SETTINGS_LOGOUT_ALL)
        .children([title, body, button_node])
}

fn device_count_label(count: usize) -> String {
    if count == 1 {
        requiem_i18n::t!("settings-modal-1-device").to_string()
    } else {
        requiem_i18n::t!("settings-modal-n-devices", count = count)
    }
}

thread_local! {

    static SMOOTH_SCROLLING: (Signal<bool>, Cell<ToggleState>) = {
        let on = scroll_animation::smooth_scrolling();
        (requiem_ui_signal::signal(on), Cell::new(ToggleState::new(on)))
    };
    static M3E_SWITCHES: (Signal<bool>, Cell<ToggleState>) = {
        let on = prefs::m3e_switches();
        (requiem_ui_signal::signal(on), Cell::new(ToggleState::new(on)))
    };
    static ACCESSIBILITY_CONTRAST_OPEN: Signal<bool> = requiem_ui_signal::signal(false);
    static DENSITY_OPEN: Signal<bool> = requiem_ui_signal::signal(false);
    static SPOILER_OPEN: Signal<bool> = requiem_ui_signal::signal(false);
}

fn accessibility_note(text: &str) -> Node {
    div().class(settings_modal::SETTINGS_INFO_ROW).child(
        TextProps::styled(text.to_string(), TextVariant::TEXT_SM_NORMAL)
            .color(TEXT_SECONDARY)
            .build(),
    )
}

fn settings_label(text: &str) -> Node {
    div().class(settings_modal::SETTINGS_INFO_ROW).child(
        TextProps::styled(text.to_string(), TextVariant::TEXT_MD_MEDIUM)
            .color(TEXT_STRONG)
            .build(),
    )
}

fn cosmetic_switch(
    identity: &'static str,
    on: bool,
    label: String,
    description: String,
    apply: fn(bool),
    refresh: Rc<dyn Fn()>,
) -> Node {
    SwitchProps::new(appearance_toggle(identity, on), move |on: bool| {
        apply(on);
        refresh();
    })
    .label(label)
    .description(description)
    .build()
}

fn build_accessibility_page(settings_ui: &Signal<SettingsUiState>) -> Node {
    let refresh = {
        let settings_ui = settings_ui.clone();
        Rc::new(move || {
            prefs::apply_theme();
            settings_ui.update(|_| {});
        }) as Rc<dyn Fn()>
    };

    let smooth_switch = Node::reactive(move || {
        let (value, toggle) =
            SMOOTH_SCROLLING.with(|(value, toggle)| (value.clone(), toggle.get()));
        let on = value.get();
        let state = toggle.set(on);
        SMOOTH_SCROLLING.with(|(_, toggle)| toggle.set(state));
        SwitchProps::new(state, move |on: bool| {
            scroll_animation::set_smooth_scrolling(on);
            value.set(on);
        })
        .label(requiem_i18n::t!("settings-modal-smooth-scrolling").to_string())
        .description(requiem_i18n::t!("settings-modal-glide-when-you-scroll-with-the").to_string())
        .build()
    });

    let show_indicators = {
        let refresh = refresh.clone();
        Node::reactive(move || {
            let refresh = refresh.clone();
            SwitchProps::new(
                appearance_toggle(
                    "show-on-off-indicators",
                    prefs::show_on_off_indicators(),
                ),
                move |on: bool| {
                    prefs::set_show_on_off_indicators(on);
                    refresh();
                },
            )
            .label(requiem_i18n::t!("settings-modal-show-on-off-indicators").to_string())
            .description(
                requiem_i18n::t!("settings-modal-show-on-off-indicators-description").to_string(),
            )
            .build()
        })
    };

    let m3e_switch = {
        let refresh = refresh.clone();
        Node::reactive(move || {
            let refresh = refresh.clone();
            let (value, toggle) =
                M3E_SWITCHES.with(|(value, toggle)| (value.clone(), toggle.get()));
            let on = value.get();
            let state = toggle.set(on);
            M3E_SWITCHES.with(|(_, toggle)| toggle.set(state));
            SwitchProps::new(state, move |on: bool| {
                prefs::set_m3e_switches(on);
                value.set(on);
                refresh();
            })
            .label(requiem_i18n::t!("settings-modal-m3e-style-switches").to_string())
            .description(
                requiem_i18n::t!("settings-modal-m3e-style-switches-description").to_string(),
            )
            .build()
        })
    };

    let reduce_motion = {
        let refresh = refresh.clone();
        Node::reactive(move || {
            let refresh = refresh.clone();
            SwitchProps::new(
                appearance_toggle("accessibility-reduce-motion", prefs::reduce_motion()),
                move |on: bool| {
                    prefs::set_reduce_motion(on);
                    scroll_animation::set_smooth_scrolling(!on);
                    SMOOTH_SCROLLING.with(|(value, toggle)| {
                        value.set(!on);
                        toggle.set(ToggleState::new(!on));
                    });
                    refresh();
                },
            )
            .label(requiem_i18n::t!("settings-modal-reduce-motion").to_string())
            .description(
                requiem_i18n::t!("settings-modal-reduce-motion-description").to_string(),
            )
            .build()
        })
    };

    let dynamic_color = {
        let refresh = refresh.clone();
        Node::reactive(move || {
            let refresh = refresh.clone();
            SwitchProps::new(
                appearance_toggle("accessibility-dynamic-color", prefs::dynamic_color()),
                move |on: bool| {
                    prefs::set_dynamic_color(on);
                    refresh();
                },
            )
            .label(requiem_i18n::t!("settings-modal-dynamic-color").to_string())
            .description(
                requiem_i18n::t!("settings-modal-dynamic-color-description").to_string(),
            )
            .build()
        })
    };

    let contrast_open = ACCESSIBILITY_CONTRAST_OPEN.with(|slot| slot.clone());
    let contrast_select = {
        let open = contrast_open.clone();
        let refresh = refresh.clone();
        SelectProps::new(
            {
                let open = open.clone();
                move || open.set(!open.peek())
            },
            move |value: String| {
                open.set(false);
                let contrast = match value.as_str() {
                    "reduced" => Some(-0.5),
                    "medium" => Some(0.5),
                    "high" => Some(1.0),
                    _ => None,
                };
                prefs::set_contrast(contrast);
                refresh();
            },
        )
        .options(vec![
            SelectOption::new(
                "default",
                requiem_i18n::t!("settings-modal-contrast-default"),
            ),
            SelectOption::new(
                "medium",
                requiem_i18n::t!("settings-modal-contrast-medium"),
            ),
            SelectOption::new("high", requiem_i18n::t!("settings-modal-contrast-high")),
            SelectOption::new(
                "reduced",
                requiem_i18n::t!("settings-modal-contrast-reduced"),
            ),
        ])
        .selected(
            match prefs::contrast() {
                Some(value) if value <= -0.25 => "reduced",
                Some(value) if value >= 0.75 => "high",
                Some(value) if value >= 0.25 => "medium",
                _ => "default",
            }
            .to_string(),
        )
        .open(contrast_open.get())
        .build()
    };
    let contrast = FormItemProps::new(
        requiem_i18n::t!("settings-modal-contrast"),
        contrast_select,
    )
    .build();

    let sound_refresh = refresh.clone();
    let sound_switch = Node::reactive(move || {
        let refresh = sound_refresh.clone();
        let enabled = !notification_settings::get().disable_all_sounds;
        SwitchProps::new(
            appearance_toggle("accessibility-sounds", enabled),
            move |on: bool| {
                notification_settings::update(|settings| settings.disable_all_sounds = !on);
                refresh();
            },
        )
        .label(requiem_i18n::t!("settings-modal-notification-sounds").to_string())
        .build()
    });

    let profile_collectibles = vec![
        cosmetic_switch(
            "show-avatar-decorations",
            prefs::show_avatar_decorations(),
            requiem_i18n::t!("settings-modal-show-avatar-decorations").to_string(),
            requiem_i18n::t!("settings-modal-show-avatar-decorations-description").to_string(),
            prefs::set_show_avatar_decorations,
            refresh.clone(),
        ),
        cosmetic_switch(
            "show-profile-effects",
            prefs::show_profile_effects(),
            requiem_i18n::t!("settings-modal-show-profile-effects").to_string(),
            requiem_i18n::t!("settings-modal-show-profile-effects-description").to_string(),
            prefs::set_show_profile_effects,
            refresh.clone(),
        ),
        cosmetic_switch(
            "show-profile-frames",
            prefs::show_profile_frames(),
            requiem_i18n::t!("settings-modal-show-profile-frames").to_string(),
            requiem_i18n::t!("settings-modal-show-profile-frames-description").to_string(),
            prefs::set_show_profile_frames,
            refresh.clone(),
        ),
        cosmetic_switch(
            "show-nameplates",
            prefs::show_nameplates(),
            requiem_i18n::t!("settings-modal-show-nameplates").to_string(),
            requiem_i18n::t!("settings-modal-show-nameplates-description").to_string(),
            prefs::set_show_nameplates,
            refresh.clone(),
        ),
        cosmetic_switch(
            "show-display-name-styles",
            prefs::show_display_name_styles(),
            requiem_i18n::t!("settings-modal-show-display-name-styles").to_string(),
            requiem_i18n::t!("settings-modal-show-display-name-styles-description").to_string(),
            prefs::set_show_display_name_styles,
            refresh.clone(),
        ),
    ];

    let sections = [
        accessibility_anchored(
            0,
            build_section_group(
                &requiem_i18n::t!("settings-modal-text-readability"),
                vec![accessibility_note(&requiem_i18n::t!(
                    "settings-modal-text-readability-note"
                ))],
            ),
        ),
        accessibility_anchored(
            1,
            build_section_group(
                &requiem_i18n::t!("settings-modal-visual-density"),
                vec![FormItemProps::new(
                    requiem_i18n::t!("settings-modal-message-display"),
                    {
                        let open = DENSITY_OPEN.with(|slot| slot.clone());
                        let refresh = refresh.clone();
                        SelectProps::new(
                            {
                                let open = open.clone();
                                move || open.set(!open.peek())
                            },
                            move |value: String| {
                                open.set(false);
                                prefs::set_message_display(&value);
                                refresh();
                            },
                        )
                        .options(vec![
                            SelectOption::new(
                                "cozy",
                                requiem_i18n::t!("settings-modal-message-display-cozy"),
                            ),
                            SelectOption::new(
                                "compact",
                                requiem_i18n::t!("settings-modal-message-display-compact"),
                            ),
                        ])
                        .selected(prefs::message_display())
                        .open(DENSITY_OPEN.with(|slot| slot.get()))
                        .build()
                    },
                )
                .build(),
                show_indicators,
            ]),
        ),
        accessibility_anchored(
            2,
            build_section_group(
                &requiem_i18n::t!("settings-modal-color-contrast"),
                vec![dynamic_color, contrast],
            ),
        ),
        accessibility_anchored(
            3,
            build_section_group(
                &requiem_i18n::t!("settings-modal-reduced-motion-section"),
                vec![reduce_motion, smooth_switch, m3e_switch],
            ),
        ),
        accessibility_anchored(
            4,
            build_section_group(
                &requiem_i18n::t!("settings-modal-audio-screen-reader"),
                vec![
                    sound_switch,
                    accessibility_note(&requiem_i18n::t!("settings-modal-screen-reader-note")),
                ],
            ),
        ),
        accessibility_anchored(
            5,
            build_section_group(
                &requiem_i18n::t!("settings-modal-profile-collectibles"),
                profile_collectibles,
            ),
        ),
    ];
    let mut children = Vec::with_capacity(sections.len() * 2);
    for (index, section) in sections.into_iter().enumerate() {
        if index > 0 {
            children.push(div().class(settings_modal::SETTINGS_SECTION_DIVIDER));
        }
        children.push(section);
    }
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .children(children)
}

thread_local! {
    static APPEARANCE_SOURCE_OPEN: Signal<bool> = requiem_ui_signal::signal(false);
    static APPEARANCE_PALETTE_OPEN: Signal<bool> = requiem_ui_signal::signal(false);
    static APPEARANCE_ICONPACK_OPEN: Signal<bool> = requiem_ui_signal::signal(false);
    static APPEARANCE_SEED: Signal<u32> = requiem_ui_signal::signal(0x1b6e_f3);
    static APPEARANCE_TOGGLES: RefCell<HashMap<&'static str, ToggleMemo>> =
        RefCell::new(HashMap::new());
}

fn appearance_toggle(key: &'static str, on: bool) -> ToggleState {
    APPEARANCE_TOGGLES.with(|toggles| {
        toggles
            .borrow_mut()
            .entry(key)
            .or_insert_with(|| ToggleMemo::new(on))
            .track(on)
    })
}

fn palette_label(style: PaletteStyle) -> String {
    match style {
        PaletteStyle::Auto => requiem_i18n::t!("settings-modal-palette-auto").to_string(),
        PaletteStyle::TonalSpot => {
            requiem_i18n::t!("settings-modal-palette-tonal-spot").to_string()
        }
        PaletteStyle::Content => requiem_i18n::t!("settings-modal-palette-content").to_string(),
        PaletteStyle::Expressive => {
            requiem_i18n::t!("settings-modal-palette-expressive").to_string()
        }
        PaletteStyle::Fidelity => requiem_i18n::t!("settings-modal-palette-fidelity").to_string(),
        PaletteStyle::FruitSalad => {
            requiem_i18n::t!("settings-modal-palette-fruit-salad").to_string()
        }
        PaletteStyle::Monochrome => {
            requiem_i18n::t!("settings-modal-palette-monochrome").to_string()
        }
        PaletteStyle::Neutral => requiem_i18n::t!("settings-modal-palette-neutral").to_string(),
        PaletteStyle::Rainbow => requiem_i18n::t!("settings-modal-palette-rainbow").to_string(),
    }
}

fn accent_swatch_style(rgb: u32) -> String {
    format!("background-color: #{:06x}", rgb & 0xff_ffff)
}

fn build_appearance_page(
    settings_ui: &Signal<SettingsUiState>,
    queries: &QueryClient,
    http: Option<&HttpClient>,
) -> Node {
    // Re-evaluate `auto` whenever Appearance is opened, even if no pref changed.
    prefs::apply_theme();

    let raw_theme = prefs::theme();
    let selected = raw_theme.as_str();
    let refresh = {
        let settings_ui = settings_ui.clone();
        Rc::new(move || {
            prefs::apply_theme();
            settings_ui.update(|_| {});
        })
    } as Rc<dyn Fn()>;

    let pick_theme = {
        let refresh = refresh.clone();
        let queries = queries.clone();
        let http = http.cloned();
        Rc::new(move |value: &str| {
            prefs::select_theme(value);
            prefs::apply_theme();
            if prefs::sync_theme_across_devices() {
                if let Some(http) = http.clone() {
                    let theme = prefs::resolved_theme().to_string();
                    queries.mutate(vec![], move || async move {
                        account_settings::set_theme(&http, &theme).await
                    });
                }
            }
            refresh();
        })
    } as Rc<dyn Fn(&str)>;

    let theme_cards = [
        ("auto", requiem_i18n::t!("settings-modal-theme-auto")),
        ("light", requiem_i18n::t!("settings-modal-theme-light")),
        ("ash", requiem_i18n::t!("settings-modal-theme-ash")),
        ("dark", requiem_i18n::t!("settings-modal-theme-dark")),
        ("onyx", requiem_i18n::t!("settings-modal-theme-onyx")),
    ]
    .into_iter()
    .map(|(value, label)| {
        let chosen = selected == value;
        let preview_class = match value {
            "auto" => settings_modal::SETTINGS_THEME_SWATCH_AUTO,
            "light" => settings_modal::SETTINGS_THEME_SWATCH_LIGHT,
            "ash" => settings_modal::SETTINGS_THEME_SWATCH_ASH,
            "dark" => settings_modal::SETTINGS_THEME_SWATCH_DARK,
            _ => settings_modal::SETTINGS_THEME_SWATCH_ONYX,
        };
        let foreground = if value == "light" {
            Color::from_rgb(0x2e, 0x33, 0x38)
        } else {
            Color::WHITE
        };
        let mut classes = vec![
            settings_modal::SETTINGS_THEME_SWATCH.to_string(),
            preview_class.to_string(),
        ];
        if chosen {
            classes.push(settings_modal::SETTINGS_THEME_SWATCH_SELECTED.to_string());
        }
        let on_pick = {
            let pick = pick_theme.clone();
            let value = value.to_string();
            move || pick(&value)
        };
        let preview = div()
            .class(settings_modal::SETTINGS_THEME_PREVIEW)
            .children([
                div().class(settings_modal::SETTINGS_THEME_PREVIEW_SIDEBAR),
                div()
                    .class(settings_modal::SETTINGS_THEME_PREVIEW_BODY)
                    .children([
                        div().class(settings_modal::SETTINGS_THEME_PREVIEW_LINE),
                        div().class(settings_modal::SETTINGS_THEME_PREVIEW_LINE_SHORT),
                    ]),
            ]);
        let mut card = ButtonProps::default()
            .variant(ButtonVariant::Bare)
            .extra_classes(classes)
            .on_click(on_pick)
            .build();
        if value == "auto" {
            card = card.child(
                icon(THEME_AUTO_ICON, foreground).class(settings_modal::SETTINGS_THEME_SWATCH_ICON),
            );
        } else {
            card = card.child(preview);
        }
        if chosen {
            card = card.child(
                div()
                    .class(settings_modal::SETTINGS_THEME_SWATCH_CHECK_CIRCLE)
                    .child(
                        icon(CHECKMARK_SMALL, Color::WHITE)
                            .class(settings_modal::SETTINGS_THEME_SWATCH_CHECK),
                    ),
            );
        }
        TooltipProps::default().text(label.to_string()).build(card)
    })
    .collect::<Vec<_>>();
    // Discord's selection ring uses the brand color; with dynamic color off it
    // stays the classic blurple instead of following the wallpaper accent.
    let selection_color = if prefs::dynamic_color() {
        "var(--brand-500)"
    } else {
        "#5865f2"
    };
    let swatches = StackProps::horizontal()
        .align(Align::Center)
        .gap(8)
        .full_width(false)
        .build()
        .class(settings_modal::SETTINGS_THEME_SWATCHES)
        .style(format!("--theme-selection-color: {selection_color}"))
        .children(theme_cards);

    let computer_sync_switch = Node::reactive({
        let refresh = refresh.clone();
        move || {
            SwitchProps::new(appearance_toggle("sync-theme", prefs::sync_theme()), {
                let refresh = refresh.clone();
                move |on: bool| {
                    prefs::set_sync_theme(on);
                    if on {
                        prefs::set_theme("auto");
                    } else if prefs::theme() == "auto" {
                        let frozen = if prefs::system_prefers_dark() {
                            "dark"
                        } else {
                            "light"
                        };
                        prefs::set_theme(frozen);
                    }
                    refresh();
                }
            })
            .label(requiem_i18n::t!("settings-modal-sync-with-computer").to_string())
            .description(
                requiem_i18n::t!("settings-modal-sync-with-computer-description").to_string(),
            )
            .build()
        }
    });

    let sync_switch = Node::reactive({
        let refresh = refresh.clone();
        let queries = queries.clone();
        let http = http.cloned();
        move || {
            SwitchProps::new(
                appearance_toggle(
                    "sync-theme-across-devices",
                    prefs::sync_theme_across_devices(),
                ),
                {
                    let refresh = refresh.clone();
                    let queries = queries.clone();
                    let http = http.clone();
                    move |on: bool| {
                        prefs::set_sync_theme_across_devices(on);
                        if on {
                            if let Some(http) = http.clone() {
                                let theme = prefs::resolved_theme().to_string();
                                queries.mutate(vec![], move || async move {
                                    account_settings::set_theme(&http, &theme).await
                                });
                            }
                        }
                        refresh();
                    }
                },
            )
            .label(
                requiem_i18n::t!("settings-modal-sync-theme-across-devices").to_string(),
            )
            .description(
                requiem_i18n::t!("settings-modal-sync-theme-across-devices-description")
                    .to_string(),
            )
            .build()
        }
    });

    let dynamic_switch = Node::reactive({
        let refresh = refresh.clone();
        move || {
            SwitchProps::new(
                appearance_toggle("dynamic-color", prefs::dynamic_color()),
                {
                    let refresh = refresh.clone();
                    move |on: bool| {
                        prefs::set_dynamic_color(on);
                        refresh();
                    }
                },
            )
            .label(requiem_i18n::t!("settings-modal-dynamic-color").to_string())
            .description(requiem_i18n::t!("settings-modal-dynamic-color-description").to_string())
            .build()
        }
    });

    let accent_source_open = APPEARANCE_SOURCE_OPEN.with(|slot| slot.clone());
    let accent_source_select = {
        let open = accent_source_open.clone();
        let refresh = refresh.clone();
        SelectProps::new(
            {
                let open = open.clone();
                move || open.set(!open.peek())
            },
            move |value: String| {
                open.set(false);
                if value == "custom" {
                    let seed = prefs::accent_color()
                        .unwrap_or_else(|| dynamic_color::seed_hex(&prefs::load()));
                    prefs::set_accent_color(Some(&seed));
                } else {
                    let source = if value == "wallpaper" {
                        AccentSource::Wallpaper
                    } else {
                        AccentSource::Auto
                    };
                    prefs::set_accent_source(source);
                }
                refresh();
            },
        )
        .options(vec![
            SelectOption::new(
                "auto",
                requiem_i18n::t!("settings-modal-accent-source-auto"),
            ),
            SelectOption::new(
                "wallpaper",
                requiem_i18n::t!("settings-modal-accent-source-wallpaper"),
            ),
            SelectOption::new(
                "custom",
                requiem_i18n::t!("settings-modal-accent-source-custom"),
            ),
        ])
        .selected(prefs::accent_source().as_str().to_string())
        .open(accent_source_open.get())
        .build()
    };
    let accent_source = FormItemProps::new(
        requiem_i18n::t!("settings-modal-accent-source"),
        accent_source_select,
    )
    .build();

    let palette_style_open = APPEARANCE_PALETTE_OPEN.with(|slot| slot.clone());
    let palette_style_select = {
        let open = palette_style_open.clone();
        let refresh = refresh.clone();
        SelectProps::new(
            {
                let open = open.clone();
                move || open.set(!open.peek())
            },
            move |value: String| {
                open.set(false);
                prefs::set_palette_style(PaletteStyle::parse(Some(&value)));
                refresh();
            },
        )
        .options(
            PaletteStyle::ALL
                .iter()
                .map(|(value, _)| {
                    SelectOption::new(*value, palette_label(PaletteStyle::parse(Some(value))))
                })
                .collect::<Vec<_>>(),
        )
        .selected(prefs::palette_style().as_str().to_string())
        .open(palette_style_open.get())
        .build()
    };
    let palette_style = FormItemProps::new(
        requiem_i18n::t!("settings-modal-palette-style"),
        palette_style_select,
    )
    .build();

    let accent_picker_open = settings_ui.peek().accent_picker_open;
    let seed_signal = APPEARANCE_SEED.with(|slot| slot.clone());
    let current_seed =
        prefs::accent_color().unwrap_or_else(|| dynamic_color::seed_hex(&prefs::load()));
    let initial_rgb = parse_hex_color(&current_seed).unwrap_or(0x1b6e_f3);
    seed_signal.set(initial_rgb);
    let swatch_open = accent_picker_open.clone();
    let swatch_refresh = refresh.clone();
    let swatch = Node::reactive({
        let seed_signal = seed_signal.clone();
        move || {
            let rgb = seed_signal.get();
            ButtonProps::default()
                .variant(ButtonVariant::Bare)
                .on_click({
                    let open = swatch_open.clone();
                    let refresh = swatch_refresh.clone();
                    move || {
                        let was_open = open.peek();
                        open.set(!was_open);
                        if was_open {
                            refresh();
                        }
                    }
                })
                .build()
                .child(
                    div()
                        .class(settings_modal::SETTINGS_ACCENT_SWATCH)
                        .children([
                            div()
                                .class(settings_modal::SETTINGS_ACCENT_SWATCH_FILL)
                                .style(accent_swatch_style(rgb)),
                            icon(PENCIL, Color::WHITE)
                                .class(settings_modal::SETTINGS_ACCENT_PENCIL),
                        ]),
                )
        }
    });
    let accent_picker = Node::reactive({
        let open = accent_picker_open.clone();
        let seed_signal = seed_signal.clone();
        move || {
            if !open.get() {
                return div();
            }
            let seed =
                prefs::accent_color().unwrap_or_else(|| dynamic_color::seed_hex(&prefs::load()));
            let rgb = parse_hex_color(&seed).unwrap_or(0x1b6e_f3);
            let apply = {
                let seed_signal = seed_signal.clone();
                Rc::new(move |color: u32| {
                    let rgb = color & 0xff_ffff;
                    prefs::set_accent_color(Some(&format!("#{rgb:06x}")));
                    prefs::apply_theme();
                    seed_signal.set(rgb);
                }) as Rc<dyn Fn(u32)>
            };
            Node::new("div", PopoverPanelWidget::new())
                .dom_id("appearance-color-popout")
                .child(
                    ColorPickerProps::default()
                        .rgb(rgb)
                        .suggested(vec![rgb])
                        .on_change(apply)
                        .build(),
                )
        }
    })
    .class(settings_modal::SETTINGS_ACCENT_POPOUT);
    let accent_anchor = div()
        .class(settings_modal::SETTINGS_ACCENT_ANCHOR)
        .children([swatch, accent_picker]);
    let reset_accent = ButtonProps::new(
        ButtonVariant::Secondary,
        requiem_i18n::t!("settings-modal-use-wallpaper"),
        {
            let refresh = refresh.clone();
            let seed_signal = seed_signal.clone();
            move || {
                prefs::set_accent_color(None);
                let seed = dynamic_color::seed_hex(&prefs::load());
                let rgb = parse_hex_color(&seed).unwrap_or(0x1b6e_f3);
                seed_signal.set(rgb);
                refresh();
            }
        },
    )
    .build();
    let accent_color = FormItemProps::new(
        requiem_i18n::t!("settings-modal-accent-color"),
        div()
            .class(settings_modal::SETTINGS_ACCENT_CONTROL)
            .children([accent_anchor, reset_accent]),
    )
    .description(requiem_i18n::t!("settings-modal-accent-color-description").to_string())
    .build();

    let description = TextProps::styled(
        requiem_i18n::t!("settings-modal-theme-description").to_string(),
        TextVariant::TEXT_SM_NORMAL,
    )
    .color(TEXT_SECONDARY)
    .build();
    let theme_section = build_section_group(
        &requiem_i18n::t!("settings-modal-theme"),
        vec![
            description,
            swatches,
            computer_sync_switch,
            sync_switch,
            dynamic_switch,
            accent_source,
            palette_style,
            accent_color,
        ],
    );

    let iconpack_open = APPEARANCE_ICONPACK_OPEN.with(|slot| slot.clone());
    let iconpack_select = {
        let open = iconpack_open.clone();
        let refresh = refresh.clone();
        SelectProps::new(
            {
                let open = open.clone();
                move || open.set(!open.peek())
            },
            move |value: String| {
                open.set(false);
                prefs::set_iconpack((!value.is_empty()).then_some(value.as_str()));
                refresh();
            },
        )
        .options(
            std::iter::once(SelectOption::new(
                "",
                requiem_i18n::t!("settings-modal-iconpack-default"),
            ))
            .chain(iconpack::packs().iter().map(|pack| {
                SelectOption::new(pack.id.clone(), pack.name.clone())
            }))
            .collect::<Vec<_>>(),
        )
        .selected(prefs::iconpack().unwrap_or_default())
        .open(iconpack_open.get())
        .build()
    };
    let iconpack = FormItemProps::new(
        requiem_i18n::t!("settings-modal-iconpack"),
        iconpack_select,
    )
    .description(requiem_i18n::t!("settings-modal-iconpack-description").to_string())
    .build();
    let iconpack_section = build_section_group(
        &requiem_i18n::t!("settings-modal-iconpacks"),
        vec![iconpack],
    );

    let display_open = requiem_ui_signal::signal(false);
    let display_select = SelectProps::new(
        {
            let open = display_open.clone();
            move || open.set(!open.peek())
        },
        {
            let open = display_open.clone();
            let refresh = refresh.clone();
            move |value: String| {
                open.set(false);
                prefs::set_message_display(&value);
                refresh();
            }
        },
    )
    .options(vec![
        SelectOption::new(
            "cozy",
            requiem_i18n::t!("settings-modal-message-display-cozy"),
        ),
        SelectOption::new(
            "compact",
            requiem_i18n::t!("settings-modal-message-display-compact"),
        ),
    ])
    .selected(prefs::message_display())
    .open(display_open.get())
    .build();
    let message_display =
        FormItemProps::new(requiem_i18n::t!("settings-modal-message-display"), display_select)
            .build();

    let reduce_motion = Node::reactive({
        let refresh = refresh.clone();
        move || {
            SwitchProps::new(
                appearance_toggle("reduce-motion", prefs::reduce_motion()),
                {
                    let refresh = refresh.clone();
                    move |on: bool| {
                        prefs::set_reduce_motion(on);
                        refresh();
                    }
                },
            )
            .label(requiem_i18n::t!("settings-modal-reduce-motion").to_string())
            .description(requiem_i18n::t!("settings-modal-reduce-motion-description").to_string())
            .build()
        }
    });

    let keyboard_shortcuts = build_chevron_row_with(
        None,
        &requiem_i18n::t!("settings-modal-keyboard-shortcuts"),
        None,
        "",
        Some(Rc::new(|| ui::shortcuts_dialog::open())),
    );

    let spoiler_open = SPOILER_OPEN.with(|slot| slot.clone());
    let spoiler_select = SelectProps::new(
        {
            let open = spoiler_open.clone();
            move || open.set(!open.peek())
        },
        {
            let open = spoiler_open.clone();
            let refresh = refresh.clone();
            move |value: String| {
                open.set(false);
                prefs::set_spoiler_content(&value);
                refresh();
            }
        },
    )
    .options(vec![
        SelectOption::new(
            "click",
            requiem_i18n::t!("settings-modal-show-spoiler-content-on-click"),
        ),
        SelectOption::new(
            "always",
            requiem_i18n::t!("settings-modal-show-spoiler-content-always"),
        ),
        SelectOption::new(
            "moderator",
            requiem_i18n::t!("settings-modal-show-spoiler-content-on-servers-i-moderate"),
        ),
    ])
    .selected(prefs::spoiler_content().to_string())
    .open(spoiler_open.get())
    .build();
    let spoiler_content = FormItemProps::new(
        requiem_i18n::t!("settings-modal-show-spoiler-content"),
        spoiler_select,
    )
    .build();

    let messages_section = build_section_group(
        &requiem_i18n::t!("settings-modal-messages"),
        vec![
            message_display,
            settings_label(&requiem_i18n::t!(
                "settings-modal-show-images-videos-and-lolcats"
            )),
            cosmetic_switch(
                "messages-inline-embed-media",
                prefs::inline_embed_media(),
                requiem_i18n::t!("settings-modal-when-posted-as-links-to-chat").to_string(),
                String::new(),
                prefs::set_inline_embed_media,
                refresh.clone(),
            ),
            cosmetic_switch(
                "messages-inline-attachment-media",
                prefs::inline_attachment_media(),
                requiem_i18n::t!("settings-modal-when-uploaded-directly-to-discord").to_string(),
                String::new(),
                prefs::set_inline_attachment_media,
                refresh.clone(),
            ),
            cosmetic_switch(
                "messages-render-embeds",
                prefs::render_embeds(),
                requiem_i18n::t!("settings-modal-show-embeds-and-link-previews").to_string(),
                String::new(),
                prefs::set_render_embeds,
                refresh.clone(),
            ),
            cosmetic_switch(
                "messages-render-reactions",
                prefs::render_reactions(),
                requiem_i18n::t!("settings-modal-show-emoji-reactions").to_string(),
                String::new(),
                prefs::set_render_reactions,
                refresh.clone(),
            ),
            spoiler_content,
            cosmetic_switch(
                "messages-split-threads",
                prefs::open_threads_in_split_view(),
                requiem_i18n::t!("settings-modal-open-threads-in-split-view").to_string(),
                String::new(),
                prefs::set_open_threads_in_split_view,
                refresh.clone(),
            ),
            cosmetic_switch(
                "messages-user-avatars",
                prefs::show_user_avatars(),
                requiem_i18n::t!("settings-modal-show-user-avatars").to_string(),
                String::new(),
                prefs::set_show_user_avatars,
                refresh.clone(),
            ),
            reduce_motion,
            keyboard_shortcuts,
        ],
    );

    let app_icon_section =
        build_section_group(&requiem_i18n::t!("settings-modal-app-icon"), vec![]);
    let chat_box_section = build_section_group(
        &requiem_i18n::t!("settings-modal-chat-box"),
        vec![
            cosmetic_switch(
                "chatbox-preview-input",
                prefs::preview_chat_input(),
                requiem_i18n::t!("settings-modal-preview-emoji-mentions-and-markdown").to_string(),
                String::new(),
                prefs::set_preview_chat_input,
                refresh.clone(),
            ),
            cosmetic_switch(
                "chatbox-convert-emoticons",
                prefs::convert_emoticons(),
                requiem_i18n::t!("settings-modal-automatically-convert-emoticons").to_string(),
                requiem_i18n::t!("settings-modal-automatically-convert-emoticons-example")
                    .to_string(),
                prefs::set_convert_emoticons,
                refresh.clone(),
            ),
            cosmetic_switch(
                "chatbox-show-stickers",
                prefs::show_stickers_in_autocomplete(),
                requiem_i18n::t!("settings-modal-show-stickers-in-autocomplete").to_string(),
                String::new(),
                prefs::set_show_stickers_in_autocomplete,
                refresh.clone(),
            ),
            cosmetic_switch(
                "chatbox-show-games",
                prefs::show_games_in_autocomplete(),
                requiem_i18n::t!("settings-modal-show-games-in-autocomplete").to_string(),
                String::new(),
                prefs::set_show_games_in_autocomplete,
                refresh.clone(),
            ),
            cosmetic_switch(
                "chatbox-send-button",
                prefs::show_send_message_button(),
                requiem_i18n::t!("settings-modal-show-send-message-button").to_string(),
                String::new(),
                prefs::set_show_send_message_button,
                refresh.clone(),
            ),
        ],
    );
    let search_section = build_section_group(&requiem_i18n::t!("settings-modal-search"), vec![]);
    let streamer_mode_section = build_section_group(
        &requiem_i18n::t!("settings-modal-streamer-mode"),
        vec![
            cosmetic_switch(
                "streamer-mode",
                prefs::streamer_mode(),
                requiem_i18n::t!("settings-modal-enable-streamer-mode").to_string(),
                requiem_i18n::t!("settings-modal-enable-streamer-mode-description").to_string(),
                prefs::set_streamer_mode,
                refresh.clone(),
            ),
            cosmetic_switch(
                "streamer-detection",
                prefs::streamer_mode_detection(),
                requiem_i18n::t!("settings-modal-automatically-enable-streamer-mode").to_string(),
                String::new(),
                prefs::set_streamer_mode_detection,
                refresh.clone(),
            ),
            settings_label(&requiem_i18n::t!("settings-modal-if-streamer-mode-is-enabled")),
            cosmetic_switch(
                "streamer-hide-personal-info",
                prefs::streamer_hide_personal_info(),
                requiem_i18n::t!("settings-modal-hide-my-personal-information").to_string(),
                String::new(),
                prefs::set_streamer_hide_personal_info,
                refresh.clone(),
            ),
            cosmetic_switch(
                "streamer-hide-invites",
                prefs::streamer_hide_invites(),
                requiem_i18n::t!("settings-modal-hide-invite-links").to_string(),
                String::new(),
                prefs::set_streamer_hide_invites,
                refresh.clone(),
            ),
            cosmetic_switch(
                "streamer-disable-sounds",
                prefs::streamer_disable_sounds(),
                requiem_i18n::t!("settings-modal-disable-all-sound-effects").to_string(),
                String::new(),
                prefs::set_streamer_disable_sounds,
                refresh.clone(),
            ),
            cosmetic_switch(
                "streamer-disable-notifications",
                prefs::streamer_disable_notifications(),
                requiem_i18n::t!("settings-modal-disable-notifications").to_string(),
                String::new(),
                prefs::set_streamer_disable_notifications,
                refresh.clone(),
            ),
        ],
    );

    let sections = [
        appearance_anchored(0, theme_section),
        appearance_anchored(1, iconpack_section),
        appearance_anchored(2, app_icon_section),
        appearance_anchored(3, messages_section),
        appearance_anchored(4, chat_box_section),
        appearance_anchored(5, search_section),
        appearance_anchored(6, streamer_mode_section),
    ];
    let mut children = Vec::with_capacity(sections.len() * 2);
    for (index, section) in sections.into_iter().enumerate() {
        if index > 0 {
            children.push(div().class(settings_modal::SETTINGS_SECTION_DIVIDER));
        }
        children.push(section);
    }
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .children(children)
}

thread_local! {
    static DEVELOPER_MODE: (Signal<bool>, Cell<ToggleState>) = {
        let on = prefs::developer_mode();
        (requiem_ui_signal::signal(on), Cell::new(ToggleState::new(on)))
    };
}

fn build_developer_page() -> Node {
    let switch = Node::reactive(move || {
        let (value, toggle) = DEVELOPER_MODE.with(|(value, toggle)| (value.clone(), toggle.get()));
        let on = value.get();
        let state = toggle.set(on);
        DEVELOPER_MODE.with(|(_, toggle)| toggle.set(state));
        SwitchProps::new(state, move |on: bool| {
            prefs::set_developer_mode(on);
            value.set(on);
        })
        .label(requiem_i18n::t!("settings-modal-developer-mode").to_string())
        .description(requiem_i18n::t!("settings-modal-developer-mode-description").to_string())
        .build()
    });
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .child(switch)
        .child(
            ButtonProps::new(
                ButtonVariant::Secondary,
                requiem_i18n::t!("settings-modal-open-logs"),
                || {
                    if let Some(dir) = prefs::log_dir() {
                        link::open_url(&dir.to_string_lossy());
                    }
                },
            )
            .build(),
        )
        .child(
            ButtonProps::new(
                ButtonVariant::Secondary,
                requiem_i18n::t!("settings-modal-export-logs"),
                || {
                    if let Some(path) = prefs::export_logs() {
                        link::open_url(&path.to_string_lossy());
                    }
                },
            )
            .build(),
        )
}

fn build_system_page() -> Node {
    let note = |key: &str| {
        TextProps::styled(requiem_i18n::t!(key).to_string(), TextVariant::TEXT_SM_NORMAL)
            .color(TEXT_SECONDARY)
            .build()
    };
    let general = system_anchored(
        0,
        build_section_group(
            &requiem_i18n::t!("settings-modal-general"),
            vec![
                note("settings-modal-general-description"),
                build_chevron_row(
                    &requiem_i18n::t!("settings-modal-smooth-scrolling"),
                    None,
                    &requiem_i18n::t!("settings-modal-edit"),
                ),
            ],
        ),
    );
    let custom = system_anchored(
        1,
        build_section_group(
            &requiem_i18n::t!("settings-modal-custom-keybinds"),
            vec![
                note("settings-modal-custom-keybinds-description"),
                build_chevron_row(
                    &requiem_i18n::t!("settings-modal-custom-keybinds"),
                    None,
                    &requiem_i18n::t!("settings-modal-add"),
                ),
            ],
        ),
    );
    let defaults = system_anchored(
        2,
        build_section_group(
            &requiem_i18n::t!("settings-modal-default-keybinds"),
            vec![
                note("settings-modal-default-keybinds-description"),
                build_chevron_row_with(
                    None,
                    &requiem_i18n::t!("settings-modal-keyboard-shortcuts"),
                    None,
                    "",
                    Some(Rc::new(|| ui::shortcuts_dialog::open())),
                ),
            ],
        ),
    );
    let advanced = system_anchored(
        3,
        build_section_group(
            &requiem_i18n::t!("settings-modal-advanced"),
            vec![
                note("settings-modal-advanced-description"),
                build_chevron_row(
                    &requiem_i18n::t!("settings-modal-reduce-motion"),
                    None,
                    &requiem_i18n::t!("settings-modal-edit"),
                ),
            ],
        ),
    );

    let mut children = Vec::with_capacity(7);
    for (index, section) in [general, custom, defaults, advanced].into_iter().enumerate() {
        if index > 0 {
            children.push(div().class(settings_modal::SETTINGS_SECTION_DIVIDER));
        }
        children.push(section);
    }
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .children(children)
}

thread_local! {

    static TIME_FORMAT_TOGGLES: Vec<(TimeFormat, ToggleMemo)> = [TimeFormat::Auto, TimeFormat::Hour12, TimeFormat::Hour24].into_iter().map(|f| (f, ToggleMemo::new(false))).collect();
}

fn build_language_page() -> Node {
    let chosen = ls::chosen().get();
    let options: Vec<SelectOption> = ls::LANGUAGES
        .iter()
        .map(|language| {
            let english = TextProps::styled(
                requiem_i18n::text(language.english),
                TextVariant::TEXT_SM_NORMAL,
            )
            .color(TEXT_MUTED)
            .build();
            SelectOption::new(language.tag, language.native)
                .with_leading(ls::flag(language))
                .with_trailing(english)
        })
        .collect();
    let (open, picked) = (ls::open(), ls::open());
    let select = SelectProps::new(
        move || open.set(!open.peek()),
        move |tag: String| {
            picked.set(false);
            ls::choose(&tag);
        },
    )
    .options(options);
    let select = match ls::LANGUAGES.iter().find(|l| l.tag == chosen) {
        Some(language) => select.trigger_leading(ls::flag(language)).trigger_trailing(
            TextProps::styled(
                requiem_i18n::text(language.english),
                TextVariant::TEXT_SM_NORMAL,
            )
            .color(TEXT_MUTED)
            .build(),
        ),
        None => select,
    }
    .selected(chosen)
    .open(ls::open().get())
    .build();
    let language = FormItemProps::new(requiem_i18n::t!("settings-language-select"), select)
        .description(requiem_i18n::t!("settings-language-description"))
        .build();

    let format = ls::time_format().get();
    let radio = |value: TimeFormat, label: String| {
        let state = TIME_FORMAT_TOGGLES
            .with(|toggles| {
                toggles
                    .iter()
                    .find(|(f, _)| *f == value)
                    .map(|(_, memo)| memo.track(format == value))
            })
            .unwrap_or_else(|| ToggleState::new(format == value));
        RadioOption::new(value.key(), label, state)
    };
    let time_format = RadioGroupProps::new(|key: String| {
        if let Some(format) = TimeFormat::from_key(&key) {
            ls::choose_time_format(format);
        }
    })
    .label(requiem_i18n::t!("settings-language-time-format"))
    .options(vec![
        radio(
            TimeFormat::Auto,
            requiem_i18n::t!("settings-language-time-auto"),
        ),
        radio(
            TimeFormat::Hour12,
            requiem_i18n::t!("settings-language-time-12h"),
        ),
        radio(
            TimeFormat::Hour24,
            requiem_i18n::t!("settings-language-time-24h"),
        ),
    ])
    .build();
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .class(settings_modal::SETTINGS_PAGE_WIDE)
        .child(
            StackProps::vertical()
                .gap(24)
                .build()
                .children([language, time_format]),
        )
}

fn pick_plugin_folder(install: &Signal<plugin_install::PluginInstallState>) {
    let Some(dir) = rfd::FileDialog::new()
        .set_title(requiem_i18n::t!("plugins-install-folder"))
        .pick_folder()
    else {
        return;
    };
    match plugins::preview_dir(&dir) {
        Ok(preview) => plugin_install::open(install, preview),
        Err(error) => {
            context_menu::notify_failure(&requiem_i18n::t!("plugins-install-failed", error = error))
        }
    }
}

fn build_unimplemented_page(category: &str) -> Node {
    let body = TextProps::styled(
        requiem_i18n::t!("settings-modal-this-settings-page-hasn-t-been").to_string(),
        TextVariant::TEXT_MD_NORMAL,
    )
    .color(TEXT_SECONDARY)
    .build();
    let section = build_section_group(&requiem_i18n::text(category), vec![body]);
    div()
        .class(settings_modal::SETTINGS_ACCOUNT_PAGE)
        .child(section)
}

fn build_link(label: &str, on_click: Rc<dyn Fn()>) -> Node {
    let label_node = TextProps::styled(label.to_string(), TextVariant::TEXT_MD_NORMAL)
        .color(TEXT_LINK)
        .build();
    ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .on_click(move || on_click())
        .build()
        .child(label_node)
}

fn build_chevron_row(label: &str, subtitle: Option<&str>, trailing: &str) -> Node {
    build_chevron_row_with_leading(None, label, subtitle, trailing)
}

fn build_chevron_row_with_leading(
    leading: Option<Node>,
    label: &str,
    subtitle: Option<&str>,
    trailing: &str,
) -> Node {
    build_chevron_row_with(leading, label, subtitle, trailing, None)
}

fn build_chevron_row_with(
    leading: Option<Node>,
    label: &str,
    subtitle: Option<&str>,
    trailing: &str,
    on_click: Option<Rc<dyn Fn()>>,
) -> Node {
    let label_node = TextProps::styled(label.to_string(), TextVariant::TEXT_MD_MEDIUM)
        .color(TEXT_STRONG)
        .build();
    let mut left_children = vec![label_node];
    if let Some(subtitle) = subtitle {
        left_children.push(
            TextProps::styled(subtitle.to_string(), TextVariant::TEXT_SM_NORMAL)
                .color(TEXT_SECONDARY)
                .build(),
        );
    }
    let left = div()
        .class(settings_modal::SETTINGS_INFO_ROW_LEFT_STACK)
        .children(left_children);

    let mut right_children = Vec::new();
    if !trailing.is_empty() {
        right_children.push(
            TextProps::styled(trailing.to_string(), TextVariant::TEXT_MD_MEDIUM)
                .color(TEXT_DEFAULT)
                .build(),
        );
    }
    right_children.push(
        icon(CHEVRON_LARGE_RIGHT, TEXT_SECONDARY).class(settings_modal::SETTINGS_CHEVRON_ICON),
    );
    let right = div()
        .class(settings_modal::SETTINGS_INFO_ROW_RIGHT)
        .children(right_children);

    let mut row_children = Vec::with_capacity(3);
    row_children.extend(leading);
    row_children.push(left);
    row_children.push(right);

    let on_click = on_click.unwrap_or_else(|| Rc::new(|| {}));
    ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .extra_classes(vec![settings_modal::SETTINGS_INFO_ROW.to_string()])
        .on_click(move || on_click())
        .build()
        .children(row_children)
}

fn build_sidebar(
    state: &AppState,
    fonts: &Fonts,
    images: &ImageCache,
    backend: &BackendConfig,
    category: &str,
    settings_ui: &Signal<SettingsUiState>,
) -> Node {
    let mut nav_children = Vec::new();
    let sections = nav_sections();
    let last_index = sections.len().saturating_sub(1);
    for (index, (label, items)) in sections.into_iter().enumerate() {
        nav_children.push(build_section(
            label,
            &items,
            index != last_index,
            category,
            settings_ui,
        ));
    }

    let nav_list = scroll_view_with(ScrollViewProps {
        top_fade: Some("background-base-lower".into()),
        ..Default::default()
    })
    .class(settings_modal::SETTINGS_NAV_LIST)
    .children(nav_children);
    let nav_list_wrapper = div()
        .class(settings_modal::SETTINGS_NAV_LIST_WRAPPER)
        .child(nav_list);

    div().class(settings_modal::SETTINGS_SIDEBAR).children([
        build_header(state, fonts, images, backend, category, settings_ui),
        build_search(),
        nav_list_wrapper,
    ])
}

fn build_header(
    state: &AppState,
    fonts: &Fonts,
    images: &ImageCache,
    backend: &BackendConfig,
    category: &str,
    settings_ui: &Signal<SettingsUiState>,
) -> Node {
    let Some(user) = state.users.current.get() else {
        return div();
    };
    let user = &user;

    let image = user.avatar.as_deref().and_then(|hash| {
        let url = backend.avatar_url(user.id, hash);
        images.get_or_decode_image(&url)
    });
    let display_name = user
        .global_name
        .clone()
        .unwrap_or_else(|| user.username.clone());

    let mut avatar_props = ui::user_avatar_props(user.id, &user.discriminator, fonts);
    if let Some(image) = image {
        avatar_props = avatar_props.image(image);
    }
    let avatar_props =
        ui::with_avatar_decoration(
            avatar_props,
            user.avatar_decoration_asset(),
            user.avatar_decoration_sku(),
            images,
            backend,
            48,
        );
    let avatar_node = avatar_props.build().class(settings_modal::SETTINGS_AVATAR);

    let identity = StackProps::vertical()
        .gap(0)
        .full_width(false)
        .build()
        .children([
            TextProps::styled(display_name, TextVariant::TEXT_MD_MEDIUM)
                .color(TEXT_STRONG)
                .build(),
            StackProps::horizontal()
                .align(Align::Center)
                .gap(4)
                .full_width(false)
                .build()
                .children([
                    TextProps::styled(
                        requiem_i18n::t!("settings-modal-edit-profiles").to_string(),
                        TextVariant::TEXT_SM_NORMAL,
                    )
                    .color(TEXT_MUTED)
                    .build(),
                    icon(PENCIL, TEXT_MUTED).class(settings_modal::SETTINGS_HEADER_EDIT_ICON),
                ]),
        ]);

    let mut card_classes = vec![
        settings_modal::SETTINGS_NAV_ITEM.to_string(),
        settings_modal::SETTINGS_HEADER_CARD.to_string(),
    ];
    if category == super::profile_settings::PROFILES_CATEGORY {
        card_classes.push(settings_modal::SETTINGS_NAV_ITEM_ACTIVE.to_string());
    }
    let on_click = {
        let settings_ui = settings_ui.clone();
        move || {
            settings_ui.update(|ui| {
                if ui.category == super::profile_settings::PROFILES_CATEGORY
                    && ui.sub_page.is_none()
                {
                    return;
                }
                ui.category = super::profile_settings::PROFILES_CATEGORY.to_string();
                ui.sub_page = None;
                ui.email_revealed = false;
                ui.phone_revealed = false;
                ui.accent_picker_open.set(false);
            });
        }
    };
    let card = ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .extra_classes(card_classes)
        .on_click(on_click)
        .build()
        .children([avatar_node, identity]);
    StackProps::horizontal()
        .align(Align::Center)
        .gap(12)
        .full_width(false)
        .padding(Padding::x(16))
        .build()
        .child(card)
}

fn build_search() -> Node {
    div()
        .class(settings_modal::SETTINGS_SEARCH_WRAP)
        .child(modal_search_box(
            &requiem_i18n::t!("settings-modal-search"),
            TEXT_MUTED,
        ))
}

fn build_section(
    label: Option<&str>,
    items: &[NavItem],
    has_divider: bool,
    category: &str,
    settings_ui: &Signal<SettingsUiState>,
) -> Node {
    let mut children = Vec::with_capacity(items.len() + 1);

    if let Some(label) = label {
        let heading_node = HeadingProps::default()
            .level(HeadingLevel::H4)
            .variant(TextVariant::HEADING_SM_MEDIUM)
            .content(requiem_i18n::text(label))
            .color(TEXT_MUTED)
            .build();
        children.push(
            div()
                .class(settings_modal::SETTINGS_NAV_LABEL)
                .child(heading_node),
        );
    }

    for nav_item in items {
        children.push(build_nav_item(nav_item, category, settings_ui));
    }

    let mut section_classes = vec![settings_modal::SETTINGS_NAV_SECTION.to_string()];
    if has_divider {
        section_classes.push(settings_modal::SETTINGS_NAV_SECTION_DIVIDER.to_string());
    }
    div().classes(section_classes).children(children)
}

fn build_nav_item(
    nav_item: &NavItem,
    category: &str,
    settings_ui: &Signal<SettingsUiState>,
) -> Node {
    let is_active = nav_item.key == category;
    let text_color = if is_active { TEXT_STRONG } else { TEXT_MUTED };

    let icon_node =
        icon(nav_item.icon_path, text_color).class(settings_modal::SETTINGS_NAV_ITEM_ICON);
    let label_node = TextProps::styled(
        requiem_i18n::text(nav_item.key),
        TextVariant::TEXT_MD_MEDIUM,
    )
    .color(text_color)
    .build()
    .class(settings_modal::SETTINGS_NAV_ITEM_LABEL);
    let content = StackProps::horizontal()
        .align(Align::Center)
        .gap(12)
        .full_width(false)
        .build()
        .children([icon_node, label_node]);

    let mut row_classes = vec![settings_modal::SETTINGS_NAV_ITEM.to_string()];
    if is_active {
        row_classes.push(settings_modal::SETTINGS_NAV_ITEM_ACTIVE.to_string());
    }
    if nav_item.key == LOG_OUT_LABEL {
        row_classes.push(settings_modal::SETTINGS_NAV_ITEM_DESTRUCTIVE.to_string());
    }

    let row_children = vec![content];

    let target = nav_item.key;
    let is_action_row = target == LOG_OUT_LABEL;
    let on_click = {
        let settings_ui = settings_ui.clone();
        move || {
            if is_action_row {
                settings_ui.update(|ui| ui.logout_confirm = ui.logout_confirm.set(true));
                return;
            }
            settings_ui.update(|ui| {
                if ui.category == target {
                    return;
                }
                ui.category = target.to_string();

                voice_settings::reset_scroll();
                super::notification_settings::reset_scroll();
                reset_appearance_scroll();
                reset_account_scroll();
                reset_accessibility_scroll();
                reset_system_scroll();
                reveal::request(SIDEBAR_REVEAL_KEY);

                ui.email_revealed = false;
                ui.phone_revealed = false;
                ui.accent_picker_open.set(false);
            });
        }
    };

    let row = ButtonProps::default()
        .variant(ButtonVariant::Bare)
        .extra_classes(row_classes)
        .on_click(on_click)
        .build()
        .children(row_children);

    let item = if is_active && nav_item.key == ACCOUNT_CATEGORY {
        let settings_ui = settings_ui.clone();
        let subnav = Node::reactive(move || {
            let settings_ui = settings_ui.clone();
            let on_pick: Rc<dyn Fn(usize)> =
                Rc::new(move |index| jump_account_to(index, || settings_ui.update(|_| {})));
            build_subnav(ACCOUNT_SUBNAV, active_account_subnav(), Some(on_pick))
        });
        StackProps::vertical()
            .gap(0)
            .full_width(false)
            .build()
            .children([row, subnav])
    } else if is_active && nav_item.key == ACCESSIBILITY_CATEGORY {
        let settings_ui = settings_ui.clone();
        let subnav = Node::reactive(move || {
            let settings_ui = settings_ui.clone();
            let on_pick: Rc<dyn Fn(usize)> = Rc::new(move |index| {
                jump_accessibility_to(index, || settings_ui.update(|_| {}))
            });
            build_subnav(
                ACCESSIBILITY_SUBNAV,
                active_accessibility_subnav(),
                Some(on_pick),
            )
        });
        StackProps::vertical()
            .gap(0)
            .full_width(false)
            .build()
            .children([row, subnav])
    } else if is_active && nav_item.key == APPEARANCE_CATEGORY {
        let settings_ui = settings_ui.clone();
        let subnav = Node::reactive(move || {
            let settings_ui = settings_ui.clone();
            let on_pick: Rc<dyn Fn(usize)> =
                Rc::new(move |index| jump_appearance_to(index, || settings_ui.update(|_| {})));
            build_subnav(APPEARANCE_SUBNAV, active_appearance_subnav(), Some(on_pick))
        });
        StackProps::vertical()
            .gap(0)
            .full_width(false)
            .build()
            .children([row, subnav])
    } else if is_active && nav_item.key == SYSTEM_CATEGORY {
        let settings_ui = settings_ui.clone();
        let subnav = Node::reactive(move || {
            let settings_ui = settings_ui.clone();
            let on_pick: Rc<dyn Fn(usize)> =
                Rc::new(move |index| jump_system_to(index, || settings_ui.update(|_| {})));
            build_subnav(SYSTEM_SUBNAV, active_system_subnav(), Some(on_pick))
        });
        StackProps::vertical()
            .gap(0)
            .full_width(false)
            .build()
            .children([row, subnav])
    } else if is_active && nav_item.key == VOICE_CATEGORY {
        let settings_ui = settings_ui.clone();
        let subnav = Node::reactive(move || {
            let settings_ui = settings_ui.clone();
            let on_pick: Rc<dyn Fn(usize)> =
                Rc::new(move |index| voice_settings::jump_to(index, || settings_ui.update(|_| {})));
            build_subnav(
                &voice_settings::SUBNAV,
                voice_settings::active_subnav(),
                Some(on_pick),
            )
        });
        StackProps::vertical()
            .gap(0)
            .full_width(false)
            .build()
            .children([row, subnav])
    } else if is_active && nav_item.key == NOTIFICATIONS_CATEGORY {
        let settings_ui = settings_ui.clone();
        let subnav = Node::reactive(move || {
            let settings_ui = settings_ui.clone();
            let on_pick: Rc<dyn Fn(usize)> = Rc::new(move |index| {
                super::notification_settings::jump_to(index, || settings_ui.update(|_| {}))
            });
            build_subnav(
                &super::notification_settings::SUBNAV,
                super::notification_settings::active_subnav(),
                Some(on_pick),
            )
        });
        StackProps::vertical()
            .gap(0)
            .full_width(false)
            .build()
            .children([row, subnav])
    } else {
        row
    };

    if is_active {
        item.reveal_when_requested(SIDEBAR_REVEAL_KEY, 12.0)
    } else {
        item
    }
}

const SIDEBAR_REVEAL_KEY: &str = "settings-sidebar-active-item";

fn subnav_thumb_offset_class(index: usize) -> &'static str {
    match index {
        0 => settings_modal::SETTINGS_SUBNAV_THUMB_0,
        1 => settings_modal::SETTINGS_SUBNAV_THUMB_1,
        2 => settings_modal::SETTINGS_SUBNAV_THUMB_2,
        3 => settings_modal::SETTINGS_SUBNAV_THUMB_3,
        4 => settings_modal::SETTINGS_SUBNAV_THUMB_4,
        _ => settings_modal::SETTINGS_SUBNAV_THUMB_5,
    }
}

fn build_subnav(keys: &[&'static str], active: usize, on_pick: Option<Rc<dyn Fn(usize)>>) -> Node {
    let mut children = vec![
        div().class(settings_modal::SETTINGS_SUBNAV_TRACK),
        div().classes([
            settings_modal::SETTINGS_SUBNAV_THUMB,
            subnav_thumb_offset_class(active),
        ]),
    ];
    children.extend(keys.iter().enumerate().map(|(index, &key)| {
        let color = if index == active {
            TEXT_STRONG
        } else {
            TEXT_MUTED
        };
        let row_text = TextProps::styled(requiem_i18n::text(key), TextVariant::TEXT_MD_NORMAL)
            .color(color)
            .build()
            .class(settings_modal::SETTINGS_SUBNAV_TEXT);
        match &on_pick {
            Some(on_pick) => {
                let on_pick = on_pick.clone();
                ButtonProps::default()
                    .variant(ButtonVariant::Bare)
                    .extra_classes(vec![settings_modal::SETTINGS_SUBNAV_ROW.to_string()])
                    .on_click(move || on_pick(index))
                    .build()
                    .child(row_text)
            }
            None => div()
                .class(settings_modal::SETTINGS_SUBNAV_ROW)
                .child(row_text),
        }
    }));

    div()
        .class(settings_modal::SETTINGS_SUBNAV)
        .children(children)
}

#[cfg(test)]
mod phone_tests {
    use super::censor_phone;

    #[test]
    fn only_the_last_four_digits_survive() {
        assert_eq!(censor_phone("+1 (555) 123-4567"), "•••••••4567");
        assert_eq!(censor_phone("12345"), "•2345");
    }

    #[test]
    fn short_or_empty_numbers_are_fully_hidden() {
        assert_eq!(censor_phone("1234"), "••••");
        assert_eq!(censor_phone(""), "");
    }
}

#[cfg(test)]
mod wrap_tests {
    use crate::shell;
    use requiem_core::ui::emoji_picker::EmojiPickerSignals;
    use requiem_core::ui::emoji_picker::EmojiPickerState;
    use requiem_core::ui::emoji_picker::PickerTab;
    use requiem_ui::font_system;
    use requiem_ui::font_system::TextFonts;
    use requiem_ui::layout;
    use requiem_ui::paint;
    use requiem_ui::style::cascade;
    use requiem_ui::theme;
    use requiem_ui::widget::primitives;
    use skia_safe::font_style::Weight;
    use skia_safe::surfaces;
    use std::collections::BTreeSet;
    use std::rc::Rc;
    use tokio::runtime::Runtime;

    use requiem_core::models::Id;
    use requiem_ui::signal::signal;
    use requiem_ui::style::ComputedStyle;
    use requiem_ui::widget::WidgetTree;
    use requiem_ui::widget::anim::ToggleState;
    use requiem_ui::widget::primitives::BoxWidget;
    use taffy::{AvailableSpace, Size};

    use super::*;

    fn fake_user() -> User {
        User {
            id: Id::new(999),
            username: "testing".to_string(),
            discriminator: "0".to_string(),
            global_name: None,
            avatar: None,
            email: Some("testing@example.com".to_string()),
            phone: None,
            verified: Some(false),
            mfa_enabled: Some(false),
            bot: false,
            premium_type: None,
            primary_guild: None,
            avatar_decoration_data: None,
            collectibles: None,
            display_name_styles: None,
        }
    }

    #[test]
    fn unverified_email_notice_paints_the_lines_layout_reserved() {
        const BODY: &str = "Please check your email and follow the";

        let runtime = Runtime::new().expect("tokio runtime");
        let fonts = Fonts {
            typeface: theme::make_typeface(Weight::MEDIUM),
            text_fonts: TextFonts::new(16 * 1024 * 1024),
        };
        font_system::install_ambient(fonts.text_fonts.clone());
        let backend = BackendConfig {
            rest_base_url: String::new(),
            gateway_url: String::new(),
            cdn_base_url: String::new(),
        };
        let images = ImageCache::new(runtime.handle().clone(), wreq::Client::new(), || {});
        let queries = QueryClient::new(runtime.handle().clone(), || {});
        let state = AppState::new();
        state.users.current.set(Some(fake_user()));
        let settings_ui = signal(SettingsUiState::default());

        let mut tree = WidgetTree::new(Box::new(BoxWidget), ComputedStyle::default());
        let root = tree.root;
        tree.nodes[root].classes.push("root".to_string());
        let emoji_picker = EmojiPickerState {
            open: signal(false),
            tab: signal(PickerTab::Emoji),
            signals: EmojiPickerSignals {
                search: signal(String::new()),
                scroll_offset: signal(0.0),
                category_jump: signal(None),
                hovered: signal(None),
                collapsed: signal(Vec::new()),
            },
            gif: ui::gif_picker::GifPickerState::inert(),
            stickers: requiem_core::state::StickerStore::new(),
            on_insert: Rc::new(|_| {}),
            on_insert_at: Rc::new(|_, _| {}),
        };
        let account_popout = account_popout::AccountPopoutState::default();
        let modal = build(
            &state,
            &fonts,
            &images,
            &backend,
            ToggleState::new(true),
            Rc::new(|| {}),
            &settings_ui,
            &queries,
            None,
            &account_popout,
            &emoji_picker,
        );
        tree.mount(root, modal);
        cascade::apply_stylesheet(&mut tree, &shell::load_theme());

        let mut surface = surfaces::raster_n32_premul((2000, 1600)).expect("raster surface");

        let mut seen = BTreeSet::new();
        let mut problems = Vec::new();
        let mut check = |tree: &mut WidgetTree, width: f32, height: f32| {
            layout::compute_layout(
                tree,
                Size {
                    width: AvailableSpace::Definite(width),
                    height: AvailableSpace::Definite(height),
                },
            );
            paint::paint(tree, surface.canvas());
            let (lines, box_height) =
                primitives::painted_lines_of(BODY).expect("the notice body was painted");
            let reserved_lines = (box_height / (14.0 * 1.2)).round() as usize;
            seen.insert((reserved_lines, lines));
            if lines != reserved_lines {
                problems.push((width, height, reserved_lines, lines));
            }
        };

        for step in (0..=100).chain((0..=100).rev()) {
            check(&mut tree, 1100.0 + step as f32 * 0.5, 900.0);
        }
        for step in (0..=100).chain((0..=100).rev()) {
            check(&mut tree, 1100.0, 600.0 + step as f32 * 0.5);
        }
        assert_eq!(
            seen.len(),
            1,
            "line counts (reserved, painted) seen while resizing: {seen:?}"
        );
        assert!(
            problems.is_empty(),
            "(width, height, reserved lines, painted lines): {problems:?}"
        );
    }
}

#[cfg(test)]
mod composer_fuzz_tests {

    use requiem_core::ui::emoji_picker as ui_emoji_picker;
    use requiem_core::ui::twemoji;
    use requiem_ui::event::MouseButton;
    use requiem_ui::event::{NamedKey, UiEvent};
    use requiem_ui::font_system;
    use requiem_ui::glyph_cache::GlyphCache;
    use requiem_ui::layout;
    use requiem_ui::paint;
    use requiem_ui::style::ComputedStyle;
    use requiem_ui::widget::primitives::{BoxWidget, MarkdownFeatures, TextInputWidget};
    use requiem_ui::widget::{AbsoluteRect, WidgetTree};
    use skia_safe::surfaces;
    use std::cell::RefCell;
    use std::panic;
    use std::rc::Rc;
    use taffy::{AvailableSpace, Size};

    struct Rng(u64);
    impl Rng {
        fn next(&mut self) -> u64 {
            self.0 ^= self.0 << 13;
            self.0 ^= self.0 >> 7;
            self.0 ^= self.0 << 17;
            self.0
        }
    }

    #[test]
    fn random_sessions_never_panic() {
        let font_system = Rc::new(RefCell::new(font_system::make_font_system()));
        let glyph_cache = Rc::new(GlyphCache::new(16 * 1024 * 1024));
        let widget = TextInputWidget::new(
            String::new(),
            "Message #general",
            16.0,
            skia_safe::Color::WHITE,
            skia_safe::Color::GRAY,
            font_system,
            glyph_cache,
            true,
        )
        .with_wrap()
        .with_markdown(MarkdownFeatures::ALL)
        .with_emoji_provider(twemoji::tile)
        .with_dynamic_autocomplete(ui_emoji_picker::emoji_lookup(None))
        .with_line_height(22.0)
        .with_vertical_padding(17.0)
        .with_insets(12.0, 12.0)
        .with_popup_outset(48.0, 8.0);
        let mut tree = WidgetTree::new(Box::new(BoxWidget), ComputedStyle::default());
        let mut style = ComputedStyle::default();
        style.layout.size = Size {
            width: taffy::Dimension::length(500.0),
            height: taffy::Dimension::auto(),
        };
        style.layout.margin.top = taffy::LengthPercentageAuto::length(400.0);
        style.layout.margin.left = taffy::LengthPercentageAuto::length(60.0);
        let id = tree.add_child(tree.root, "div", Box::new(widget), style);
        tree.focused = Some(id);
        let mut surface = surfaces::raster_n32_premul((700, 700)).expect("surface");
        let chars = [
            ":",
            "s",
            "m",
            "i",
            "l",
            "e",
            " ",
            "\u{1F604}",
            "a",
            "\n",
            "*",
            "_",
            "`",
            "\u{1F468}\u{200D}\u{1F469}\u{200D}\u{1F467}",
            "\u{1F3FB}",
        ];
        for seed in 1..=150u64 {
            let mut rng = Rng(seed.wrapping_mul(0x9E3779B97F4A7C15) | 1);
            let mut log: Vec<String> = Vec::new();
            for _ in 0..80 {
                let roll = rng.next() % 100;
                let event = if roll >= 90 {
                    let (x, y) = (
                        40.0 + (rng.next() % 600) as f32,
                        150.0 + (rng.next() % 350) as f32,
                    );
                    let mouse = if roll.is_multiple_of(2) {
                        UiEvent::MouseMoved { x, y }
                    } else {
                        UiEvent::MouseDown {
                            x,
                            y,
                            button: MouseButton::Left,
                            shift: false,
                        }
                    };
                    log.push(format!("{mouse:?}"));
                    let result = panic::catch_unwind(panic::AssertUnwindSafe(|| {
                        paint::dispatch_event(&mut tree, &mouse);
                        layout::compute_layout(
                            &mut tree,
                            Size {
                                width: AvailableSpace::Definite(700.0),
                                height: AvailableSpace::Definite(700.0),
                            },
                        );
                        paint::paint(&mut tree, surface.canvas());
                    }));
                    if let Err(panic) = result {
                        let msg = panic
                            .downcast_ref::<String>()
                            .cloned()
                            .or_else(|| panic.downcast_ref::<&str>().map(|s| s.to_string()))
                            .unwrap_or_default();
                        panic!("seed {seed} panicked: {msg}\nsteps: {log:?}");
                    }
                    continue;
                } else if roll < 45 {
                    let c = chars[(rng.next() % chars.len() as u64) as usize];
                    log.push(format!("type {c:?}"));
                    UiEvent::TextInput {
                        text: c.to_string(),
                    }
                } else {
                    let keys = [
                        NamedKey::Backspace,
                        NamedKey::Backspace,
                        NamedKey::Delete,
                        NamedKey::ArrowLeft,
                        NamedKey::ArrowRight,
                        NamedKey::ArrowUp,
                        NamedKey::ArrowDown,
                        NamedKey::Home,
                        NamedKey::End,
                        NamedKey::DeleteWordBack,
                        NamedKey::DeleteWordForward,
                        NamedKey::WordLeft,
                        NamedKey::Undo,
                        NamedKey::Redo,
                        NamedKey::Enter,
                        NamedKey::Escape,
                        NamedKey::SelectAll,
                    ];
                    let key = keys[(rng.next() % keys.len() as u64) as usize];
                    log.push(format!("{key:?}"));
                    UiEvent::KeyDown {
                        key,
                        shift: rng.next().is_multiple_of(4),
                    }
                };
                let result = panic::catch_unwind(panic::AssertUnwindSafe(|| {
                    paint::dispatch_key_event(&mut tree, &event);
                    layout::compute_layout(
                        &mut tree,
                        Size {
                            width: AvailableSpace::Definite(700.0),
                            height: AvailableSpace::Definite(700.0),
                        },
                    );
                    paint::paint(&mut tree, surface.canvas());
                }));
                if let Err(panic) = result {
                    let msg = panic
                        .downcast_ref::<String>()
                        .cloned()
                        .or_else(|| panic.downcast_ref::<&str>().map(|s| s.to_string()))
                        .unwrap_or_default();
                    panic!("seed {seed} panicked: {msg}\nsteps: {log:?}");
                }
            }
        }
        let _ = AbsoluteRect::default();
    }
}
