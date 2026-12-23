# Notices

Archiver is free software under the **GNU General Public License, version 3 or (at your option) any later version**
(see `LICENSE`).

## Additional permission under GNU GPL version 3, section 7

If you modify this program, or any covered work, by linking or combining it with **7-Zip**
(or a modified version of it), including the parts of those libraries that are covered by the unRAR licence
below, the copyright holders of this program give you additional permission to convey the resulting work.
The source of those libraries is not part of this program's Corresponding Source; it is available from their
own projects, and their own licences apply to them.

## Third-party components

The same credits are shown in the app under Settings > About and credits (`About.kt`); keep both in step.

| Component | Licence |
|---|---|
| 7-Zip 26.06 (`7zz`, built unmodified from github.com/ip7z/7zip tag 26.06 by `scripts/build-7zz.sh`, shipped as `lib7zz.so` and run as a separate program) | GNU LGPL 2.1 or later; unRAR restriction below for the RAR code; BSD-3-Clause for the LZFSE and Zstandard decoders; BSD-2-Clause for Xxh64 |
| payload-dumper-go (built unmodified from github.com/ssut/payload-dumper-go at a pinned commit by `scripts/build-payload.sh`, shipped as `libpayload.so`, run as a separate program) with liblzma from XZ Utils 5.8.5, zstd, brotli, protobuf and other Go libraries | Apache License 2.0 for payload-dumper-go; liblzma 0BSD/public domain; others permissive (BSD/MIT) |
| Jetpack Compose, AndroidX, Media3 | Apache License 2.0 |
| Coil | Apache License 2.0 |
| Shizuku API | MIT |
| Kotlin and kotlinx.coroutines | Apache License 2.0 |

## unRAR restriction (applies to the RAR decoder inside 7-Zip)

The RAR decoding in 7-Zip is based on the UnRAR source by Alexander Roshal. Its licence allows use in software that
*reads* RAR archives, but says the source **cannot be used to develop a RAR (WinRAR) compatible archiver or to
re-create the RAR compression algorithm, which is proprietary**. For that reason Archiver can open, browse, test and
extract RAR archives but can never create them. The full UnRAR licence is distributed with the UnRAR source
(https://www.rarlab.com/rar_add.htm). This licence is not GPL-compatible, which is why the additional permission
above exists.

This file is a good-faith summary written for the project owner, not legal advice.
