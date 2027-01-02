## 0.9.12 - 2027-01-02
- Fix (Classic): file names now line up in list view; folder and archive glyphs no longer sit further left than app icons and thumbnails.

## 0.9.11 - 2027-01-02
- Fix (glass): the bottom tab bar labels were squeezed together and buttons, pills and rows lost their size and padding. Broken by 0.9.10.

## 0.9.10 - 2027-01-02
- Glass: the header now also shrinks in grid view and gets shorter as you scroll, so the list gains room; file rows light up under your finger when pressed.

## 0.9.9 - 2027-01-02
- Glass motion: the tab bar capsule slides to the chosen tab with a springy stretch and the icon pops; buttons, pills, the + button and dialog buttons spring down when pressed with a soft highlight under your finger; dialogs spring in; the big title shrinks and the small line above it fades as you scroll the list.

## 0.9.8 - 2027-01-02
- Build cleanup: the generic file icon uses the current (auto-mirrored) icon. No visible change.

## 0.9.7 - 2027-01-02
- File icons: APKs show their own app icon, audio files show their embedded cover art, and other files get a type icon (app, music, video, image, PDF, text, file). Works in both UIs, list and grid. Loaded only for visible rows, two at a time, and remembered while you scroll.

## 0.9.6 - 2027-01-01
- Install dialog (glass): Cancel and the archive button no longer touch, "Install" no longer wraps onto two lines; "Open as archive" is now "As archive". Glass buttons are slightly narrower.

## 0.9.5 - 2026-01-01
- Glass dialogs now use Android's own blur behind the dialog window (Compose 1.13), so every dialog is blurred, including ones shown outside the file list. If the system has blur switched off, the old page blur is used instead. The actions sheet and side drawer keep the page blur.

## 0.9.4 - 2026-12-31
- Build cleanup: moved list rows to the new list item form and gathered the deprecated password/sheet calls in one place. No visible change.

## 0.9.3 - 2026-12-31
- Under the hood: Compose 1.13 (faster borders, lighter state handling) and Android 37.1 build target. No visible changes.

## 0.9.2 - 2026-12-31
- Build cleanup only: removed a redundant null check flagged by the compiler. No visible change.

## 0.9.1 - 2026-12-31
- Under the hood: updated the build tools (Kotlin 2.4, Android Gradle Plugin 9, Compose 1.12, targets Android 37 APIs) and the Haze blur library to 2.0. No visible changes; if something looks or behaves differently, please tell me.

## 0.9.0 - 2026-12-31
- New option in Settings (glass mode only): "Live blur (heavy)", off by default. When on, the bottom bar blurs the files scrolling under it as you scroll (uses the Haze library). It costs more GPU, so switch it off if scrolling feels slow.

## 0.8.5 - 2026-12-31
- Glass: the side drawer (Storage, Favorites) is now a tinted glass panel with rounded edge and light border, the page behind it is blurred while it is open, the selected storage uses the accent tint, and the headings match the rest of the glass look.

## 0.8.4 - 2026-12-31
- Extract payload: the None/All and Cancel buttons no longer touch each other.

## 0.8.3 - 2026-12-31
- Glass: the tick in checkboxes (Extract payload list) was pale on a pale box and hard to see; checkboxes and switches now use the accent colour with a dark tick.

## 0.8.2 - 2026-12-31
- Glass dialogs that appear outside the file list (such as "Installed Archiver") no longer show black text on the dark background; the text now follows the theme. Dialogs are also a little more solid.

## 0.8.1 - 2026-12-31
- Glass: the actions sheet and dialogs are now see-through tinted glass over the blurred page (they were solid dark), and the text fields in Create archive have glass fills.
- Create archive: formats, split sizes, methods and dictionary sizes sit in tidy equal-width rows instead of a ragged wrap.
- Actions sheet: "Open as archive" no longer gets cut off, and a single file shows its size under its name instead of repeating the name.

## 0.8.0 - 2026-12-31
- Glass look redone to match the design: big title with round Search and More buttons, a path pill (tap it to go up), taller rows with coloured folder/archive tiles, and a floating bar with Browse, Recent, Archives and Settings plus a round + button.
- Recent shows the newest files on the storage and Archives lists the archives on it. Each is scanned only while its tab is open.
- Selecting files opens a grid of action tiles; dialogs have pill buttons; Settings and Create archive are rebuilt as glass cards, with Classic and Glass preview pictures for the interface style.
- Classic is unchanged.

## 0.7.1 - 2026-12-31
- Glass look now covers every screen and popup: all dialogs, menus, the side drawer, folder tabs, buttons, and the viewers' and archive browser's backgrounds. The page behind a dialog or sheet is blurred so text no longer bleeds through.
- Glass bar: Settings moved to a gear icon in the top bar (the duplicate tab is gone) and the bar is more solid so files scrolling under it don't clash with its labels.

## 0.7.0 - 2026-12-31
- New experimental "Glass" look (Settings > Appearance > Interface style, off by default): a soft gradient background, a translucent file panel, a floating bar at the bottom (Browse, Places, Search, Settings) and glass Settings, Create archive and options sheet. The classic look is unchanged. Other screens (viewers, archive browser) keep the classic look for now.

## 0.6.0 - 2026-12-30
- Payload extraction now handles incremental OTAs: it detects them, asks for the folder with the previous version's images and checks the files are there. Partitions that use update methods the extractor cannot rebuild yet (PUFFDIFF, ZUCCHINI, LZ4DIFF) now give a clear message listing them, and the other partitions still extract.

## 0.5.6 - 2026-12-30
- Switching between Light and Dark no longer flashes grey at the top: the top bar now changes colour at once, like the rest of the screen.

