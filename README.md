# Archiver

Material 3 file manager and archive tool for Android 12+ (min SDK 31, target 36).

- Browse (list/grid, tabs, favorites, SD card/USB), search, sort, copy/move/rename/delete
- Open archives like folders; extract, test, add and delete entries (7z, ZIP, TAR); RAR and others are read-only
- Create 7z, ZIP and TAR with level, password and split volumes; open `.001` split sets and multi-part RAR
- Text editor, image, video and audio viewers, APK and split-APK installer
- Root and Shizuku browser for Android/data and system folders
- CI builds debug and release APKs and checks 16KB page alignment of native libraries

RAR archives can be read but not created: the UnRAR licence forbids building a RAR-compatible archiver.

Archives are handled by the official 7-Zip 26.06 command line tool, built in CI from source (`scripts/build-7zz.sh`).

Licence: GPL-3.0-or-later, with an additional permission for 7-Zip/unRAR components. See `LICENSE` and `NOTICE.md`.

## Changes

See [CHANGELOG](app/src/main/assets/CHANGELOG.md); it is also shown in the app under Settings > What's new. Every change to app code bumps `versionCode`/`versionName` in `app/build.gradle.kts` and adds a line there.

## Release signing and publishing

Release APKs must be signed with your own key. Create it once, on your own machine, and keep the file and passwords safe (if you lose the key, installed copies can no longer be updated):

    keytool -genkeypair -v -keystore archiver-release.jks -alias archiver -keyalg RSA -keysize 4096 -validity 36500
    base64 -w0 archiver-release.jks

In the GitHub repo, Settings > Secrets and variables > Actions, add: `KEYSTORE_B64` (the base64 output), `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`archiver`), `KEY_PASSWORD`.

To publish: bump `versionName`/`versionCode` and push to `main`. When that version has no GitHub release yet, CI builds, checks the signature (debug-signed builds are refused) and creates release `vX.Y.Z` with the APK. Settings > Check for updates reads it.
