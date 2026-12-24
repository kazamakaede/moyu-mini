<p align="center">
  <img src="./build/icon.png" alt="MOYU-MINI" width="128" />
</p>

<h1 align="center">MOYU-MINI</h1>

<p align="center">
  A lighter, stealthier mini browser for Windows 11 — plus a native Android reader.
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | English
</p>

<p align="center">
  <a href="https://moyu.liaoym.cloud"><img alt="Website" src="https://img.shields.io/badge/Website-moyu.liaoym.cloud-2f7cf6?logo=googlechrome&logoColor=white" /></a>
  <a href="./LICENSE"><img alt="License" src="https://img.shields.io/badge/License-MIT-blue.svg" /></a>
  <img alt="Electron" src="https://img.shields.io/badge/Electron-45-47848f?logo=electron&logoColor=white" />
  <img alt="Vue" src="https://img.shields.io/badge/Vue-3-42b883?logo=vue.js&logoColor=white" />
  <img alt="TypeScript" src="https://img.shields.io/badge/TypeScript-6-3178c6?logo=typescript&logoColor=white" />
  <img alt="Windows" src="https://img.shields.io/badge/Platform-Windows%2011-0078d4?logo=windows&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Platform-Android%208%2B-3ddc84?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0-7f52ff?logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-1.7-4285f4?logo=jetpackcompose&logoColor=white" />
</p>

<p align="center">
  <a href="https://moyu.liaoym.cloud">
    <img src="./.github/assets/download-en.svg" alt="Download MOYU-MINI" />
  </a>
</p>

## Overview

moyu-mini is a transparent mini browser for Windows 11. It puts web pages, Bilibili, Fanqie novels and local books into a frameless, pinnable window that can vanish in one move: park it in a corner, move the cursor away, and the whole window fades to zero opacity and becomes click-through. Move the cursor back and it returns.

A single host renderer hosts the UI: web tabs and the reader run in `<webview>` elements inside the host, and settings and the tutorial are overlays in the host. The app lives in the system tray instead of the taskbar. Stealth does not call `hide()`: it sets window opacity to zero and enables mouse pass-through, so there is no show/hide animation and playing media is not interrupted (media is paused when stealth is triggered).

It also includes a TXT/MD/LOG/EPUB reader and one-click offline download for Fanqie novels. The repository also ships a standalone-quality native Android reader in `android/` with local reading, Fanqie book store downloads, an online font library, open-with file handling and cross-device progress sync — see "Android native reader" below. v0.1.2 added headphone-aware muting, v0.1.3 added offline Fanqie reading, v0.1.4 stabilized window bounds and reader-first restore and added smooth scrolling plus page-turn animation, v0.1.5 fixed flicker on first tab switches and tray restore, v0.1.6 adds a first-launch tutorial and makes the theme light by default with a follow-system option, v0.1.7 adds update checks, using GitHub Releases first and COS as a fallback, v0.1.8 moves to a single-surface layout (`<webview>` tabs and settings/tutorial overlays), fixes flashes on startup, settings, tutorial and local novel loading, and removes the tab loading dot, and v0.1.9 adds an immersive reader mode that hides the outer toolbars, expands the reading area, and exits with Esc or a bottom-left button, and v0.2.0 adds Windows–Android reading progress sync plus a native Android reader (book store downloads, online fonts, open-with file handling, and volume-key page turns), and v0.2.1 fixes live reader progress updates on desktop and aligns EPUB chapter indexing across platforms.

## Features

| Area | What it does |
| --- | --- |
| Window | Frameless transparent window, 5%–100% opacity, always on top, rounded corners, tray resident, hidden from the taskbar |
| Stealth | Fades to zero opacity and becomes click-through 100ms after the cursor leaves; restores when it returns; pauses web media |
| Tabs | One `<webview>` per tab with its own browsing context; pop-up links become in-app tabs; restores web and reader tabs on launch |
| Navigation | Address bar for URLs or searches, back/forward/reload, custom search engine and start page |
| Reading | TXT/MD/LOG/EPUB with automatic chapters, per-file progress, adjustable font size and line height; immersive mode hides the outer toolbars and exits with Esc or a bottom-left button |
| Fanqie | Toolbar shortcut to the bookshelf; desktop layout for shelf/store, mobile UA for reader pages; width-aware zoom |
| Fanqie offline | One-click download as TXT, EPUB, or both; cache in the app data directory; repeat downloads fetch only new chapters |
| Bilibili | Desktop layout scales to the window width; the login dialog scales to fit |
| Audio | Sound only when the default output is headphones (or a manually approved device); one-click mute; muted by default on connect |
| Appearance | Dark / light / follow-system themes applied to the tab strip, toolbar, start page and reader |
| Config | Window position, opacity, always-on-top, stealth, theme, tabs, progress and reader typography in `userData/config.json` |
| Updates | Check for updates in Settings; a red dot on the settings icon when one is available; optional background download and install on quit; GitHub Releases first, COS fallback |
| Packaging | electron-builder produces an NSIS installer and a portable single exe |
| Sync | Windows and Android pair with one sync code through the self-hosted HTTPS service; reading progress only, matched by SHA-256 file identity |

