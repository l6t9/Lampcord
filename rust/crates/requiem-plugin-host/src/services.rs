use crate::data::*;
use crate::id::{ChannelId, GuildId, MessageId, RoleId, UserId};
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct HostError {
    pub code: String,
    pub message: String,
}

impl HostError {
    pub fn new(code: &str, message: impl Into<String>) -> Self {
        HostError {
            code: code.to_string(),
            message: message.into(),
        }
    }

    pub fn unavailable() -> Self {
        Self::new("unavailable", "this client doesn't support that (yet)")
    }

    pub fn denied(permission: &str) -> Self {
        Self::new(
            "permission-denied",
            format!("needs the `{permission}` permission"),
        )
    }

    pub fn invalid(message: impl Into<String>) -> Self {
        Self::new("invalid", message)
    }

    pub fn not_found(message: impl Into<String>) -> Self {
        Self::new("not-found", message)
    }
}

pub type HostResult<T> = Result<T, HostError>;

fn na<T>() -> HostResult<T> {
    Err(HostError::unavailable())
}

pub trait HostServices: Send + Sync + 'static {
    fn log(&self, _plugin: &str, level: LogLevel, message: &str) {
        let level = match level {
            LogLevel::Trace => log::Level::Trace,
            LogLevel::Debug => log::Level::Debug,
            LogLevel::Info => log::Level::Info,
            LogLevel::Warn => log::Level::Warn,
            LogLevel::Error => log::Level::Error,
        };
        log::log!(target: "plugin", level, "[{_plugin}] {message}");
    }

    fn is_discord_host(&self, host: &str) -> bool {
        matches!(
            host,
            "discord.com"
                | "discordapp.com"
                | "ptb.discord.com"
                | "canary.discord.com"
                | "gateway.discord.gg"
                | "discord.gg"
                | "latency.discord.media"
        ) || host.ends_with(".discord.gg")
    }

    fn status_changed(&self, _plugin: &str) {}

    fn secret_get(&self, _plugin: &str, _key: &str) -> HostResult<Option<String>> {
        na()
    }
    fn secret_set(&self, _plugin: &str, _key: &str, _value: &str) -> HostResult<()> {
        na()
    }
    fn secret_delete(&self, _plugin: &str, _key: &str) -> HostResult<()> {
        na()
    }

    fn client_info(&self) -> String {
        "{}".to_string()
    }
    fn current_user(&self) -> Option<UserData> {
        None
    }
    fn selected_guild(&self) -> Option<GuildId> {
        None
    }
    fn selected_channel(&self) -> Option<ChannelId> {
        None
    }
    fn user(&self, _id: UserId) -> Option<UserData> {
        None
    }
    fn guild(&self, _id: GuildId) -> Option<GuildData> {
        None
    }
    fn guilds(&self) -> Vec<GuildData> {
        Vec::new()
    }
    fn guild_folders(&self) -> String {
        "[]".to_string()
    }
    fn channel(&self, _id: ChannelId) -> Option<ChannelData> {
        None
    }
    fn channels(&self, _guild_id: GuildId) -> Vec<ChannelData> {
        Vec::new()
    }
    fn private_channels(&self) -> Vec<ChannelData> {
        Vec::new()
    }
    fn role(&self, guild_id: GuildId, id: RoleId) -> Option<RoleData> {
        self.roles(guild_id).into_iter().find(|r| r.id == id)
    }
    fn roles(&self, _guild_id: GuildId) -> Vec<RoleData> {
        Vec::new()
    }
    fn member(&self, _guild_id: GuildId, _user_id: UserId) -> Option<MemberData> {
        None
    }
    fn members(&self, _guild_id: GuildId) -> Vec<MemberData> {
        Vec::new()
    }
    fn user_can(&self, _channel_id: ChannelId, _user_id: UserId, _permission: &str) -> HostResult<bool> {
        na()
    }
    fn messages(&self, _channel_id: ChannelId) -> Vec<MessageData> {
        Vec::new()
    }
    fn message(&self, _channel_id: ChannelId, _id: MessageId) -> Option<MessageData> {
        None
    }
    fn fetch_messages(
        &self,
        _channel_id: ChannelId,
        _anchor: Option<MessageId>,
        _direction: &str,
        _limit: u32,
    ) -> HostResult<Vec<MessageData>> {
        na()
    }
    fn fetch_message(&self, _channel_id: ChannelId, _id: MessageId) -> HostResult<MessageData> {
        na()
    }
    fn search_messages(&self, _scope_id: u64, _query: &str) -> HostResult<Vec<MessageData>> {
        na()
    }
    fn presence(&self, _user_id: UserId) -> Option<PresenceData> {
        None
    }
    fn voice_state(&self, _user_id: UserId) -> Option<VoiceStateData> {
        None
    }
    fn voice_states(&self, _channel_id: ChannelId) -> Vec<VoiceStateData> {
        Vec::new()
    }
    fn relationships(&self) -> Vec<RelationshipData> {
        Vec::new()
    }
    fn typing(&self, _channel_id: ChannelId) -> Vec<UserId> {
        Vec::new()
    }
    fn read_state(&self, _channel_id: ChannelId) -> Option<ReadStateData> {
        None
    }
    fn fetch_profile(&self, _user_id: UserId, _guild_id: Option<GuildId>) -> HostResult<ProfileData> {
        na()
    }
    fn fetch_members(&self, _guild_id: GuildId, _query: &str, _limit: u32) -> HostResult<Vec<MemberData>> {
        na()
    }

    fn send_message(
        &self,
        _plugin: &str,
        _channel_id: ChannelId,
        _content: &str,
        _files: Vec<(String, Vec<u8>)>,
        _options: SendOptions,
    ) -> HostResult<MessageId> {
        na()
    }
    fn edit_message(
        &self,
        _plugin: &str,
        _channel_id: ChannelId,
        _message_id: MessageId,
        _content: &str,
    ) -> HostResult<()> {
        na()
    }
    fn delete_message(&self, _plugin: &str, _channel_id: ChannelId, _message_id: MessageId) -> HostResult<()> {
        na()
    }
    fn pin_message(
        &self,
        _plugin: &str,
        _channel_id: ChannelId,
        _message_id: MessageId,
        _pinned: bool,
    ) -> HostResult<()> {
        na()
    }
    fn add_reaction(
        &self,
        _plugin: &str,
        _channel_id: ChannelId,
        _message_id: MessageId,
        _emoji: &str,
        _burst: bool,
    ) -> HostResult<()> {
        na()
    }
    fn remove_reaction(
        &self,
        _plugin: &str,
        _channel_id: ChannelId,
        _message_id: MessageId,
        _emoji: &str,
    ) -> HostResult<()> {
        na()
    }
    fn ack_channel(&self, _plugin: &str, _channel_id: ChannelId) -> HostResult<()> {
        na()
    }
    fn ack_guild(&self, _plugin: &str, _guild_id: GuildId) -> HostResult<()> {
        na()
    }
    fn add_local_message(&self, _plugin: &str, _channel_id: ChannelId, _content: &str) -> HostResult<MessageId> {
        na()
    }
    fn remove_local_message(&self, _plugin: &str, _channel_id: ChannelId, _id: MessageId) {}
    fn start_typing(&self, _plugin: &str, _channel_id: ChannelId) -> HostResult<()> {
        na()
    }
    fn open_dm(&self, _plugin: &str, _user_id: UserId) -> HostResult<ChannelId> {
        na()
    }
    fn copy_to_clipboard(&self, _plugin: &str, _text: &str) -> HostResult<()> {
        na()
    }
    fn read_clipboard(&self, _plugin: &str) -> HostResult<String> {
        na()
    }

    fn open_url(&self, _plugin: &str, _url: &str) -> HostResult<()> {
        na()
    }

    fn open_channel(&self, _channel_id: ChannelId, _message_id: Option<MessageId>) -> HostResult<()> {
        na()
    }
    fn open_guild(&self, _guild_id: GuildId) -> HostResult<()> {
        na()
    }
    fn open_home(&self) {}
    fn open_profile(&self, _user_id: UserId, _guild_id: Option<GuildId>) -> HostResult<()> {
        na()
    }
    fn open_settings(&self, _page: &str) -> HostResult<()> {
        na()
    }
    fn open_search(&self, _query: &str) -> HostResult<()> {
        na()
    }
    fn open_media(&self, _url: &str) -> HostResult<()> {
        na()
    }

    fn discord_request(
        &self,
        _plugin: &str,
        _method: &str,
        _path: &str,
        _body: Option<&str>,
    ) -> HostResult<(u16, String)> {
        na()
    }

    fn set_status(&self, _plugin: &str, _status: &str) -> HostResult<()> {
        na()
    }
    fn set_custom_status(
        &self,
        _plugin: &str,
        _text: Option<&str>,
        _emoji: Option<&str>,
        _expires: Option<Timestamp>,
    ) -> HostResult<()> {
        na()
    }

    fn set_activity(
        &self,
        _plugin: &str,
        _id: &str,
        _activity: Option<ActivityData>,
    ) -> HostResult<()> {
        na()
    }

    fn voice_join(&self, _plugin: &str, _channel_id: ChannelId) -> HostResult<()> {
        na()
    }
    fn voice_leave(&self, _plugin: &str) -> HostResult<()> {
        na()
    }
    fn voice_channel(&self) -> Option<ChannelId> {
        None
    }
    fn voice_set_self(&self, _plugin: &str, _what: &str, _on: bool) -> HostResult<()> {
        na()
    }
    fn voice_set_user_volume(&self, _plugin: &str, _user_id: UserId, _volume: f32) -> HostResult<()> {
        na()
    }
    fn voice_move_member(
        &self,
        _plugin: &str,
        _guild_id: GuildId,
        _user_id: UserId,
        _channel_id: Option<ChannelId>,
    ) -> HostResult<()> {
        na()
    }
    fn voice_set_member_mute(
        &self,
        _plugin: &str,
        _guild_id: GuildId,
        _user_id: UserId,
        _muted: bool,
        _deafened: bool,
    ) -> HostResult<()> {
        na()
    }
    fn voice_start_screen_share(&self, _plugin: &str) -> HostResult<()> {
        na()
    }
    fn voice_record_message(&self, _plugin: &str, _channel_id: ChannelId) -> HostResult<()> {
        na()
    }

    fn notify(
        &self,
        _plugin: &str,
        _title: &str,
        _body: &str,
        _channel_id: Option<ChannelId>,
        _tag: Option<&str>,
    ) -> HostResult<()> {
        na()
    }

    fn play_sound(&self, _plugin: &str, _source: &str, _volume: f32) -> HostResult<u32> {
        na()
    }
    fn stop_sound(&self, _plugin: &str, _id: u32) {}
    fn override_sound(&self, _plugin: &str, _name: &str, _source: Option<&str>) -> HostResult<()> {
        na()
    }
    fn speak(&self, _plugin: &str, _text: &str, _voice: Option<&str>, _rate: f32) -> HostResult<()> {
        na()
    }
    fn known_sounds(&self) -> Vec<String> {
        Vec::new()
    }

    fn known_tweaks(&self) -> Vec<String> {
        Vec::new()
    }
    fn tweak(&self, _name: &str) -> Option<String> {
        None
    }

    fn set_tweak(&self, _plugin: &str, _name: &str, _value: Option<&str>) -> HostResult<()> {
        na()
    }

    fn save_file(&self, _plugin: &str, _suggested_name: &str, _data: &[u8]) -> HostResult<bool> {
        na()
    }

    fn pick_files(
        &self,
        _plugin: &str,
        _multiple: bool,
        _filters: &[String],
    ) -> HostResult<Vec<(String, Vec<u8>)>> {
        na()
    }

    fn http_fetch(&self, _plugin: &str, _request: HttpRequest) -> HostResult<HttpResponse> {
        na()
    }

    fn websocket_connect(
        &self,
        _plugin: &str,
        _id: u32,
        _url: &str,
        _protocols: &[String],
        _on_event: Box<dyn Fn(&str, Vec<u8>) + Send + Sync>,
    ) -> HostResult<()> {
        na()
    }
    fn websocket_send(
        &self,
        _plugin: &str,
        _id: u32,
        _text: Option<&str>,
        _binary: Option<&[u8]>,
    ) -> HostResult<()> {
        na()
    }
    fn websocket_close(&self, _plugin: &str, _id: u32) {}

    fn overlay(&self, _plugin: &str, _update: OverlayUpdate) {}

    fn composer_text(&self) -> Option<String> {
        None
    }
    fn composer_set_text(&self, _plugin: &str, _text: &str) -> HostResult<()> {
        na()
    }
    fn composer_insert(&self, _plugin: &str, _text: &str) -> HostResult<()> {
        na()
    }
    fn composer_focus(&self) {}
    fn composer_channel(&self) -> Option<ChannelId> {
        None
    }
    fn composer_replying_to(&self) -> Option<MessageId> {
        None
    }
    fn composer_reply_to(
        &self,
        _plugin: &str,
        _channel_id: ChannelId,
        _message_id: MessageId,
        _mention: bool,
    ) -> HostResult<()> {
        na()
    }
    fn composer_edit(&self, _plugin: &str, _channel_id: ChannelId, _message_id: MessageId) -> HostResult<()> {
        na()
    }
    fn composer_add_file(&self, _plugin: &str, _filename: &str, _data: Vec<u8>) -> HostResult<()> {
        na()
    }

    fn refresh_view(&self, _plugin: &str, _view_id: &str) {}
    fn toast(&self, _plugin: &str, _text: &str, _kind: &str) {}

    fn open_surface(
        &self,
        _plugin: &str,
        _surface: &str,
        _view_id: &str,
        _title: &str,
        _extra: &str,
    ) -> HostResult<()> {
        na()
    }
    fn close_surface(&self, _plugin: &str, _surface: &str, _view_id: &str) {}
    fn show_notice(
        &self,
        _plugin: &str,
        _id: &str,
        _text: &str,
        _button: Option<&str>,
        _action_id: Option<&str>,
    ) -> HostResult<()> {
        na()
    }
    fn dismiss_notice(&self, _plugin: &str, _id: &str) {}
}
