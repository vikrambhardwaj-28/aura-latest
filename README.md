# Aura Music Desktop

> **Liquid Glass Music Player** crafted by **Vikram Bhardwaj** — separate native installers for **Windows (x64 `.exe`)** and **macOS Apple Silicon (`.dmg`)**.

---

## Download

| Platform | Architecture | Installer / Package | Direct Download |
| :--- | :--- | :--- | :--- |
| **Windows 10 / 11** | `x64 (64-bit)` | Installer (`.exe`) | [**Download Aura-Music-Windows-x64.exe**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Windows-x64.exe) |
| **Windows 10 / 11** | `x64 (Portable)` | Portable App (`.zip`) | [**Download Aura-Music-Windows-Portable-x64.zip**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-Windows-Portable-x64.zip) |
| **macOS Apple Silicon** | `M1 / M2 / M3 / M4 (arm64)` | Disk Image (`.dmg`) | [**Download Aura-Music-macOS-AppleSilicon.dmg**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest/download/Aura-Music-macOS-AppleSilicon.dmg) |

Or browse all releases & artifacts on the [**Releases Page**](https://github.com/vikrambhardwaj-28/aura-latest/releases/latest).

---

## Features

- **Dynamic Cover Artwork Theme & Liquid Glass UI**: Full-bleed blurred album artwork backdrop with adaptive color palette extraction across the sidebar, cards, modals, and player bar.
- **Apple Music Full-Screen Now Playing & Synced Lyrics**: Real-time LRCLIB + KuGou synced lyrics with blur focus, timeline scrubbing, and a centered view when lyrics are toggled off or unavailable.
- **Audio Controls**:
  - **macOS Apple Silicon**: Native Swift `AVFoundation` / `MTAudioProcessingTap` 5-Band Hardware Equalizer (`60 Hz` – `14 kHz`), playback speed (`0.75x` – `2.0x`), Control Center & hardware media keys.
  - **Windows x64**: Built-in Windows `PresentationCore` audio engine, playback speed, seek/volume, and `Ctrl+K` shortcuts.
  - **Sleep Timer**: Countdown (`10m` – `90m` or `End of Current Track`) with smooth volume fade-out.
- **Fast Multi-Chunk Offline Downloads**: Parallel HTTP range downloads stored locally in `~/.aura-music/downloads` with automatic offline mode display.

---

## Build Manually

### macOS (Apple Silicon)
```bash
./gradlew :desktop:packageDmg --console=plain
```
Output: `desktop/build/compose/binaries/main/dmg/Aura Music-1.0.0.dmg`

### Windows (x64)
Run [build_windows_exe.bat](desktop/windows/build_windows_exe.bat) or:
```bat
gradlew.bat :desktop:packageExe :desktop:createDistributable --console=plain
```
Output: `desktop\build\compose\binaries\main\exe\Aura Music-1.0.0.exe`
