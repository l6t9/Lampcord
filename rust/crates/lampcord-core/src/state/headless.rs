use std::collections::HashMap;

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct ChannelBadge {
    pub unread: bool,
    pub important: bool,
    pub mentions: u32,
}

#[derive(Clone, Debug, Default)]
pub struct ReadState {
    pub last_message_id: u64,
    pub ack_message_id: u64,
    pub mention_count: u32,
    pub unread_count: u32,
    pub estimated: bool,
}

impl ReadState {
    pub fn has_unread(&self) -> bool {
        self.last_message_id > self.ack_message_id
    }

    pub fn badge(&self) -> ChannelBadge {
        let unread = self.has_unread();
        ChannelBadge {
            unread,
            important: unread && (self.mention_count > 0),
            mentions: self.mention_count,
        }
    }

    pub fn ack(&mut self, message_id: u64) {
        if message_id >= self.ack_message_id {
            self.ack_message_id = message_id;
            self.mention_count = 0;
            self.unread_count = 0;
            self.estimated = false;
        }
    }
}

#[derive(Default)]
pub struct ReadStateStore {
    states: HashMap<u64, ReadState>,
}

impl ReadStateStore {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn upsert(&mut self, channel_id: u64, last_message_id: u64, ack_message_id: u64, mention_count: u32) {
        let s = self.states.entry(channel_id).or_default();
        if last_message_id > s.last_message_id { s.last_message_id = last_message_id; }
        if ack_message_id > s.ack_message_id { s.ack_message_id = ack_message_id; }
        s.mention_count = mention_count;
        s.unread_count = if s.last_message_id > s.ack_message_id { 1 } else { 0 };
    }

    pub fn mark_read(&mut self, channel_id: u64) {
        if let Some(s) = self.states.get_mut(&channel_id) {
            let last = s.last_message_id;
            s.ack(last);
        }
    }

    pub fn badge(&self, channel_id: u64) -> ChannelBadge {
        self.states.get(&channel_id).map(|s| s.badge()).unwrap_or_default()
    }

    pub fn total_mentions(&self) -> u32 {
        self.states.values().map(|s| s.mention_count).sum()
    }

    pub fn unread_count(&self) -> usize {
        self.states.values().filter(|s| s.has_unread()).count()
    }
}

impl ReadStateStore {
    pub fn on_message_create(&mut self, channel_id: u64, message_id: u64, mention: bool, from_self: bool) {
        let s = self.states.entry(channel_id).or_default();
        if message_id > s.last_message_id { s.last_message_id = message_id; }
        if from_self {
            s.ack(message_id);
            return;
        }
        if s.ack_message_id >= message_id {
            return;
        }
        s.unread_count = s.unread_count.saturating_add(1);
        if mention { s.mention_count = s.mention_count.saturating_add(1); }
    }

    pub fn ack(&mut self, channel_id: u64, message_id: u64) {
        if let Some(s) = self.states.get_mut(&channel_id) {
            s.ack(message_id);
        }
    }
}
