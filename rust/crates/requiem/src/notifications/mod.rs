mod avatar;
#[cfg(not(windows))]
mod desktop;
#[cfg(windows)]
mod windows;

use std::collections::{HashMap, VecDeque};
use std::sync::{Arc, Mutex, OnceLock};

use requiem_core::config;
use requiem_core::models;
use requiem_core::models::Id;
use requiem_core::models::id::marker::ChannelMarker;
use requiem_core::notifications::Notification;

const MAX_PER_CHANNEL: usize = 20;

#[cfg(windows)]
const AUMID: &str = "Requiem.Client";

/// The name notifications are shown under.
const APP_NAME: &str = "Requiem";

type OnClick = Arc<dyn Fn(Id<ChannelMarker>) + Send + Sync>;

static ON_CLICK: OnceLock<OnClick> = OnceLock::new();

#[cfg(windows)]
type Shown = ::windows::UI::Notifications::ToastNotification;
#[cfg(not(windows))]
type Shown = ();

static SHOWN: Mutex<Option<HashMap<Id<ChannelMarker>, VecDeque<(String, Shown)>>>> =
    Mutex::new(None);

static BACKEND: Mutex<Option<config::BackendConfig>> = Mutex::new(None);

pub fn set_backend(backend: config::BackendConfig) {
    *BACKEND.lock().expect("notifications poisoned") = Some(backend);
}

pub fn avatar_url(message: &models::Message) -> Option<String> {
    let hash = message.author.avatar.as_deref()?;
    let backend = BACKEND.lock().expect("notifications poisoned");
    Some(backend.as_ref()?.avatar_url_sized(message.author.id, hash, 80))
}

pub fn init(on_click: impl Fn(Id<ChannelMarker>) + Send + Sync + 'static) {
    let _ = ON_CLICK.set(Arc::new(on_click));
    #[cfg(windows)]
    windows::register();
}

/// Dismiss the notifications for a channel.
pub fn clear_channel(channel_id: Id<ChannelMarker>) {
    let mut guard = SHOWN.lock().expect("notifications poisoned");
    if let Some(entries) = guard.as_mut().and_then(|shown| shown.remove(&channel_id)) {
        #[cfg(windows)]
        for (tag, _) in entries {
            windows::remove(&tag, channel_id);
        }
        #[cfg(not(windows))]
        let _ = entries;
    }
    #[cfg(windows)]
    windows::remove_group(channel_id);
}

pub fn show(notification: Notification, avatar: Option<&skia_safe::Image>) {
    let channel_id = notification.channel_id;
    let tag = notification.message_id.get().to_string();
    let logo = avatar.and_then(|image| avatar::avatar_file(image, notification.author_id.get()));

    let result = platform_show(&notification, logo.as_deref());
    match result {
        Ok(shown) => {
            remember(tag, channel_id, shown);
        }
        Err(err) => log::warn!("notification failed: {err}"),
    }
}

#[cfg(windows)]
fn platform_show(
    notification: &Notification,
    logo: Option<&std::path::Path>,
) -> Result<Shown, Box<dyn std::error::Error + Send + Sync>> {
    windows::show(notification, logo).map_err(|e| Box::new(e) as _)
}

#[cfg(not(windows))]
fn platform_show(
    notification: &Notification,
    logo: Option<&std::path::Path>,
) -> Result<Shown, Box<dyn std::error::Error + Send + Sync>> {
    desktop::show(notification, logo).map_err(|e| Box::new(e) as _)
}

/// Check whether the system will let a notification through right now.
pub fn system_accepts() -> bool {
    #[cfg(windows)]
    {
        windows::accepts()
    }
    #[cfg(not(windows))]
    {
        true
    }
}

fn remember(tag: String, channel_id: Id<ChannelMarker>, shown: Shown) {
    let mut guard = SHOWN.lock().expect("notifications poisoned");
    let shown_map = guard.get_or_insert_with(HashMap::new);
    let entries = shown_map.entry(channel_id).or_default();
    entries.push_back((tag, shown));
    while entries.len() > MAX_PER_CHANNEL {
        if let Some((old_tag, _old)) = entries.pop_front() {
            #[cfg(windows)]
            windows::remove(&old_tag, channel_id);
            #[cfg(not(windows))]
            let _ = old_tag;
        }
    }
}
