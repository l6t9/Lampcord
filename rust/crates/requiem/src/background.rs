use std::collections::{HashMap, HashSet};
use std::sync::{Arc, Mutex};

use requiem_core::gateway;
use requiem_core::gateway::events::GatewayEvent;
use requiem_core::models::id::marker::{ChannelMarker, GuildMarker};
use requiem_core::models::{Channel, Id};
use requiem_core::presence::PresenceUpdate;
use requiem_core::presence_local;
use requiem_core::rest;
use requiem_core::rest::HttpClient;

use requiem_core::ui::ComposedMessage;
use requiem_core::ui::reply;
use requiem_core::uploads::{self, UploadProgress};
use serde_json::value::RawValue;
use tokio::sync::mpsc;
use tokio::task;
use winit::event_loop::EventLoopProxy;

use crate::{AppEvent, GifQuery, SharedRx, UploadCommand};

pub(crate) async fn send_composed_messages(
    http: HttpClient,
    compose_rx: SharedRx<ComposedMessage>,
) {
    let mut compose_rx = compose_rx.lock().await;
    while let Some((channel_id, content, sticker_ids)) = compose_rx.recv().await {
        let reply = reply::take_outgoing(channel_id);
        let sent = if sticker_ids.is_empty() {
            rest::endpoints::messages::send_reply(&http, channel_id, &content, reply.as_ref()).await
        } else {
            rest::endpoints::messages::send_reply_with_stickers(
                &http,
                channel_id,
                &content,
                reply.as_ref(),
                &sticker_ids,
            )
            .await
        };
        match sent {
            Err(err @ rest::RestError::CancelledByPlugin { .. }) => log::info!("{err}"),
            Err(err) => log::warn!("failed to send message to channel {channel_id}: {err}"),
            Ok(_) => {}
        }
    }
}

pub(crate) async fn send_uploads(
    http: HttpClient,
    proxy: EventLoopProxy<AppEvent>,
    upload_rx: SharedRx<UploadCommand>,
) {
    let mut upload_rx = upload_rx.lock().await;
    let running: Arc<Mutex<HashMap<u64, task::AbortHandle>>> = Arc::default();
    while let Some(command) = upload_rx.recv().await {
        match command {
            UploadCommand::Send {
                channel_id,
                nonce,
                content,
                files,
            } => {
                let (http, proxy, done) = (http.clone(), proxy.clone(), running.clone());
                let task = tokio::spawn(async move {
                    let last_sent = Arc::new(Mutex::new(0u64));
                    let on_progress: Arc<dyn Fn(UploadProgress) + Send + Sync> = {
                        let proxy = proxy.clone();
                        Arc::new(move |progress: UploadProgress| {
                            let step = (progress.total / 100).max(1);
                            let mut last = last_sent.lock().expect("progress poisoned");
                            if progress.sent.saturating_sub(*last) < step
                                && progress.sent != progress.total
                                && *last != 0
                            {
                                return;
                            }
                            *last = progress.sent.max(1);
                            let _ = proxy.send_event(AppEvent::UploadProgress { nonce, progress });
                        })
                    };
                    let event = match uploads::upload_and_send(
                        &http,
                        channel_id,
                        &content,
                        &nonce.to_string(),
                        &files,
                        on_progress,
                    )
                    .await
                    {
                        Ok(message) => AppEvent::UploadSent {
                            nonce,
                            message: Box::new(message),
                        },
                        Err(err) => {
                            log::warn!(
                                "failed to send message with attachments to channel {channel_id}: {}",
                                err.reason
                            );
                            AppEvent::UploadFailed {
                                nonce,
                                uploaded: err.uploaded,
                            }
                        }
                    };
                    done.lock().expect("upload tasks poisoned").remove(&nonce);
                    let _ = proxy.send_event(event);
                });
                running
                    .lock()
                    .expect("upload tasks poisoned")
                    .insert(nonce, task.abort_handle());
            }
            UploadCommand::Cancel(nonce) => {
                if let Some(task) = running
                    .lock()
                    .expect("upload tasks poisoned")
                    .remove(&nonce)
                {
                    task.abort();
                }
                let _ = proxy.send_event(AppEvent::UploadCancelled { nonce });
            }
            UploadCommand::Delete(name) => {
                let http = http.clone();
                tokio::spawn(async move {
                    if let Err(err) =
                        rest::endpoints::attachments::delete_upload(&http, &name).await
                    {
                        log::warn!("failed to delete upload {name}: {err}");
                    }
                });
            }
        }
    }
}

pub(crate) async fn handle_channel_selection(
    http: HttpClient,
    proxy: EventLoopProxy<AppEvent>,
    select_rx: SharedRx<Id<ChannelMarker>>,
    gateway_tx: mpsc::UnboundedSender<serde_json::Value>,
    channel_guild_index: Arc<Mutex<HashMap<Id<ChannelMarker>, Id<GuildMarker>>>>,
    fetched_history: Arc<Mutex<HashSet<Id<ChannelMarker>>>>,
) {
    let mut select_rx = select_rx.lock().await;
    while let Some(channel_id) = select_rx.recv().await {
        let guild_id = channel_guild_index
            .lock()
            .expect("channel/guild index poisoned")
            .get(&channel_id)
            .copied();

        presence_local::note_activity();

        if let Some(guild_id) = guild_id {
            subscribe_to_member_list(&gateway_tx, guild_id, channel_id);
        }

        let already_have = fetched_history
            .lock()
            .expect("fetched-history set poisoned")
            .contains(&channel_id);
        if already_have {
            continue;
        }

        http.retry_denied(&format!("/channels/{channel_id}/"));

        match rest::endpoints::messages::get_channel_messages(
            &http,
            channel_id,
            rest::endpoints::messages::INITIAL_PAGE_SIZE,
        )
        .await
        {
            Ok(history) => {
                log::info!(
                    "fetched {} message(s) for channel {channel_id}",
                    history.len()
                );
                fetched_history
                    .lock()
                    .expect("fetched-history set poisoned")
                    .insert(channel_id);
                let _ = proxy.send_event(AppEvent::ChannelHistory {
                    channel_id,
                    messages: history,
                });
            }
            Err(err) => {
                log::warn!("failed to fetch channel history for channel {channel_id}: {err}")
            }
        }
    }
}