## 0.5.5 - 2026-12-25
- Moving a folder to another storage no longer drops symbolic links: they are copied as links, and if the destination cannot hold them the move stops and the original stays.
- Root/Shizuku browser: deleting resolves symbolic links first, so the "protected path" check cannot be slipped past through a link.
- Incremental updates and downloads: a malformed patch or a wrong file size in the release info is now rejected instead of hanging or crashing.

## 0.5.4 - 2026-12-25
- Fixed the "Normal" compression button showing as "Norma": the label was clipped by the button padding. Same fix for the Settings choice rows.

## 0.5.3 - 2026-12-24
- Create archive dialog redesigned: labelled sections (Format, Compression, Split into parts, Password), formats wrap instead of scrolling sideways, a live file-extension suffix on the name, show/hide password, and the method, dictionary and solid options tucked under "More options" with a one-line summary.

## 0.5.2 - 2026-12-24
- The update dialog now says up front whether an incremental patch will be used ("Patch download: 349 KB") or that there is no patch for your version. Before, it showed only the full size.

## 0.5.1 - 2026-12-24
- Storage: the downloaded update file (about 13 MB), file previews and staging folders in the app's cache are now deleted the next time the app starts, instead of staying until the next update check.

## 0.5.0 - 2026-12-24
- New (experimental, off by default): incremental updates. Turn on Settings > Incremental updates. When a release has a patch for your installed version, Check for updates downloads that small patch (often well under 1 MB) and rebuilds the new APK from the installed app. The result must match the release's checksum; if anything fails, the full APK is downloaded instead.
- Patches are published from the next release onward, so the first benefit comes with the update after this one.

## 0.4.5 - 2026-12-24
- Faster, lighter folder browsing: sorting a folder builds fewer temporary strings and sorts in one pass, and each row's size and date text is built once instead of on every redraw (for example when you select a file). Behaviour is unchanged.

## 0.4.4 - 2026-12-24
- Fix: Check for updates could fail with "GitHub answered 403" (GitHub limits anonymous API requests per IP address). Updates are now read from a small file attached to each release, which has no such limit. The message for a real limit is clearer.

## 0.4.3 - 2026-12-23
- Fix: creating a 7z, ZIP or TAR archive showed an error with a path like .tmp-123 and the new archive did not appear in the list. The archive was written, but cleaning up a temporary folder that was never needed reported a failure. (Introduced in the version with TAR.GZ/BZ2/XZ support.)

## 0.4.2 - 2026-12-23
- Fix: with the app set to Light while the phone is in dark mode (or the other way round), the status bar icons (clock, battery, signal) were invisible. They now follow the app theme.

## 0.4.1 - 2026-12-23
- Settings redesigned: grouped sections (Appearance, Archives, App) with icons, segmented choices and one-line explanations. Check for updates, What's new and About are now list rows.

## 0.4.0 - 2026-12-23
- New: Settings > About and credits. Shows the version, the licence, the source link, and credits for the projects Archiver is built on (7-Zip, payload-dumper-go, XZ Utils, Compose, Media3, Coil, Shizuku and more) with their authors and licences.

## 0.3.2 - 2026-12-23
- Fix: release notes now show bullets instead of a raw "- " (update dialog and What's new).
- The install result popup and notification now show the installed version as well as the package name.

## 0.3.1 - 2026-12-23
- Test release for Settings > Check for updates. No other change.

## 0.3.0 - 2026-12-23
- New: Settings > Check for updates. Reads this app's GitHub releases, shows the release notes, downloads the APK, checks its SHA-256 and package, then installs it. Only runs when you tap it.
- The app now has the INTERNET permission, used only for that button.
- Release builds are published from version tags (vX.Y.Z) and must be signed with the release key.

## 0.2.0 - 2026-12-23
- New: extract partitions from an OTA payload.bin (picker, progress, free-space check). Works on payload.bin itself or on a ROM zip that contains one.
- New: open text, images, video, audio and PDF files inside an archive without extracting them first. Back returns to the archive; the temporary copy is deleted.
- New: what's new screen (Settings) and a version number that changes with every update.
- Fix: payload.bin extraction failed because the helper program was missing from the APK.
- Fix: opening, extracting or deleting a single file inside an archive did nothing (and delete said it worked). Both now work, and a name that is not found gives an error.
- Fix: files that are not clean UTF-8 text (for example care_map.pb) failed with "Input length = 1". They now open read-only.

## Before 0.2.0 (versions were not tracked)
2026-12-22
- Security hardening: narrower file sharing scope, safer root/Shizuku path handling, symlink guard, pinned 7-Zip source, optional release signing.
- Warning dialog when an archive would unpack to more than the free storage (zip-bomb guard).
- More archive types in the browser. Create TAR.GZ, TAR.BZ2, TAR.XZ, GZ, BZ2, XZ and WIM. ZIP method, 7z method, dictionary and solid options.
- Fix: 7z PPMd memory setting.

2026-12-20
- 7-Zip 26.06 (built in CI) replaces the old 7-Zip 16.02 library.
- Open APK and split-APK bundles as archives. Multi-part RAR volumes.
- Progress bar for extract and create. Install result as a notification and as a popup, with the reason when it fails.
- Options sheet on long-press, file info dialog (audio, video, images, APK, PDF), no action bar. UI follows the system display and font size.
- PDF viewer: scroll, sharp pinch zoom, go to page, night mode. Fixed blank pages and choppy zoom.
- Memory leak fix (Shizuku binding). R8 release build. GPL-3.0-or-later licence.

2026-12-19
- First builds: Material 3 file browser, extraction, text editor, image/video/audio viewers, APK and split-APK installer, archive browsing and creation (7z, zip, tar), archive test, add/delete entries, split volumes, settings, storage volumes, favorites, tabs, root and Shizuku browsing.
