# Polish of the interface

26 December 2026, on top of version 0.6.0. What was asked for: an interface as easy and fast as that of
the best Android browsers, under our own brand, and nothing that worked may break.

**In short:** everything on the list is built. The newest version is 0.8.0, described first. In the build of 26 December, of the 87 tests on the finished APK, 86 pass. The last one, YouTube with
sound, cannot be proven on GitHub's machines. Two tests passed only when their groups were run again, see "Checks".

## Version 0.8.0: Stark Browser

27 December 2026. The browser has a name of its own now, and a hawk as its logo. Nothing else changed since 0.7.4.

- New: the name in the app, its reports, the README and the releases; the app icon, also as a themed icon; the pictures for notifications and new tabs.
- Kept on purpose: the package name `dev.rustbrowser`. With another one, Android would install a second app without the bookmarks and settings.

**Checks** on the minified ARM64 release APK of [run 52140862859](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52140862859):

- 90 of the 91 Android tests pass on Android 14 in that run. `TabsTest.tabsLiveInGroups` failed because the test held a tab that
  the list had just drawn anew. Only the test was changed, and it [passes on the same APK](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52146568018).
  YouTube with sound met a robot check again and proves nothing.
- [Installed over 0.7.4](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52142662390) on Android 11, 14, 15 and 16, the app opened ten times out of ten on each.
- `rust-browser-arm64-v8a.apk`, 106,181,917 bytes, SHA-256
  `4ff28bf05010afd696ddf268b70b093c06f0c14878dcb0fe4e9d947202abdb34`

## Version 0.7.4: the start, and videos that go on

27 December 2026. Version 0.7.2 closed at once on the phone it was made for, and videos stopped when the app was left.

| Report | What was done | Shown by |
|---|---|---|
| The app closed right after it was opened | The engine's code generator is switched off in the main process, where only small scripts of the engine itself run. Pages keep it. If a start fails all the same, a plain screen in a process of its own says why, with a report to copy | 60 starts each on an Android 14 emulator: 3 ended by themselves with the generator, none without it. `FaultsTest.aCrashAtTheStartIsExplained` |
| Videos stopped when the app was left | YouTube's page is not told any more that the app was left, and cannot pause the video for it. If the phone or its settings refuse the small window, the app says so once | `VideoTest`: a page like YouTube notices nothing in the small window and behind other apps |
| A button for the small window, as in other browsers | Next to the shield while a video plays | `VideoTest.aButtonOpensTheSmallWindow` |

**Checks** on the minified ARM64 release APK of [run 52120660998](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52120660998):

- All 91 Android tests pass on Android 14. One of them, YouTube with sound, met a robot check again and proves nothing.
- [Installed over 0.6.0](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52122532440) on Android 11, 14, 15 and 16, the
  app opened ten times out of ten on each: after the update, after a restart of the phone, when Android had ended it, newly installed, compiled, and after three crashes made on purpose.
- 378 Rust tests, `fmt`, `clippy`, unit tests, lint, and 38 tests of the extension scripts pass.
- `rust-browser-arm64-v8a.apk`, 106,182,009 bytes, SHA-256
  `f6cac108f9c665082f87a7fdec995af1af590c561e097752fac3438d0f42a6de`

**Not proven:** that this crash is the one the phone had. 0.7.2 never closed by itself in the update tests, and 3 of 60 against 0 of 60
can be chance, although the part that crashed is gone now. The crashes were seen on an emulator that translates ARM64 code. Whether real YouTube goes on in
the small window can only be seen on a phone.

**On the way there:**

- On Android 11, "Open the browser" on the new error screen once led to nothing: Android had forgotten to start the app. The restart now watches for it and asks again. It then worked three times out of three.
- A test of the extension failed once on GitHub, because it gave a busy computer 50 ms for an answer. The answer in that test now needs no timer.

## Version 0.7.2: what the first test on a phone showed

27 December 2026. The sections after this one describe the build before it. On the phone, the small video window did not open, comments on
YouTube and some other sites scrolled unevenly, and downloads were slower than in other browsers.

| Wish | What was done | Shown by |
|---|---|---|
| Small video window | If Android does not open it by itself on leaving the app, the app now asks for it, on every version of Android. Videos in frames of other sites count too | `VideoTest`, five tests. Why it failed on that phone is not known |
| Smooth scrolling | The scripts in a page work when it is idle and in small steps, blocking is decided on a thread of its own, the bars go on in the direction of a throw, and the app asks for the highest refresh rate | Bars moving with a page: half of the frames within 250 ms on the emulator, which says little about a phone |
| Faster downloads | Files of 8 MB and more come over four connections if the server allows it, and are moved to the shared folder in larger steps | `LibraryTest.largeDownloadsComeInPieces`. On this machine, 40 MB from a server that limits every connection: 2.3 instead of 8.2 s. A server without such a limit gains less |
| Notifications at the top | Downloads have new channels of high importance, without sound. They come down once at the start and once at the end | `LibraryTest.downloads`, see below |
| Kinds of downloads | All, Images, Videos, Documents, Audio, Apps, Archives, Pages and Other, each with its number | `LibraryTest.downloadsAreSortedFoundRenamedAndDeleted` |

