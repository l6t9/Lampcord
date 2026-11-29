# Mobile UI Parity (Modern Discord + Requiem)

Status: in progress. FFI/core bridge deferred until UI parity pass is in a good state.

## Goals
- Match modern Discord mobile layout/behavior where it fits Lampcord.
- Keep Requiem visual language (tokens, surfaces, spacing, tone) from desktop.
- Preserve native mobile behavior: IME, back, permissions, notifications, accessibility.

## Audit inputs
- Kotlin/Compose: `shared/src/commonMain/kotlin/me/lampu/lampcord/shared/ui/**`
- Discord mobile datamine reference: `/home/lampu/Downloads/discord-mobile-datamining-main/discord_app`
- Requiem token source: `rust/crates/requiem-core/src/ui/themes.css`, `tokens.css`

## Surface checklist

### Shell / navigation
- [x] Remove center panel setting; overlapping-only panels.
- [ ] Audit bottom nav/You bar against modern Discord tabs and spacing.
- [ ] Consolidate chat top bar/header logic (currently duplicated in `MobileBaseplate`).
- [ ] Normalize status bar/nav bar/sheet insets and scrim behavior.

### Guild rail / channel list / DMs
- [ ] Guild rail selection pill, unread/mention badges, folder affordances.
- [ ] Channel/DM row density, iconography, selected/unread/muted states.
- [ ] Guild header and channel list spacing.

### Chat
- [ ] Channel header actions/layout parity.
- [ ] Message grouping, timestamps, avatar/name row, reply/forward/system styling.
- [ ] Reactions, embeds, attachments, long-press/context actions.
- [ ] Unread separator / jump-to-bottom / scroll behavior polish.

### Composer
- [ ] Input bar shape, padding, icons, send/mic/attach behavior.
- [ ] Reply/edit bar visuals.
- [ ] Autocomplete/emoji/GIF/sticker/media picker sheet parity.

### Members / profiles
- [ ] End panel member list as modern sheet/panel.
- [ ] Profile/user sheet visuals and actions.

### Settings
- [ ] Settings shell/cards/typography consistency pass after core chat parity.

## Implementation notes
- Prefer small, verifiable Compose changes; avoid big-bang rewrites.
- Use `RequiemColors`/theme tokens; avoid hardcoded colors where possible.
- Datamine is reference-only; do not copy proprietary code/assets.
