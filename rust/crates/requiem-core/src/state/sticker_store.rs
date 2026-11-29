use std::collections::HashMap;

use requiem_ui::signal::{Signal, signal};

use super::{Action, GuildData, Store};
use crate::models::id::marker::GuildMarker;
use crate::models::{Id, Sticker};

/// Guild stickers available to the composer. Discord includes them in ready and
/// guild-create payloads, then keeps them current with `GUILD_STICKERS_UPDATE`.
#[derive(Clone)]
pub struct StickerStore {
    pub by_guild: Signal<HashMap<Id<GuildMarker>, Vec<Sticker>>>,
    pub order: Signal<Vec<Id<GuildMarker>>>,
    pub names: Signal<HashMap<Id<GuildMarker>, String>>,
}

impl Default for StickerStore {
    fn default() -> Self {
        Self::new()
    }
}

impl StickerStore {
    pub fn new() -> Self {
        Self {
            by_guild: signal(HashMap::new()),
            order: signal(Vec::new()),
            names: signal(HashMap::new()),
        }
    }

    fn set(&self, guild_id: Id<GuildMarker>, name: Option<String>, stickers: Vec<Sticker>) {
        let is_new = self.order.with_untracked(|order| !order.contains(&guild_id));
        if is_new {
            self.order.update(|order| order.push(guild_id));
        }
        if let Some(name) = name {
            self.names.update(|names| {
                names.insert(guild_id, name);
            });
        }
        self.by_guild.update(|by_guild| {
            by_guild.insert(guild_id, stickers);
        });
    }

    fn set_from(&self, data: &GuildData) {
        self.set(
            data.guild.id,
            Some(data.guild.name.clone()),
            data.stickers.clone(),
        );
    }
}

impl Store for StickerStore {
    fn handle(&self, action: &Action) {
        match action {
            Action::ConnectionOpen { guilds, .. } => {
                guilds.iter().for_each(|g| self.set_from(g));
            }
            Action::GuildCreate(data) => self.set_from(data),
            Action::GuildStickersUpdate { guild_id, stickers } => {
                self.set(*guild_id, None, stickers.clone());
            }
            _ => {}
        }
    }

    fn reset(&self) {
        self.by_guild.set(HashMap::new());
        self.order.set(Vec::new());
        self.names.set(HashMap::new());
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::id::marker::StickerMarker;

    #[test]
    fn stickers_keep_guild_order_and_accept_updates() {
        let store = StickerStore::new();
        let guild = Id::<GuildMarker>::new(7);
        let sticker = Sticker {
            id: Id::<StickerMarker>::new(42),
            name: "wave".to_string(),
            format_type: 1,
            guild_id: Some(guild),
            available: true,
        };
        store.set(guild, Some("Cool server".to_string()), vec![sticker.clone()]);

        assert_eq!(store.order.get(), vec![guild]);
        assert_eq!(store.names.get()[&guild], "Cool server");
        assert_eq!(store.by_guild.get()[&guild], vec![sticker.clone()]);

        store.handle(&Action::GuildStickersUpdate {
            guild_id: guild,
            stickers: Vec::new(),
        });
        assert!(store.by_guild.get()[&guild].is_empty());
    }
}