**Checks** on the minified ARM64 release APK of [run 52101391717](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52101391717), Android 14 emulator:

- 378 Rust tests, `fmt`, `clippy`, unit tests, lint, and 35 tests of the extension scripts pass.
- All 89 Android tests pass. One of them, YouTube with sound, met a robot check again and proves nothing.
- `rust-browser-arm64-v8a.apk`, 106,171,148 bytes, SHA-256
  `d9361d7f724b388be086b9cc1d64f2e0f70f5e9787d657c89e6de00c68618396`

**On the way there,** in versions 0.7.0 and 0.7.1:

- A Rust test failed once in several runs and showed a real fault: while the first connection always had something to read, as
  with fast internet and slow storage, the other three did not begin, and stopping had to wait. With storage
  slowed down on purpose, the old code failed three times out of three, and the new code passed three times.
- `BarsTest.theFiveButtons` failed once and showed another fault: the address field was left, but the keyboard stayed open
  with nothing to type into. The app relied on the change of focus to close it. It now looks after it for three
  seconds and closes it. The fault is rare, so one green run does not prove by itself that it is gone.
- `PagesTest.formsAndTheKeyboard` failed once: every letter arrived, but the form was not sent. It passed on the same APK
  and in the run above. A touch lost by the emulator is the likely cause, not proven. The test now makes a lost touch again and logs it.
- `LibraryTest.downloads` could not see the notification at the top, though Android's own record showed it there for 6.6 seconds. The
  test now asks that record, at the start and at the end of a download.

## Before and after

| | 0.6.0 | Now | Test |
|---|---|---|---|
| Lower bar | Back, Forward, own shortcut, Tabs, Menu | Home, Bookmarks, Search, Tabs, Menu. Holding Tabs opens, closes and makes private tabs. Back and Forward can be added, and the bar can be turned off | `BarsTest`, `SettingsTest.theBarsFollowTheSettings` |
| Address bar | Address and shield | Lock or warning, address with the site in bold, shield with a counter, a button of one's choice, a progress line | `BarsTest`, `PagesTest` |
| Typing an address | Suggestions, copy, share, paste and go | Also copy without tracking, scan a code, speak, and another search engine for one search | `BarsTest.linksAreCopiedWithoutTracking` |
| Menu | Two columns | A row of icons, then a list in groups, whose entries can be moved and hidden | `BarsTest.theMenuIsMadeToMeasure` |
| Start page | Statistics, sites, own picture | Six landscapes drawn by code, statistics, favorites or frequent sites on pages, each with a menu, and a sheet to change all of it | `BarsTest.theStartPageIsMadeToMeasure` |
| Settings | One long list | Fourteen screens and a search that leads to the setting | `SettingsTest.everyGroupOpensAndTheSearchLeadsThere` |
| Tabs | Pictures or a list, with undo | Also groups with names and colors, made by dragging or from a menu, a strip of the group under the page, and closed tabs that come back | `TabsTest.tabsLiveInGroups` |
| Ads | Eight lists that come with the app, one rule for windows: only after a tap | Two more lists, against boxes over pages and "open our app" bars. The scripts, stand-ins and text rules that the lists ask for work too. A window or another app opens only if the tap was meant for it, and nobody is asked | `PagesTest.adsOpenNoWindowsAndAskNothing` |
| Notifications | Downloads had a plain one; playing in the background needed a permission nobody asked for | Downloads show how far they are and how fast, with Pause and Cancel, and a second one says when they are done. Android asks once, when the first video or download starts | `LibraryTest.downloads`, `LibraryTest.aDownloadGoesOnAfterTheAppHasEnded`, `VideoTest` |
| Downloads | A list | Kinds, search, days, speed, free space, rename, delete with or without the file, a folder and a name of one's choice | `LibraryTest.downloadsAreSortedFoundRenamedAndDeleted` |
| Shields | Switches for a site | Whose site it is always shows, and one tap resets it. "Shred site data" deletes what one site stored | `PrivacyTest.aSiteKeepsItsOwnShields` |
| Small video window | Only from full screen, play and pause | Also for a video that plays in its page, opens by itself on leaving the app, grows out of the video, skips 10 seconds, and survives another theme or letter size | `VideoTest.fullScreenTakesTheWholePhone`, `VideoTest.aVideoInThePageBecomesASmallWindow` |
| Private tabs | Violet start page | Their colors in every sheet and dialog, and a lock with the screen lock of the phone | `SettingsTest.privateTabsCanBeLocked` |

Name, icon, landscapes and colors are our own. Nothing was taken from Brave: no name, logo, picture or code.

## Speed

What was done:

- What Rust reports is handed over as finished objects, and Compose now knows that they do not change
  (`compose-stability.conf`). It leaves out everything that looks the same as before.
