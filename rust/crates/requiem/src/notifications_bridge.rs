use std::thread;
use std::time::Duration;

use requiem_core::gateway::events::GatewayEvent;
use requiem_core::images::ImageCache;
use requiem_core::models::Id;
use requiem_core::models::id::marker::ChannelMarker;
use requiem_core::notifications::{self as decide, Context, Outcome};
use requiem_core::sounds;
use requiem_core::state::AppState;
use requiem_core::ui;
use requiem_core::ui::avatar_color;
use requiem_core::utils::notification_settings;
use requiem_ui::app::{self, WindowAction};

use crate::requiem_notifications as toasts;

pub(crate) fn notify_incoming_message(
    state: &AppState,
    selected: Option<Id<ChannelMarker>>,
    event: &GatewayEvent,
    images: Option<&ImageCache>,
) {
    let context = Context {
        window_focused: requiem_core::properties::app_focused(),
        selected_channel: selected,
    };
    let outcome = decide::on_message_create(state, event, &context, |message| {
        toasts::avatar_url(message)
    });
    if outcome != Outcome::Nothing
        && !context.window_focused
        && notification_settings::get().taskbar_flash
    {
        app::request_window_action(WindowAction::Attention);
    }
    match outcome {
        Outcome::Nothing => {}
        Outcome::Sound(sound) => sounds::play(sound),
        Outcome::Show {
            notification,
            sound,
        } => {
            if let Some(sound) = sound {
                sounds::play(sound);
            }
            if toasts::system_accepts() {
                let avatar = notification
                    .icon_url
                    .as_deref()
                    .and_then(|url| images?.get_or_decode_image(url))
                    .or_else(|| {
                        notification.icon_url.is_none().then(|| {
                            let discriminator = state
                                .users
                                .get(notification.author_id)
                                .map_or_else(|| "0".to_string(), |user| user.discriminator);
                            let color = ui::default_avatar_color(
                                notification.author_id,
                                &discriminator,
                            );
                            avatar_color::default_avatar_image(color)
                        })?
                    });
                match (avatar, notification.icon_url.clone(), images) {
                    (None, Some(url), Some(images)) => {
                        let probe = images.loaded_bytes_probe();
                        let notification = notification.clone();
                        thread::spawn(move || {
                            let bytes = (0..30).find_map(|_| {
                                probe(&url).or_else(|| {
                                    thread::sleep(Duration::from_millis(100));
                                    None
                                })
                            });
                            let image = bytes.and_then(|bytes| {
                                skia_safe::Image::from_encoded(skia_safe::Data::new_copy(&bytes))
                            });
                            toasts::show(notification, image.as_ref());
                        });
                    }
                    (avatar, _, _) => toasts::show(notification, avatar.as_ref()),
                }
            }
        }
    }
}