## Fanqie offline reading

Fanqie's website may push you to its mobile app halfway through a book. This feature hands the current book to a local [Tomato-Novel-Downloader](https://github.com/zhongbai2333/Tomato-Novel-Downloader) and opens the result in the built-in reader:

1. In Settings → Fanqie download, choose `TomatoNovelDownloader.exe`, an output directory and a default format.
2. On a Fanqie book detail or reader page, click the download button in the toolbar.
3. Choose TXT, EPUB, or both. "Both" downloads EPUB once and derives TXT from it.

The downloader keeps its resumable cache in `%APPDATA%\moyu-mini\fanqie-cache`; finished books are copied to the output directory under the original title. Repeat downloads only fetch new chapters and overwrite the same output files. Reading progress is stored per file path. Only publicly readable books are supported; VIP or login-only books will fail. The downloader is a separate MIT-licensed third-party project and is not bundled with moyu-mini.

## Platform

| Platform | Requirement | Package |
| --- | --- | --- |
| Windows | Windows 11, x64 | NSIS installer, portable single exe (desktop v0.2.1) |
| Android | Android 8.0+ (API 26+) | Signed APK (Android reader v0.3.0, versioned separately) |

## Android native reader

`android/` is a standalone-quality native Android reader (Kotlin + Jetpack Compose, package `com.kazamakaede.moyureader`) with no ads and no analytics SDK. Books, progress, covers and font caches stay on the device.

### Reading experience

- Horizontal paged reading: tap the left/right third to turn pages, tap the center to toggle chrome; volume-key page turns (**volume down = next page, volume up = previous page**) without changing system volume while reading.
- Running chapter title at the top of each page, "Chapter N of M" plus the chapter title on chapter-start pages; display-cutout safe area with chrome drawn over the text.
- Font size 12–32, line height 1.4–2.0, light / dark / follow-system themes; springs are disabled when system animations are turned off.
- Local TXT / MD / LOG / EPUB chapters; EPUB parsing skips navigation/TOC and synopsis pages and keeps main chapters only.

### Book store

- Fanqie male/female reading and new-book rankings plus title/author search; view details and download EPUB straight into the bookshelf.
- Rankings and covers are cached for 30 minutes and silently preloaded at launch; refreshes diff the ranking IDs and only fetch details for new books; covers are cached by book ID.
- Update reminders for serialized books: unfinished downloaded books are checked quietly at launch, an "update" badge appears on covers, and updating re-downloads the EPUB, replaces the local file and migrates reading progress by chapter title without creating duplicates.
- Requires a self-hosted Tomato-Novel-Downloader web service (default `https://moyu.liaoym.cloud/tomato/`, password configured in the app).

### Fonts

- Built-in system serif/sans plus an online open-source font library (`https://moyu.liaoym.cloud/fonts/`): LXGW WenKai, Zhuque Fangsong, Noto Sans SC, Yozai and Smiley Sans — all SIL OFL 1.1.
- Font lists and tiny preview subsets load on demand; font files download on selection and cache offline. The chosen font drives body text, chapter titles and settings preview and triggers repagination.
- Local TTF / OTF / TTC import and deletion are supported. Adding a font later only needs a file and an `index.json` update under `/var/www/moyu/fonts/` on the server.

### File associations and UI

- Registered as an "open with" target for TXT / EPUB: files chosen from WeChat or a file manager are copied into app-private storage and opened directly in the reader; reopening the same file reuses the existing record and progress.
- Floating glass bottom tab bar for Library / Store, predictive back, dark-aware status icons and transparent navigation bar.

### Progress sync

- Shared protocol with the Windows desktop app: `bookId` is the SHA-256 of the file bytes, positions match by chapter title then index, and LWW merges by `updatedAt` (then `deviceId`).
- Generate a sync code in Windows Settings → Reading sync and enter it on Android; default server `https://moyu.liaoym.cloud`. Only progress metadata is synced — never book files, covers or typography.

### Install and build