- The landscape of the start page is kept as a picture, instead of being painted for every frame.
- Files, the database and pictures are read away from the main thread. Site icons (64), tab
  pictures (32) and pictures of downloads (48) have a limit each, and the oldest go first.
- The engine starts with the process, not with the first page. The connection to the search engine is made when
  the address field opens, and that to a likely page while typing. Private tabs do neither.

Measured by `SpeedTest` on the same kind of emulator, once with the APK of 0.6.0 and once with this one:

| | 0.6.0, two runs | Now, two runs |
|---|---|---|
| Cold start, median of five | 1,715 and 1,405 ms | 1,070 and 1,686 ms |
| Bars moving with a page, half of the frames within | 450 and 350 ms | 200 and 400 ms |
| Opening the tabs, half of the frames within | 300 ms (one run) | 150 and 300 ms |
| Scrolling the settings, half of the frames within | 150 ms (one run) | 150 and 300 ms |

Five later runs of this version had cold starts of 942, 955, 1,297, 1,307 and 1,862 ms. GitHub gives every run another machine, and the same version differs from run to run by more than the
two versions do. **So these numbers show no loss, and prove no gain either.**

Loading many parts of a page did get faster. Each of them asks the blocker, and that way is shorter now.
A page with 200 parts, three times in each run:

| | Before that change, one run | After it, five runs |
|---|---|---|
| All 200 parts | 2.5 to 3.8 s | 1.0 to 2.5 s |
| One part, median | 37 to 101 ms | 11 to 31 ms |

**Not proven: 5 % dropped frames at most.** GitHub's emulators draw without a graphics card, and there
even 0.6.0 drops nearly every frame. The numbers only compare the two versions. Smoothness has to be judged on a phone.

## Faults found and fixed

| Fault | Cause and fix |
|---|---|
| Letters typed fast on a real keyboard changed places | Gecko puts a letter where it believes the cursor to be, and learns that late. A letter now waits until the page has confirmed the one before, for a second at most, and not at all on pages that never answer (`TypedKeys`). `PagesTest.aRealKeyboardTypesInOrder` types 126 letters at once |
| A strip of the hidden bar stayed above Android's gesture line | Found by the tests of stage 1. The bars are cut off where Android's begin |
| Videos on YouTube start after up to 20 seconds | YouTube's servers hold a video back for as long as the ad would have run that a blocker removed. The app now asks for the video in a way that carries no such wait. The first video after opening YouTube may still wait. Only a phone can show how well this works |
| The keyboard could cover fields in a sheet | Sheets move above it |
| Black theme: private tabs and the start page were not black | They are. A landscape shows there only if one was chosen |
| With a real keyboard connected, Back did not leave the address field | Android's small keyboard bar took every step back. The app now hears of it first |
| Right after the first start, a slow phone showed a page before the scripts against ads were ready | The page waited 0.3 seconds for them, and now up to 2, together with the check of its address |
| Going back to a page let it ask to open another app | A tap now only counts for the page it was on |
| Entries of the menu could only be hidden with the small switch | The whole row takes the tap |

## Checks

All on the minified ARM64 release APK, [run 52004230739](https://github.com/Dev-hari1433/Stark-Browser/actions/runs/52004230739),
on an Android 14 emulator:

| Check | Result |
|---|---|
| Rust: `fmt`, `clippy`, tests | clean, 371 pass |
| App: unit tests and lint; scripts of the extension | pass; 31 pass |
| Android tests | 86 of 87 pass, `YouTubeTest` with sound is not proven |
| APK | `rust-browser-arm64-v8a.apk`, 106,133,960 bytes, aligned to 16 KB |
| SHA-256 | `82e1f19285ddb927405d2f9958c96b2a8292a4c5452307694980ca1d6fc7ec45` |

**Two tests failed at first:** `SettingsTest.privateTabsCanBeLocked` and `LibraryTest.manySmallDownloadsInARow`. Both times
the app crashed seconds after its start, before the test had checked anything. On the same APK, without any change, both
groups then passed.

Both crashes happened at the address of ARM64 code made while the app runs: once JavaScript compiled by Gecko, once a callback
of JNA, the bridge to Rust. The emulator translates ARM64 code for another processor, and the likely cause is that it
did not do so there. This is not proven, since the crash reports hold no registers. **If the app ever closes by itself on a real
phone, this explanation is wrong,** and the crash report under Settings, "Diagnostics and about" is needed.

## What only a phone can show

- [ ] Scrolling and moving bars feel smooth, and how much battery is used
- [ ] YouTube with sound and without ads. It asks GitHub's machines to prove that they are a person
- [ ] Unlocking private tabs with a fingerprint or face. The test uses a PIN
- [ ] Scanning a code with the camera, and speaking a search
- [ ] The small video window on phones whose makers change it, such as Samsung and Xiaomi
- [ ] A real keyboard by Bluetooth or cable. The test sends the same keys, without the device
