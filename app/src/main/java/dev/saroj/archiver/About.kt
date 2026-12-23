package dev.saroj.archiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private class Credit(val name: String, val by: String, val licence: String, val url: String, val used: String)

// Keep in step with NOTICE.md and app/build.gradle.kts when a component is added, removed or upgraded.
private val CREDITS = listOf(
    Credit("7-Zip 26.06", "Igor Pavlov", "LGPL-2.1-or-later (RAR decoder: unRAR licence; some parts BSD)", "https://github.com/ip7z/7zip",
        "Opens, extracts and creates archives. Built unmodified and run as a separate program. The RAR decoder is based on UnRAR by Alexander Roshal, which is why RAR files can be read but never created."),
    Credit("payload-dumper-go", "ssut and contributors", "Apache-2.0", "https://github.com/ssut/payload-dumper-go",
        "Extracts partitions from OTA payload.bin files. Built unmodified and run as a separate program."),
    Credit("XZ Utils (liblzma)", "Lasse Collin and XZ Utils contributors", "0BSD / public domain", "https://tukaani.org/xz/",
        "XZ decoding inside payload-dumper-go."),
    Credit("Go libraries in payload-dumper-go", "Meta (zstd), Aliaksandr Valialkin (gozstd), Andy Balholm (brotli), Joe Tsai (dsnet/compress), Google (protobuf), The Go Authors, spencercw, Dustin Sallings, Vladimir Bauer", "MIT / BSD / Apache-2.0", "https://github.com/ssut/payload-dumper-go/blob/master/go.mod",
        "Compression, protobuf and progress libraries used by payload-dumper-go."),
    Credit("Jetpack Compose, AndroidX and Material 3", "Google and the Android Open Source Project", "Apache-2.0", "https://developer.android.com/jetpack/androidx",
        "The user interface."),
    Credit("Media3 (ExoPlayer)", "Google", "Apache-2.0", "https://github.com/androidx/media", "Video and audio playback."),
    Credit("Coil", "Colin White and Coil contributors", "Apache-2.0", "https://coil-kt.github.io/coil/", "Image and video thumbnails."),
    Credit("Shizuku API", "RikkaApps", "MIT", "https://github.com/RikkaApps/Shizuku-API", "Optional access to restricted folders through Shizuku."),
    Credit("Kotlin and kotlinx.coroutines", "JetBrains", "Apache-2.0", "https://kotlinlang.org", "The programming language and background work."),
    Credit("Build tools", "Google (Android Gradle Plugin, Android NDK), Gradle Inc., The Go Authors, GitHub", "Apache-2.0 / BSD-3-Clause / service terms", "https://github.com/saroj-nokia/archiver/blob/main/.github/workflows/build.yml",
        "Everything is built on GitHub Actions; the native programs are compiled from pinned source in CI."),
)

@Composable
private fun Link(url: String, text: String = url) {
    val open = LocalUriHandler.current
    Text(text, Modifier.clickable { runCatching { open.openUri(url) } }, MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val ver = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Archiver", style = MaterialTheme.typography.headlineSmall)
            Text("Version $ver", style = MaterialTheme.typography.bodyMedium)
            Text(
                "An archive manager and file browser for Android. Free software under the GNU General Public License, version 3 or (at your option) any later version. It comes with no warranty.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Link("https://github.com/saroj-nokia/archiver", "Source code and issues: github.com/saroj-nokia/archiver")
            Link("https://github.com/saroj-nokia/archiver/blob/main/NOTICE.md", "Licence notices (NOTICE.md)")
            HorizontalDivider()
            Text("Credits", style = MaterialTheme.typography.titleMedium)
            Text(
                "Archiver is built on the work of these projects. Thank you to their authors. Each one keeps its own licence.",
                style = MaterialTheme.typography.bodySmall,
            )
            CREDITS.forEach { c ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("by ${c.by}", style = MaterialTheme.typography.bodySmall)
                    Text("Licence: ${c.licence}", style = MaterialTheme.typography.bodySmall)
                    Text(c.used, style = MaterialTheme.typography.bodySmall)
                    Link(c.url)
                }
            }
        }
    }
}
