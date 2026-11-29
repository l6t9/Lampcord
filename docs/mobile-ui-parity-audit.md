# Mobile Kotlin UI Parity Audit

Date: 2026-11-29  
Scope: `shared/src/commonMain/kotlin/me/lampu/lampcord/shared/ui/**` (Compose mobile/desktop shared UI), with mobile parity focus.  
Reference: modern Discord mobile datamine at `/home/lampu/Downloads/discord-mobile-datamining-main/discord_app` (structure/behavior reference only; no proprietary code/assets copied).  
Constraint: keep Requiem visual tokens/feel (`RequiemColors`, `RequiemMetrics`, `docs/requiem-mobile-ui.md`), native mobile behavior, and Kotlin/Compose architecture. FFI/core bridge deferred until after UI parity pass.

## Current state (already done)

- [x] Center panel setting removed; overlapping panels only (`0c83687f`, `DiscordPanels.kt`, `SettingsStore` compatibility kept).
- [x] Mobile chat top bar deduplicated to shared `ChannelHeader` in `MobileBaseplate` (this pass). Removed duplicate menu/back icon bug.
- [x] `ChannelHeader` refactored to support mobile navigation/title/member toggle callbacks while keeping desktop behavior.

## Gap matrix

| Surface | Key files | Current behavior (code) | Modern Discord mobile target | Gap / risk | Priority |
|---|---|---|---|---|---|
| App shell / navigation | `ui/baseplates/MobileBaseplate.kt`, `ui/navigation/Screen.kt`, `ui/components/DiscordPanels.kt` | Large monolith; bottom nav or You bar; custom swipe gestures; overlays/sheets handled in baseplate; `ChannelHeader` now reused for chat. | Clear tab shell, predictable header/actions, smooth panel/sheet transitions, consistent inset/scrim behavior. | `MobileBaseplate` is ~1.7k LOC hotspot; behavior changes risk regressions across chat/settings/panels. | P0 |
| Guild rail / guild list | `ui/components/guilds/GuildRail.kt`, `GuildIcon.kt`, `GuildFolderItem.kt`, `baseplates/RegularGuildItem.kt` | Custom rail with unread dots, mention badges, DM shortcuts, favorites, folder/arrange drag on Android. Uses Requiem lowest background. | Stronger selected pill motion, consistent unread/mention placement, cleaner spacing/badges, polished folder preview and long-press affordances. | Drag/arrange mode is Android-specific and easy to regress; keep haptics/accessibility. | P1 |
| Channel/DM sidebar | `ui/components/guilds/GuildChannelList.kt`, `ui/components/ChannelItem.kt`, `ui/components/DMList.kt`, `DMItem.kt`, `Sidebar.kt` | Functional channel/DM rows, unread/mention, muted alpha, voice participant list, context menus, skeletons. | Modern row density/icon rhythm, clearer selected/unread/muted states, sticky guild header behavior, channel list section polish, swipe-friendly drawer feel. | Visual-only pass should avoid changing selection/read-state logic. | P1 |
| Chat header/top bar | `ui/components/ChannelHeader.kt`, `ui/baseplates/MobileBaseplate.kt` | Shared header now used; has search/pins/threads/call/member toggle logic. Mobile title can open member panel. | Compact mobile header: back/menu, channel/group avatar/title, subtitle/status where relevant, right actions overflow-friendly. | Desktop/member-list toggle behavior needs care; mobile member toggle currently piggybacks title tap. | P0 |
| Message list/items | `ui/components/ChatArea.kt`, `ui/components/chat/MessageItem.kt`, `messagebody/*`, `ui/components/EmojiReaction.kt` | Rich custom renderer; large files; supports replies/embeds/reactions/system-ish content via many components. | Modern grouping/timestamps, clearer reply/forward/system blocks, reaction chips, long-press action sheet, jump-to-bottom/unread separator polish. | `MessageItem.kt` is very large; refactor risk high. Do visual pass incrementally. | P0 |
| Composer/input | `ui/components/ChatInputBar.kt`, `AutocompletePicker.kt`, `MediaPicker.kt`, `EmojiPicker.kt` | Feature-rich composer with attachments, emoji/GIF/sticker, reply/edit, autocomplete; recent fixes for sticker/animation behavior. | Modern Discord composer: rounded input, attachment/action row, clear send/mic affordance, smooth sheet transitions, context bars. | Keyboard/IME and attachment permissions are platform-sensitive. | P0 |
| Member list/profile/user panel | `ui/components/MemberList.kt`, `profiles/*`, `ui/components/AccountPanel.kt`, `UserStatusSheet` in baseplate | End panel/member list exists; account panel has voice controls/status/settings; profile surfaces custom. | Member/profile as polished bottom sheet or side panel; clearer rows, role headers, profile actions, status controls. | Need to preserve current profile/navigation flows. | P1 |
| Bottom nav / You bar | `MobileBaseplate.kt` bottom bar sections | Supports both NavigationBar and You bar modes; You bar has DM/search/mentions actions, swipe gestures, account card. | Modern Discord-like bottom bar/You tab feel: spacing, icon states, badge placement, motion, safe-area behavior. | `useYouBar` mode is custom; parity target should be “modern Discord feel” not pixel-clone. | P1 |
| Settings shell | `ui/screens/SettingsScreen.kt`, `ui/settings/*` | Extensive settings; Requiem styling partially applied. | Less critical than chat parity; should be consistent, readable, modern cards/spacing. | Defer until core chat/navigation parity lands. | P2 |

