# Changelog

What is new for people who use the browser. Versions follow [Semantic Versioning](https://semver.org).

## Unreleased

## [0.8.2] - 2026-12-28

### Changed
- The first version signed with the release key. Uninstall an older version once before installing it, which
  deletes its bookmarks and settings. Later versions install over it.

### Fixed
- On Android 16, "Download complete" came down from the top only while no older notice about a download was left.

## [0.8.0] - 2026-12-27

### Changed
- Rust Browser is now called Stark Browser, with a hawk as its logo. It installs over the version before and keeps
  bookmarks, settings and downloads.

## 0.7.4 - 2026-12-27

### Added
- A button for the small video window next to the shield, while a page plays a video.
- If the browser could not start, it says why, with a report to copy and a button to open it again.
- A hint if the phone or its settings do not allow small video windows.
- Bottom bar with Home, Bookmarks, Search, Tabs and Menu, and a button of your choice next to the
  address.
- A menu whose entries you can move and hide, "Shred site data", recent tabs, and links copied without tracking.
- Start page with drawn landscapes, and favorites or the sites you visit most.
- Settings in groups, with a search.
- Tab groups with names and colors.
- Downloads by kind and day, with search, speed, rename and delete, and a folder of your choice.
- The small video window also opens for videos that play in a page, not only for those in full
  screen, and has buttons to skip 10 seconds.
- A lock for private tabs.
- Scripts and stand-ins that filter lists ask for, rules that look at texts, and two more lists:
  against boxes over pages, and against bars that ask you to open an app.
- Android asks once whether videos and downloads may show their controls in the notification bar.
- Notifications for downloads: how far they are, with Pause and Cancel, and when they are done.
  They come down at the top of the screen when a download starts and ends.
- Large files are downloaded over four connections at once, where the server allows it.
- Downloads can also be narrowed to apps and archives, and every kind says how many there are.

### Changed
- Ads cannot open windows or ask to open another app any more, not even after a tap. A site whose
  shield is down can.
- Reader mode is only offered at the bottom of a page if you switch that on. It is in the menu.

### Fixed
- A crash at the start, in the engine's own code generator. It is switched off in the main process, where it is not needed. Pages keep it.
- YouTube is not told any more that the browser was left, so that its videos can go on in the small window and in the
  background. Tested with a page that behaves like YouTube, not with YouTube itself.
- The keyboard cannot stay open any more after you leave the address field.
- With fast internet and slow storage, a large download used only one of its four connections, and
  could not be stopped for a while.
- The small video window also opens for players that a site takes from another one, after going
  back to a page, and on phones that do not open it by themselves.
- Scrolling stays smooth while comments load, and the bars no longer turn back while a page flies on.
- Letters typed fast on a real keyboard keep their order in pages.
- Hidden bars leave no strip at the lower edge, and the keyboard no longer covers fields in sheets.
- The black theme is black in private tabs as well.
- YouTube holds videos back whose ads are blocked. Its mobile page now asks for them without ads.
- Requests of pages no longer pass the blocker twice, and the parts of a YouTube video do not wait for it.

## 0.6.0 - 2026-12-26

The first public preview.

### Added
- Pages by GeckoView 162, the engine of Firefox, with a Rust core around it.
- Ad and tracker blocker with nine lists, two strengths and a Shields panel for each site.
- Blocking of ads inside YouTube's answers, and switches that hide Shorts, promoted videos,
  members-only videos and Playables.
- Full screen, background play, picture-in-picture and media controls.
- Bars that hide while scrolling, an address bar at the top or bottom, tab previews, and a start
  page with statistics, search engines, sites and your own picture.
- Private tabs, HTTPS first, link cleaning, fingerprinting protection, encrypted DNS.
- Bookmarks, history, resumable downloads, offline pages, reader mode, find in page, zoom, desktop
  sites, dark websites, own scripts and styles.
- Error pages with technical details, and crash reports that stay on the phone.

### Fixed
- The likely cause of a rare crash during downloads: a foreground service that stopped too early.

[0.8.2]: https://github.com/Dev-hari1433/Stark-Browser/releases/tag/v0.8.2
[0.8.0]: https://github.com/Dev-hari1433/Stark-Browser/releases/tag/v0.8.0
