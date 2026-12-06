<p align="center">
  <img src="assets/icon.png" alt="Lampcord app icon" width="128" height="128" />
</p>

<h1 align="center">Lampcord</h1>

<p align="center">
  <strong>A lightweight, Material 3 Expressive Discord client for Android, iOS, and desktop</strong>
</p>

<p align="center">
  <a href="https://github.com/l6t9/Lampcord/releases"><img src="https://img.shields.io/github/v/release/l6t9/Lampcord?style=for-the-badge&labelColor=231f1a&color=ffba38" alt="Latest release" /></a>
  <a href="https://github.com/l6t9/Lampcord/blob/main/LICENSE"><img src="https://img.shields.io/github/license/l6t9/lampcord?style=for-the-badge&labelColor=231f1a&color=ffba38" alt="License" /></a>
  <a href="https://github.com/l6t9/Lampcord/releases"><img src="https://img.shields.io/github/downloads/l6t9/Lampcord/total?style=for-the-badge&labelColor=231f1a&color=ffba38" alt="Downloads" /></a>
</p>

<p align="center">
  <a href="https://discord.gg/uHXJJzxSD8"><img src="https://img.shields.io/badge/Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord" height="32" /></a>
  <a href="https://github.com/sponsors/l6t9"><img src="https://img.shields.io/badge/Sponsor-GitHub-ea4aaa?style=for-the-badge&logo=githubsponsors&logoColor=white" alt="Sponsor" height="32" /></a>
</p>

<p align="center">
  <a href="README.md"><img src="assets/readme/ui/theme-dark-off.svg" height="40" alt="Dark theme" /></a><a href="README.light.md"><img src="assets/readme/ui/theme-light-on.svg" height="40" alt="Light theme" /></a>
</p>

> [!WARNING]
> **Lampcord is in beta.** It is still in development and may not be ready for day-to-day use.
>
> Lampcord is a third-party open-source client and is **not** affiliated with, endorsed by, or sponsored by Discord Inc. Using a third-party client may violate Discord's Terms of Service. Use it at your own risk.

## <img src="assets/readme/icons-light/features.svg" width="32" height="32" align="absmiddle" alt="" /> Features

- Native, fast Discord experience built with Compose Multiplatform — no Electron, no WebView
- Android, iOS, Windows, macOS, and Linux support
- Material 3 Expressive design with custom themes, Matugen color sync, and font selection
- Real-time chat, gateway sync, markdown, code highlighting, reactions, replies, edits, pins, and threads
- Native DAVE voice protocol, voice channels, in-call controls, video calling, and screen share rendering
- Image/video viewer, audio player, custom status, rich presence, and client-side free Nitro emojis
- Android system notifications/conversation bubbles and desktop notifications/toasts
- QR remote login, multi-account switcher, and local message deletion logger

## <img src="assets/readme/icons-light/download.svg" width="32" height="32" align="absmiddle" alt="" /> Download

<p><sub>Stable builds have fixed download links. Nightly builds are rolling and published on the nightly release page.</sub></p>

<div align="center">

<h3>Android</h3>
<p><sub>Android 9+</sub></p>
<p>
  <a href="https://github.com/l6t9/Lampcord/releases/download/stable/lampcord-android.apk"><img alt="Download Lampcord for Android (Stable)" src="assets/badges/platform-light/android-stable.svg"></a>
  <a href="https://github.com/l6t9/Lampcord/releases/tag/nightly"><img alt="Download Lampcord for Android (Nightly)" src="assets/badges/platform-light/android-nightly.svg"></a>
</p>

<h3>Windows</h3>
<p><sub>Windows 10+ · x64</sub></p>
<p>
  <a href="https://github.com/l6t9/Lampcord/releases/download/stable/lampcord-desktop-windows-x64.zip"><img alt="Download Lampcord for Windows (Stable)" src="assets/badges/platform-light/windows-portable.svg"></a>
  <a href="https://github.com/l6t9/Lampcord/releases/tag/nightly"><img alt="Download Lampcord for Windows (Nightly)" src="assets/badges/platform-light/windows-installer.svg"></a>
</p>

<h3>Linux</h3>
<p><sub>x86_64 · AppImage or packages</sub></p>
<p>
  <a href="https://github.com/l6t9/Lampcord/releases/download/stable/lampcord-desktop-linux-x64.AppImage"><img alt="Download Lampcord for Linux (AppImage)" src="assets/badges/platform-light/linux-appimage.svg"></a>
  <a href="https://aur.archlinux.org/packages/lampcord-bin"><img alt="Install Lampcord from AUR" src="assets/badges/platform-light/linux-aur.svg"></a>
</p>
<p><sub>Nightly Linux builds are available on the <a href="https://github.com/l6t9/Lampcord/releases/tag/nightly">nightly release page</a>.</sub></p>

