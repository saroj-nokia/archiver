package dev.saroj.archiver

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Update check against this app's GitHub releases. Runs only when the user asks; nothing is sent but the request itself. */
object Updater {
    class Release(val name: String, val notes: String, val code: Long, val url: String, val sha256: String, val size: Long)

    private const val LATEST = "https://api.github.com/repos/saroj-nokia/archiver/releases/latest"
    private const val DOWNLOADS = "https://github.com/saroj-nokia/archiver/releases/download/"
    private val ASSET = Regex("""archiver-.+-(\d+)\.apk""") // archiver-<versionName>-<versionCode>.apk

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000
        setRequestProperty("User-Agent", "Archiver-updater")
    }

    /** Newest release with an APK, or null when there is none yet. */
    fun latest(): Release? {
        val c = open(LATEST).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            if (c.responseCode == 404) return null
            if (c.responseCode != 200) throw IOException("GitHub answered ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val assets = j.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val m = ASSET.matchEntire(a.getString("name")) ?: continue
                val url = a.getString("browser_download_url")
                require(url.startsWith(DOWNLOADS)) { "Unexpected download address" } // trust boundary: only this repo's releases
                val digest = a.optString("digest")
                require(digest.startsWith("sha256:")) { "The release has no checksum" }
                return Release(j.getString("tag_name"), j.optString("body"), m.groupValues[1].toLong(), url, digest.removePrefix("sha256:"), a.getLong("size"))
            }
            return null
        } finally { c.disconnect() }
    }

    /** Downloads and verifies the APK; a file that fails any check is deleted. */
    fun download(ctx: Context, r: Release, onPct: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "archiver-${r.code}.apk")
        val md = MessageDigest.getInstance("SHA-256")
        val c = open(r.url)
        try {
            if (c.responseCode != 200) throw IOException("Download failed (${c.responseCode})")
            c.inputStream.use { i ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 shl 10)
                    var got = 0L
                    while (true) {
                        val n = i.read(buf); if (n < 0) break
                        o.write(buf, 0, n); md.update(buf, 0, n); got += n
                        onPct((got * 100 / r.size).toInt().coerceIn(0, 100))
                    }
                }
            }
            check(md.digest().joinToString("") { "%02x".format(it) } == r.sha256) { "Checksum mismatch. The download was discarded." }
            val info = ctx.packageManager.getPackageArchiveInfo(out.path, 0)
            check(info?.packageName == ctx.packageName && info.longVersionCode == r.code) { "The downloaded file is not this app's update." }
            return out
        } catch (e: Throwable) {
            out.delete(); throw e
        } finally { c.disconnect() }
    }
}

/** Settings row: check GitHub for a newer release, show its notes, download, verify, install. */
@Composable
fun UpdateRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Updater.Release?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var pct by remember { mutableIntStateOf(-1) }

    fun fail(e: Throwable) { msg = e.message ?: "Update failed" }
    val ver = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } }
    Column {
        SettingRow(
            "Check for updates", if (busy && pct < 0) "Checking..." else "Version $ver", Icons.Default.SystemUpdate,
            Modifier.clickable(enabled = !busy) {
                scope.launch {
                    busy = true
                    runCatching { withContext(Dispatchers.IO) { Updater.latest() } }
                        .onSuccess { r ->
                            val mine = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
                            if (r != null && r.code > mine) found = r else msg = "You have the latest version."
                        }.onFailure(::fail)
                    busy = false
                }
            },
        )
        if (pct >= 0) LinearProgressIndicator({ pct / 100f }, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
    }
    found?.let { r ->
        AlertDialog(
            onDismissRequest = { if (pct < 0) found = null },
            title = { Text("Update ${r.name}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("${r.size shr 20} MB download", style = MaterialTheme.typography.labelMedium)
                    Text(r.notes.replace(Regex("(?m)^- "), "\u2022 "), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton({
                    scope.launch {
                        pct = 0
                        runCatching {
                            withContext(Dispatchers.IO) { installPackage(ctx, Updater.download(ctx, r) { pct = it }) }
                        }.onFailure(::fail)
                        pct = -1; found = null
                    }
                }, enabled = pct < 0) { Text(if (pct < 0) "Download and install" else "Downloading $pct%") }
            },
            dismissButton = { TextButton({ found = null }, enabled = pct < 0) { Text("Later") } },
        )
    }
    msg?.let { m ->
        AlertDialog(onDismissRequest = { msg = null }, text = { Text(m) }, confirmButton = { TextButton({ msg = null }) { Text("OK") } })
    }
}