## Discord mobile datamine reference points (behavior/layout cues)

These are reference-only cues from `discord_app` datamine; use to inform Compose design.

- Main tabs / You bar: `modules/main_tabs_v2/native/MainTabsConstants.tsx`, `MainTabs.tsx`, `MainNavigator.tsx`, `you_bar/YouBar.tsx`, `YouBarConstants.tsx` - bottom dock, tab swipe, spring motion, adaptive layout.
- Guild/channel list: `modules/channel_list_v2/native/RedesignChannelList*.tsx`, `items/TextChannel.tsx`, `items/RedesignCategory.tsx`, `ChannelListStickyHeader.tsx`, unread bars - sticky headers, section/category rhythm, unread pills, row selection.
- Channel header/actions: `modules/main_tabs_v2/native/channel/header/*`, `ChannelActions.tsx`, `shared_components/HeaderShared.tsx` - title/subtitle/icon/avatar, action buttons with badges.
- Messages: `components_native/chat/ChatItem.tsx`, `modules/messages/native/renderer/*` - row types, grouping (`isFirst`), separators, reactions, swipe actions.
- Composer: `modules/chat_input/native/ChatInput.tsx`, `ChatInputConstants.tsx`, `action_buttons/*` - action model, input sizing, context bars, right actions.
- Member/details/panels: `modules/main_tabs_v2/native/channel/SwipeForMemberListWrapper.tsx`, `sidebar/details/*`, `shared_components/user_list/*` - swipe-to-details/member panel, searchable member rows.
- Bottom sheets/action sheets: `design/components/Sheet/native/*`, `modules/action_sheet/native/ActionSheetConstants.tsx` - detents, drag-down close, handle/radius, action rows.

## Recommended implementation order

1. **Shell/header polish (P0, low-medium risk)**
   - Finish mobile header parity: action priority, spacing, icon sizing, title tap affordance, member/search/pins placement.
   - Normalize top/bottom insets and scrim behavior in `MobileBaseplate`.
2. **Composer parity (P0, medium risk)**
   - `ChatInputBar` visual pass: container radius/padding, attachment/emoji/GIF/sticker/send layout, reply/edit bar styling.
   - Keep existing feature wiring; avoid changing send/media/upload logic.
3. **Message row parity (P0, high risk)**
   - Audit/grouping pass in `MessageItem`/`ChatArea`: avatar/name/timestamp grouping, reply/forward/system spacing, reaction chip style, unread/jump behavior.
   - Extract subcomponents only where it reduces risk.
4. **Guild/channel/DM list parity (P1)**
   - Row density, selected/unread/muted states, badges, headers, guild rail indicator/pill feel.
5. **Member/profile sheets (P1)**
   - End-panel/member/profile visual and interaction polish.
6. **Settings polish (P2)**

## Verification

- Background compile started: `:shared:compileAndroidMain` with `JAVA_HOME=/home/lampu/.gradle/jdks/eclipse_adoptium-21-amd64-linux.2`, `ANDROID_HOME=/home/lampu/Android/Sdk`.
- Need to report compile result when background command completes.
- Manual smoke checks after compile: open guild, open DM, open channel, open member panel, open composer emoji/sticker picker, back navigation, IME inset.