<h3>macOS</h3>
<p><sub>macOS 12+ · unsigned DMG</sub></p>
<p>
  <a href="https://github.com/l6t9/Lampcord/releases/download/stable/lampcord-desktop-macos-arm64.dmg"><img alt="Download Lampcord for macOS Apple Silicon (Stable)" src="assets/badges/platform-light/macos-apple-silicon.svg"></a>
  <a href="https://github.com/l6t9/Lampcord/releases/download/stable/lampcord-desktop-macos-x64.dmg"><img alt="Download Lampcord for macOS Intel (Stable)" src="assets/badges/platform-light/macos-intel.svg"></a>
</p>
<p><sub>The macOS DMG is unsigned. After download, macOS may require <code>xattr -d com.apple.quarantine</code> before first launch.</sub></p>

<h3>iOS</h3>
<p><sub>iPhone &amp; iPad · iOS 17+ · unsigned IPA</sub></p>
<p>
  <a href="https://github.com/l6t9/Lampcord/releases/download/stable/lampcord-ios.ipa"><img alt="Download Lampcord for iOS" src="assets/badges/platform-light/ios-ipa.svg"></a>
</p>
<p><sub>Sideload with AltStore, SideStore, TrollStore, or Sideloadly.</sub></p>

<h3>All releases</h3>
<p>
  <a href="https://github.com/l6t9/Lampcord/releases"><img src="assets/readme/ui/releases-light.svg" height="56" alt="View releases" /></a>
</p>

</div>

## <img src="assets/readme/icons-light/build.svg" width="32" height="32" align="absmiddle" alt="" /> Building from source

### Prerequisites

- **JDK 17+**
- **Android SDK** (API 34+) — for Android builds
- **CMake & NDK** — only for native voice/DAVE components

### Quick start

```bash
# Run the desktop app
./gradlew :desktopApp:run
```

### Common commands

| Target | Command | Notes |
| --- | --- | --- |
| Desktop run | `./gradlew :desktopApp:run` | Linux, macOS, Windows |
| Android debug | `./gradlew :androidApp:assembleDebug` | Requires Android SDK |
| Android release | `./gradlew :androidApp:assembleRelease` | Requires signing config |

<details>
<summary><b>Packaging & distributables</b></summary>

| Target | Command | Notes |
| --- | --- | --- |
| Linux AppImage | `./gradlew :desktopApp:createAppImageLocal` |  |
| macOS DMG | `./gradlew :desktopApp:packageReleaseDmg` | macOS only, unsigned |
| Windows distributable | `./gradlew :desktopApp:createDistributable` |  |

> [!NOTE]
> The macOS DMG is unsigned. After download, macOS may require `xattr -d com.apple.quarantine` before first launch.

</details>

## <img src="assets/readme/icons-light/translate.svg" width="32" height="32" align="absmiddle" alt="" /> Translations

Strings live in `shared/src/commonMain/composeResources/values*/`. English source strings go in `values/strings.xml` and Lampcord-specific keys in `values/lampcord.xml`.

See [docs/strings.md](docs/strings.md) for the catalog workflow and validation commands.

## <img src="assets/readme/icons-light/support.svg" width="32" height="32" align="absmiddle" alt="" /> Support

Lampcord is free and open-source under GPL-3.0. Donations support development.

<a href="https://github.com/sponsors/l6t9"><img src="https://img.shields.io/badge/Sponsor-l6t9-ea4aaa?style=for-the-badge&logo=githubsponsors&logoColor=white" alt="Sponsor l6t9" /></a>

## <img src="assets/readme/icons-light/thanks.svg" width="32" height="32" align="absmiddle" alt="" /> Special thanks

- **[Aliucord](https://github.com/Aliucord/Aliucord)**: Lampcord inherits a lot of work from Aliucord and related plugins.
- **[Nucleus](https://github.com/NucleusFramework/Nucleus)**: Provides proper support for Wayland.
- **[Metrolist](https://github.com/MetrolistGroup/Metrolist)**: Inspiration for a lot of the ui, another project I work on :].

## <img src="assets/readme/icons-light/contributors.svg" width="32" height="32" align="absmiddle" alt="" /> Contributors

<a href="https://github.com/l6t9/Lampcord/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=l6t9/Lampcord" alt="Contributors" />
</a>

## <img src="assets/readme/icons-light/legal.svg" width="32" height="32" align="absmiddle" alt="" /> Legal disclaimer

> [!WARNING]
> Lampcord is a third-party open-source client and is not affiliated with, endorsed by, or sponsored by Discord Inc. Discord is a trademark of Discord Inc.
>
> You are responsible for how you use this software. Using third-party clients may violate Discord's Terms of Service.

<br>

<p align="center">
  <strong>Released under the <a href="LICENSE">GNU General Public License v3.0 (GPL-3.0)</a>.</strong>
</p>
