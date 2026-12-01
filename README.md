# Aura Music

> **Liquid Glass Music Experience** crafted by **Vikram Bhardwaj** — available for **Windows (`.exe` / `.msi`)**, **Android (`.apk`)**, and **macOS Apple Silicon (`.dmg`)** with built-in **Auto-Updates**.

---

## 📥 Download Latest Release

Choose the download tailored for your device:

| Platform | Target Architecture | Package Type | Direct Download Link | Description |
| :--- | :--- | :--- | :--- | :--- |
| 🪟 **Windows 10 / 11** | `x64 (64-bit)` | **Setup Installer (`.exe`)** | [**Download Aura-Music-Windows-x64.exe**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Windows-x64.exe) | Complete standalone installer with bundled JRE & native `libmpv` WASAPI engine |
| 🪟 **Windows 10 / 11** | `x64 (64-bit)` | **MSI Installer (`.msi`)** | [**Download Aura-Music-Windows-x64.msi**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Windows-x64.msi) | Windows standard MSI installation wizard |
| 🪟 **Windows 10 / 11** | `x64 (Portable)` | **Portable App (`.zip`)** | [**Download Aura-Music-Windows-Portable-x64.zip**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Windows-Portable-x64.zip) | Portable zip (extract anywhere & run without installing) |
| 📱 **Android** | `Android 8.0+ (Universal)` | **Android APK (`.apk`)** | [**Download Aura-Music-Android.apk**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Android.apk) | Native Android App (Background Playback, Synced Lyrics, Auto-Updater) |
| 🍏 **macOS** | `Apple Silicon (M1–M4)` | **Disk Image (`.dmg`)** | [**Download Aura-Music-macOS-AppleSilicon.dmg**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-macOS-AppleSilicon.dmg) | Native Apple Silicon DMG disk image |

Browse all releases, release notes, and SHA-256 checksums on the [**GitHub Releases Page**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest).

---

## 🔄 Automatic In-App Updates

- **Desktop (Windows & macOS)** and **Android** automatically check GitHub Releases for newer versions on launch (and on demand via **Settings → Check Updates**).
- Whenever a new version is published, an in-app **Update Available** notification appears — clicking **Update Now** downloads the update inside the app and launches the installer / applies the update automatically.

---

## 🛡️ OS Security Prompt Info (First Launch)

Because open-source releases are published without paid commercial code-signing certificates (\$99/yr Apple Developer ID & EV Windows Authenticode):
- **Windows SmartScreen**: If Windows shows *"Windows protected your PC"*, click **More info → Run anyway**.
- **macOS Gatekeeper**: Drag **Aura Music** into **Applications**. On first launch, if macOS says it is from an unidentified developer, **Right-click (Control-click) → Open → Open**, or run `xattr -cr "/Applications/Aura Music.app"`.
- **Verify Integrity**: Compare your download against `SHA256SUMS-windows.txt` / `SHA256SUMS.txt` attached to each release.
- *(For maintainers)*: GitHub Actions automatically signs & notarizes releases whenever `WINDOWS_CERT_BASE64` / `WINDOWS_CERT_PASSWORD` or `APPLE_CERT_BASE64` secrets are configured.

---

## ✨ Features

- **Liquid Glass Dynamic UI**: Blurred album backdrop with adaptive color palette extraction that colors controls and cards to match the currently playing song's thumbnail.
- **Apple Music Fullscreen Player & Synced Lyrics**: Real-time LRCLIB + KuGou synced lyrics with syllable/line blur focus, interactive scrubber, and centered artwork view when lyrics are toggled off.
- **Audio Engine & Controls**:
  - **5-Band Equalizer** (`60 Hz` – `14 kHz`) with presets (Bass Boost, Pop, Rock, Hip Hop, Electronic, Vocal, Jazz, Flat, Custom).
  - **Smart Sleep Timer** (`10m` – `60m` or `End of Current Track`) with smooth volume fade-out.
  - **Playback Speed**: Adjust speed from `0.5x` to `2.0x`.
- **Fast Offline Mode**: Multi-chunk download caching allowing instant offline playback.
- **Cross-Platform Native Experience**:
  - **Windows**: Native C# + `libmpv` WASAPI engine (`aura-win-audio.exe`), system shortcuts (`Ctrl+K`), Start Menu & Desktop shortcuts.
  - **macOS**: Native Swift CoreAudio daemon with hardware media keys and Control Center integration.
  - **Android**: Full background audio service, media notifications, lockscreen playback, and Material/Liquid design.

---

## 🛠️ Built by Vikram Bhardwaj
Designed with passion for high quality music streaming and crisp Liquid Glass aesthetics.
