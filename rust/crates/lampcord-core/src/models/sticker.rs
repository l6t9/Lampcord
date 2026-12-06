use serde::{Deserialize, Serialize};

use super::id::{
    Id,
    marker::{GuildMarker, StickerMarker},
};

/// A sticker from a guild's sticker list. Discord sends these on `READY` and
/// `GUILD_CREATE`, and refreshes them with `GUILD_STICKERS_UPDATE`.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Sticker {
    pub id: Id<StickerMarker>,
    pub name: String,
    #[serde(default, rename = "format_type")]
    pub format_type: u8,
    #[serde(default)]
    pub guild_id: Option<Id<GuildMarker>>,
    #[serde(default = "available_by_default")]
    pub available: bool,
}

fn available_by_default() -> bool {
    true
}

impl Sticker {
    /// Discord's sticker CDN is keyed by the snowflake and format; guild stickers
    /// don't ship a separate asset hash.
    pub fn image_url(&self) -> String {
        let extension = if self.format_type == 2 { "gif" } else { "png" };
        format!(
            "https://media.discordapp.net/stickers/{}.{}?size=160",
            self.id, extension
        )
    }
}