pub(crate) async fn handle_gif_queries(
    http: HttpClient,
    proxy: EventLoopProxy<AppEvent>,
    gif_query_rx: SharedRx<GifQuery>,
) {
    let mut gif_query_rx = gif_query_rx.lock().await;
    while let Some(query) = gif_query_rx.recv().await {
        match query {
            GifQuery::Trending => match rest::endpoints::gifs::get_trending(&http).await {
                Ok(trending) => {
                    let _ = proxy.send_event(AppEvent::GifTrending(trending));
                }
                Err(err) => log::warn!("failed to fetch trending GIFs: {err}"),
            },
            GifQuery::LoadFavorites => {
                match rest::endpoints::favorite_gifs::get_favorite_gifs(&http).await {
                    Ok(favorites) => {
                        let _ = proxy.send_event(AppEvent::GifFavorites(favorites));
                    }
                    Err(err) => log::warn!("failed to load favorite GIFs: {err}"),
                }
            }
            GifQuery::SaveFavorites(favorites) => {
                if let Err(err) =
                    rest::endpoints::favorite_gifs::set_favorite_gifs(&http, &favorites).await
                {
                    log::warn!("failed to save favorite GIFs: {err}");
                }
            }
            GifQuery::Search(query) => {
                if query.trim().is_empty() {
                    continue;
                }
                match rest::endpoints::gifs::search_gifs(&http, &query).await {
                    Ok(results) => {
                        let _ = proxy.send_event(AppEvent::GifSearchResults(results));
                    }
                    Err(err) => log::warn!("failed to search GIFs for {query:?}: {err}"),
                }
            }
        }
    }
}

pub(crate) async fn handle_status_changes(
    http: HttpClient,
    _gateway_tx: mpsc::UnboundedSender<serde_json::Value>,
    status_rx: SharedRx<PresenceUpdate>,
) {
    let mut status_rx = status_rx.lock().await;
    while let Some(update) = status_rx.recv().await {
        presence_local::set(update.status, update.custom.clone());
        let saved = match update.changed {
            requiem_core::presence::PresenceField::Status => {
                rest::endpoints::user_settings::set_status(&http, update.status).await
            }
            requiem_core::presence::PresenceField::CustomStatus => {
                rest::endpoints::user_settings::set_custom_status(&http, update.custom.as_ref())
                    .await
            }
        };
        if let Err(err) = saved {
            log::warn!("failed to save {:?}: {err}", update.changed);
        }
    }
}

pub(crate) fn index_channels_from_dispatch(
    event: &GatewayEvent,
    index: &Arc<Mutex<HashMap<Id<ChannelMarker>, Id<GuildMarker>>>>,
) {
    #[derive(serde::Deserialize)]
    struct GuildChannelsPeek {
        id: Id<GuildMarker>,
        #[serde(default)]
        channels: Vec<Channel>,
        #[serde(default)]
        unavailable: bool,
    }
    let guilds: Vec<GuildChannelsPeek> = match event.name.as_str() {
        "READY" => {
            #[derive(serde::Deserialize)]
            struct ReadyPeek {
                #[serde(default)]
                guilds: Vec<Box<RawValue>>,
            }
            let Ok(ready) = event.parse::<ReadyPeek>() else {
                return;
            };
            ready
                .guilds
                .iter()
                .filter_map(|guild| serde_json::from_str(guild.get()).ok())
                .collect()
        }
        "GUILD_CREATE" => event.parse().ok().into_iter().collect(),
        _ => return,
    };
    for guild in guilds {
        if guild.unavailable {
            continue;
        }
        {
            let mut index = index.lock().expect("channel/guild index poisoned");
            for channel in &guild.channels {
                index.insert(channel.id, guild.id);
            }
        }
    }
}

pub(crate) fn ready_username(event: &GatewayEvent) -> Option<String> {
    #[derive(serde::Deserialize)]
    struct UserPeek {
        username: String,
    }
    #[derive(serde::Deserialize)]
    struct ReadyPeek {
        user: UserPeek,
    }
    event
        .parse::<ReadyPeek>()
        .ok()
        .map(|ready| ready.user.username)
}

pub(crate) fn ready_user_id(event: &GatewayEvent) -> Option<u64> {
    #[derive(serde::Deserialize)]
    struct UserPeek {
        id: Id<requiem_core::models::id::marker::UserMarker>,
    }
    #[derive(serde::Deserialize)]
    struct ReadyPeek {
        user: UserPeek,
    }
    event.parse::<ReadyPeek>().ok().map(|ready| ready.user.id.get())
}

fn subscribe_to_member_list(
    _gateway_tx: &mpsc::UnboundedSender<serde_json::Value>,
    guild_id: Id<GuildMarker>,
    channel_id: Id<ChannelMarker>,
) {
    gateway::guild_subscriptions::select_channel(guild_id.get(), channel_id.get());
}
