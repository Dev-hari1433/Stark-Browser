<div align="center">

<img src="docs/images/banner.webp" alt="Stark Browser for Android" width="100%">

<br><br>

**A private, ad-blocking web browser for Android.**<br>
Pages by [GeckoView](https://geckoview.dev), the engine of Firefox. Decisions by a core written in Rust.<br>
Interface in Kotlin and Jetpack Compose.

[![Android](https://github.com/Dev-hari1433/Stark-Browser/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Dev-hari1433/Stark-Browser/actions/workflows/android.yml)
[![Release 0.8.2](docs/images/badges/release.svg)](https://github.com/Dev-hari1433/Stark-Browser/releases/latest)
[![Download the APK](docs/images/badges/download.svg)](https://github.com/Dev-hari1433/Stark-Browser/releases/latest)
[![License: MIT](docs/images/badges/license.svg)](LICENSE)

![Android 8+](docs/images/badges/android.svg)
![Rust](docs/images/badges/rust.svg)
![Kotlin](docs/images/badges/kotlin.svg)
![GeckoView](docs/images/badges/geckoview.svg)

[**Download**](#download) ·
[Screenshots](#screenshots) ·
[What is new](#what-is-new) ·
[Features](#features) ·
[How it works](#how-it-works) ·
[Build](#build-from-source) ·
[Contribute](#contributing)

<br>

<a href="https://github.com/Dev-hari1433/Stark-Browser/blob/main/docs/video/stark-browser-promo.mp4"><img src="docs/video/preview.webp" alt="Stark Browser in 38 seconds: ads and trackers blocked, the small video window, locked private tabs, tab groups and fast downloads" width="100%"></a>

[**▶ Watch it with sound**](https://github.com/Dev-hari1433/Stark-Browser/blob/main/docs/video/stark-browser-promo.mp4) (38 seconds)<br>
<sub>Film in the small window: <a href="https://peach.blender.org/">Big Buck Bunny</a>, © Blender Foundation, <a href="https://creativecommons.org/licenses/by/3.0/">CC BY 3.0</a></sub>

</div>

---

## Download

**[Get the newest APK from Releases](https://github.com/Dev-hari1433/Stark-Browser/releases/latest)**. It needs
Android 8 or newer and a 64-bit ARM phone, which nearly all current ones are.

1. Download the `.apk` file and open it.
2. Allow your browser or file manager to install apps, when Android asks.
3. Compare the file with `SHA256.txt` of the release, if you want to be sure.

> [!NOTE]
> From 0.8.2 on, releases are signed with the project's own key and install over each other. Version 0.8.0 and
> older had a debug key: uninstall them once, which deletes their bookmarks and settings. Not on Google Play yet.

## Screenshots

<table>
<tr>
<td align="center" width="33%"><img src="docs/images/start.webp" alt="Start page: Your sites, and what was blocked" width="250"><br><b>Start page</b><br><sub>Your sites, and what was blocked</sub></td>
<td align="center" width="33%"><img src="docs/images/tabs.webp" alt="Tabs and groups: Pictures of every page, sorted your way" width="250"><br><b>Tabs and groups</b><br><sub>Pictures of every page, sorted your way</sub></td>
<td align="center" width="33%"><img src="docs/images/shields.webp" alt="Shields: See and choose what a site may do" width="250"><br><b>Shields</b><br><sub>See and choose what a site may do</sub></td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/images/video.webp" alt="Video button: One tap next to the shield" width="250"><br><b>Video button</b><br><sub>One tap next to the shield</sub></td>
<td align="center" width="33%"><img src="docs/images/small-window.webp" alt="Small window: The video goes on while you do something else" width="250"><br><b>Small window</b><br><sub>The video goes on while you do something else</sub></td>
<td align="center" width="33%"><img src="docs/images/downloads.webp" alt="Downloads: Sorted by kind and day" width="250"><br><b>Downloads</b><br><sub>Sorted by kind and day</sub></td>
</tr>
<tr>
<td align="center" width="33%"><img src="docs/images/menu.webp" alt="Menu: Move and hide its entries" width="250"><br><b>Menu</b><br><sub>Move and hide its entries</sub></td>
<td align="center" width="33%"><img src="docs/images/reader.webp" alt="Reader mode: Only the article" width="250"><br><b>Reader mode</b><br><sub>Only the article</sub></td>
<td align="center" width="33%"><img src="docs/images/settings.webp" alt="Settings: In groups, with a search" width="250"><br><b>Settings</b><br><sub>In groups, with a search</sub></td>
</tr>
</table>

<sub>Taken from the release APK of version 0.8.0 on an Android 14 emulator. The film is
<a href="https://peach.blender.org/">Big Buck Bunny</a>, © Blender Foundation,
<a href="https://creativecommons.org/licenses/by/3.0/">CC BY 3.0</a>. Text and photo in the reader are from Wikipedia's article
<a href="https://en.wikipedia.org/wiki/Lighthouse">Lighthouse</a>, which names authors and licences.</sub>

## What is new

**In 0.8.2**

- **Signed with the project's own key:** from now on, a new version installs over the one before and keeps your
  bookmarks and settings. Only 0.8.0 and older have to be uninstalled first.
- **"Download complete" comes down from the top on Android 16** too, also while older download notices are still there.

**In 0.7 and 0.8.0**

- **A new name and logo:** Rust Browser is now Stark Browser, with a hawk as its logo.
- **A button for the small video window**, next to the shield while a video plays. The window also opens by itself when
  you leave the browser.
- **Five buttons within reach of your thumb:** Home, Bookmarks, Search, Tabs and Menu. The menu can be arranged as you like.
- **Tab groups** with names and colors, made by dragging one tab onto another.
- **A downloads screen** that sorts by kind and day and can search. Large files come over four connections at once.
- **Stronger blocking:** two more lists, and pages can no longer open ad windows or push you into another app.
- **A new start page** with six drawn landscapes, and settings in groups with a search.
- **A lock for private tabs**, opened with your fingerprint, face or PIN.
- **If the browser ever fails to start**, it says why and can be opened again, instead of closing without a word.

Everything else is in the [changelog](CHANGELOG.md).

## Features

### Privacy

- Blocks ads and trackers with eleven filter lists that update themselves; ten come with the app
- Runs the scripts and stand-ins that the lists ask for, so that fewer sites break or complain
- Shields panel for every site: what was blocked, Standard or Aggressive, scripts, fingerprinting,
  cookie notices, and "Shred site data" to forget a site
- HTTPS first, or HTTPS only; tracking parts are cut from links, also when you copy them
- Encrypted DNS if you want it, never forced on you
- Private tabs in a session of their own, kept out of screenshots, with a lock if you like
- No account, and no telemetry in the app. Crash reports stay on the phone until you share them

### YouTube and video

- Takes ads out of YouTube's own answers before its player sees them
- Small window by button or by leaving the browser, with buttons to skip 10 seconds
- Background play, with controls in the notification bar and on the lock screen
- Hides Shorts, promoted videos, members-only videos and Playables, if you like

### Tabs and pages

- Tabs as pictures or as a list, in groups, with undo and recently closed tabs
- Swipe the address bar to change tabs, pull down to reload, swipe from the edge to go back
- Reader mode, find in page, zoom, desktop sites, and pages saved for reading offline
- Seven search engines and your own ones, by typing, voice or scanning a code

### Downloads

- Notifications with progress, Pause and Cancel; downloads go on after a break
- Four connections at once for large files, where the server allows it
- Images, videos, documents, audio, apps and archives apart, with search, rename and delete

### Made yours

- Address bar at the top or at the bottom, a button of your choice next to it, bars that slide away while you read
- A menu whose entries you move and hide
- Dark, light and black themes, colors from your wallpaper, six landscapes or your own picture

### For the curious

- Your own scripts and styles for any site
- Error pages that say what really went wrong, with a report to copy
- `about:net`, `about:perf`, `about:adblock` and `about:inspector`

## How it works

```mermaid
flowchart TB
    UI["<b>Interface</b><br>Kotlin, Jetpack Compose"]
    Core["<b>Rust core</b><br>tabs, page loads, search, settings"]
    Net["<b>browser-net</b><br>filter lists, downloads, encrypted DNS"]
    Store["<b>browser-storage</b><br>bookmarks, history, SQLite"]
    Gecko["<b>GeckoView</b><br>pages, in processes of their own"]
    Ext["<b>Built-in extension</b><br>asks before every request"]

    UI <-->|UniFFI| Core
    Core --> Net
    Core --> Store
    UI <--> Gecko
    Gecko <--> Ext
    Ext -->|"allow, block or change?"| Net
```

The interface says what you want, the Rust core decides, and the engine does it. For each request of a
page, the extension asks the block lists in Rust. It waits 50 ms for the answer, then the request
starts. An answer that comes up to a second later still stops it, so pages never hang
on a busy phone. A fault in Rust becomes a message and not a crash.

| Path | What it is |
|---|---|
| [`android/app`](android/app) | The app |
| [`android/e2e`](android/e2e) | Tests that use the finished release APK from outside |
| [`crates/browser-core`](crates/browser-core) | Address bar, search engines, page loads, reports, tabs, settings |
| [`crates/browser-net`](crates/browser-net) | Filter lists, downloads, encrypted DNS, link cleaning |
| [`crates/browser-storage`](crates/browser-storage) | Bookmarks, history and downloads in SQLite |
| [`crates/browser-reader`](crates/browser-reader), [`browser-ext`](crates/browser-ext) | Reader mode; own scripts, styles and dark websites |
| [`crates/browser-engine`](crates/browser-engine), [`browser-ffi`](crates/browser-ffi) | What the core asks of an engine; the library the app loads |

More: [Architecture](docs/ARCHITECTURE.md) · [Progress and what is not proven](docs/PROGRESS.md) ·
[Report on version 0.7](docs/UX_POLISH_REPORT.md) ·
[Production review](docs/PRODUCTION_REVIEW_REPORT.md) · [Changelog](CHANGELOG.md)

## Build from source

You need the Android SDK (platform 37.2, NDK 29.0.14206865), Java 17, Rust through
[rustup](https://rustup.rs), and `cargo install cargo-ndk`.

```sh
git clone https://github.com/Dev-hari1433/Stark-Browser.git
cd Stark-Browser
cargo test --workspace                       # the Rust half, on any computer

cd android
./gradlew :app:assembleRelease               # for phones, ARM64
./gradlew -Pabi=x86_64 :app:assembleRelease  # for emulators
```

The APK is in `android/app/build/outputs/apk/release/`. Without a key of your own it carries the debug
key; [RELEASE.md](docs/RELEASE.md) says how to sign.

## Tests

378 Rust tests, 38 tests of the extension, unit tests of the app, and 91 end-to-end tests. Those need no special build: they install
the minified release APK, tap and type like a person, and look at the screen. Releases run them on Android 14 and 16. They open real sites, and
turn on airplane mode to prove that the same checks can fail. Version 0.7.4 was also
installed over 0.6.0 on Android 11, 14, 15 and 16, and opened ten times on each.

```sh
cd android
adb install app/build/outputs/apk/release/app-release.apk
./gradlew :e2e:installDebug
adb shell am instrument -w dev.rustbrowser.e2e/androidx.test.runner.AndroidJUnitRunner
```

> [!WARNING]
> They delete the data of the browser on that device.

What cannot be proven on an emulator is [listed openly](docs/UX_POLISH_REPORT.md#what-only-a-phone-can-show).
YouTube with sound is one of these, because YouTube asks emulators to prove that they are a person.

## Contributing

Bug reports, ideas and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md), or
[open an issue](https://github.com/Dev-hari1433/Stark-Browser/issues/new/choose). Please report security
problems [in private](SECURITY.md).

## License

The code of this project is under the [MIT licence](LICENSE).

It stands on the work of others, which keeps its own licences: GeckoView by Mozilla (MPL 2.0),
[adblock-rust](https://github.com/brave/adblock-rust) by Brave (MPL 2.0), and the
[filter lists](crates/browser-net/lists/README.md) of EasyList, uBlock Origin and AdGuard (GPL 3.0, or
CC BY-SA for EasyList).

Stark Browser is an independent project, called Rust Browser until version 0.7.4. It is not connected with the Rust Foundation, Mozilla, Brave,
Google, Marvel, or any other company with Stark in its name. Their names belong to them.
