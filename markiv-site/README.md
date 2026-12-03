# Aura Music — `markiv.site` Website & Auto-Update Feed

This directory contains the complete static website for **`https://markiv.site`**, designed with the exact **Dynamic Black Liquid Glass** aesthetic of Aura Music.

## Structure

- `index.html`, `styles.css`, `app.js` — Main download portal with OS auto-detection (macOS `.dmg`, Windows `.exe`, Android `.apk`), live manifest hydration, SHA-256 checksum copy, and first-launch guides.
- `version.json` — Live update manifest polled automatically by:
  - **macOS** (`DesktopUpdater.kt`)
  - **Windows** (`DesktopUpdater.kt`)
  - **Android** (`Updater.kt`)
- `downloads/` — Upload your three app bundles here:
  - `Aura-Music-macOS-AppleSilicon.dmg`
  - `Aura-Music-Windows-x64.exe` (and optional `.msi` / portable `.zip`)
  - `Aura-Music-Android.apk` (and optional `Aura-Music-Android-GMS.apk`)
- `_headers`, `vercel.json`, `.htaccess` — Ensures `version.json` is never cached by browsers or CDNs and allows CORS.

## How to Publish an App Update

1. Upload the updated bundle (`.dmg`, `.exe`, or `.apk`) into `markiv-site/downloads/`.
2. Open `markiv-site/version.json` and increment:
   - `"version"` (e.g. `"1.0.3"` → `"1.0.4"` for macOS/Windows, or `"2.1.9"` → `"2.2.0"` for Android)
   - For Android, also increment `"versionCode"` (e.g. `155` → `156`)
   - Update `"sizeBytes"`, `"sha256"`, and `"releaseNotes"`
3. Deploy `markiv-site/` to your hosting (`markiv.site`).
4. Every installed macOS, Windows, and Android Aura Music app automatically checks `https://markiv.site/version.json` on launch (and via **Settings → Check Updates**) and shows the in-app **Update Available** prompt with one-click download & install!