- Download `MOYU-Reader-<version>.apk` from the [website](https://moyu.liaoym.cloud/#download) or GitHub Releases.
- Build from source:

```bash
cd android
./gradlew.bat testDebugUnitTest      # unit tests
./gradlew.bat assembleRelease        # signed release APK -> app/build/outputs/apk/release/app-release.apk
```

Release signing config lives in `android/keystore.properties` and `android/signing/` (not committed).

## Progress sync service

`sync-service/` is the shared Spring Boot 3 + SQLite service: `POST /api/v1/spaces` creates a sync code, and `GET/PUT /api/v1/progress` provides incremental pulls and LWW pushes. Online at `https://moyu.liaoym.cloud` (nginx proxies `/api/` to `127.0.0.1:18787`; systemd `moyu-sync.service`; SQLite `/var/lib/moyu-sync/sync.db`). Only progress metadata is stored, never book files.

```bash
cd sync-service && mvn -q -DskipTests package
```

## Development

Requires Node.js 22 or newer (developed with Node 24 / npm 11).

```bash
npm install
npm run dev
```

If the Electron binary download fails on a restricted network, set a mirror first:

```bash
ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ npm install
```

Common commands:

```bash
npm run dev         # development mode (electron-vite, renderer HMR)
npm run typecheck   # tsc (node) + vue-tsc (web)
npm run build       # build to out/
npm run dist        # package the NSIS installer + portable exe into dist/
npm run dist:dir    # build the unpacked directory only (for debugging)
npm run release:cos # upload artifacts to COS and update the website (needs .env)
cd android && ./gradlew.bat testDebugUnitTest   # Android unit tests
cd android && ./gradlew.bat assembleRelease     # Android signed release APK
cd sync-service && mvn -q -DskipTests package   # build the sync service jar
```

The first package run downloads Electron and NSIS components. On a restricted network:

```bash
ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/ \
ELECTRON_BUILDER_BINARIES_MIRROR=https://npmmirror.com/mirrors/electron-builder-binaries/ \
npm run dist
```

Artifacts are written as `dist/MOYU-MINI-<version>-setup.exe` (installer) and `dist/MOYU-MINI-<version>-portable.exe` (portable).

## Architecture

| Directory | Responsibility |
| --- | --- |
| `src/main` | Main process: window and stealth, tabs, IPC, config persistence, tray, Fanqie/Bilibili adaptation, reader file access, audio device checks |
| `src/main/fanqie` | Fanqie downloads: downloader process and API, book ID resolution, EPUB parsing, download orchestration |
| `src/preload` | Two bridges: `window.api` / `window.tutorialApi` (host page) and `window.readerApi` (reader) |
| `src/renderer` | Three entry points: host page (chrome + `<webview>` tabs + settings/tutorial overlays), blank start page, TXT/EPUB reader |
| `src/shared` | IPC channels, `AppState` / `AppConfig` types, size and range constants |

Key modules:

| Module | Role |
| --- | --- |
| `windowController.ts` | Frameless transparent window, always-on-top, dragging, rounded corners, show/hide |
| `tabManager.ts` | Tab metadata and `<webview>` guest bridge: attaches guests, navigation and title events, site zoom, reader tabs and background throttling |
| `stealthWatcher.ts` | Polls the cursor every 50ms; hides after 100ms outside; restores on return |
| `fanqieService.ts` / `pageScripts.ts` | Fanqie UA switching and page fitting, Bilibili login scaling, reader font controls |
| `fanqie/downloadService.ts` | Downloader lifecycle, task progress, cache and artifact export |
| `fanqie/epubParser.ts` | EPUB spine parsing, text sanitizing, TXT derivation |
| `audioService.ts` | Headphone-aware muting and safe output devices |
| `readerService.ts` | Local TXT/MD/LOG/EPUB reading, chapter splitting and size limits |
| `updateService.ts` | Update checks: GitHub Releases primary, COS fallback, download and install |
| `store.ts` | Read, sanitize, debounce and atomically write `userData/config.json` |

EPUB parsing uses `jszip`, `linkedom` and `sanitize-html`. They are excluded from externalization in `electron.vite.config.ts` and inlined into the main bundle, so the installer does not need to ship those `node_modules`.

## Branching and releases

- `main`: stable line; only release merges, always tagged.
- `dev`: integration branch; must stay runnable; unfinished work does not enter `dev`.
- `feature/*`, `fix/*`: short-lived module branches cut from `dev`, merged back with a PR and deleted.
- Release: merge `dev → main` with a merge commit (freeze `dev` during the release), commit the version bump and tag on `main`, package from `main`, run `npm run release:cos` to upload artifacts and update `site/index.html`, deploy `site/`, then fast-forward `dev` to `main`.
- Feature/fix PRs target `dev`; release PRs are `dev → main`. Never merge `main` back into `dev` after a release.

## Known limitations

- Desktop is Windows 11 x64 only; Android requires Android 8.0+.
- Fanqie and Bilibili page structures and anti-bot rules change over time; adapters may need updates. The Android store depends on the self-hosted downloader service, and its font library is hosted on `moyu.liaoym.cloud`.
- Fanqie offline downloads support publicly readable books only; VIP/login-only books fail, and you must provide the Windows executable of Tomato-Novel-Downloader yourself.
- The portable build cannot auto-update; download the new version manually.
- The first EPUB implementation renders text and basic formatting only; covers and illustrations are not shown.
- The project ships no accounts, cookies or content. Follow the terms of service of the sites you use.

## License

[MIT](./LICENSE)

This English README is a condensed mirror. The [Chinese README](./README.md) is the primary reference.
