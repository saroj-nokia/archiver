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
    class Patch(val url: String, val sha256: String, val size: Long)
    class Release(val name: String, val notes: String, val code: Long, val url: String, val sha256: String, val size: Long, val patch: Patch?)

    // update.json is attached to every release by CI. Release downloads have no API rate limit (api.github.com allows only 60 anonymous requests an hour per IP).
    private const val INFO = "https://github.com/saroj-nokia/archiver/releases/latest/download/update.json"
    private const val DOWNLOADS = "https://github.com/saroj-nokia/archiver/releases/download/"
    private val HEX64 = Regex("[0-9a-f]{64}")

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000
        setRequestProperty("User-Agent", "Archiver-updater")
    }

    /** Newest release, or null when none is published yet. */
    fun latest(installed: Long): Release? {
        val c = open(INFO)
        try {
            when (c.responseCode) {
                200 -> {}
                404 -> return null
                403, 429 -> throw IOException("GitHub is limiting requests right now. Try again in a while.")
                else -> throw IOException("GitHub answered ${c.responseCode}")
            }
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val url = j.getString("url")
            require(url.startsWith(DOWNLOADS)) { "Unexpected download address" } // trust boundary: only this repo's releases
            val sha = j.getString("sha256")
            require(HEX64.matches(sha)) { "The release has no valid checksum" }
            val patch = j.optJSONArray("patches")?.let { arr ->
                (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.getLong("from") == installed }?.let {
                    val pu = it.getString("url"); val ps = it.getString("sha256")
                    require(pu.startsWith(DOWNLOADS) && HEX64.matches(ps)) { "Unexpected patch entry" }
                    Patch(pu, ps, it.getLong("size"))
                }
            }
            return Release(j.getString("name"), j.optString("notes"), j.getLong("code"), url, sha, j.getLong("size"), patch)
        } finally { c.disconnect() }
    }

    /** Downloads [url] to [out] and checks its SHA-256; a file that fails is deleted. */
    fun fetch(url: String, out: File, sha256: String, size: Long, onPct: (Int) -> Unit) {
        require(size > 0) { "The release lists no file size" }
        val md = MessageDigest.getInstance("SHA-256")
        var got = 0L
        val c = open(url)
        try {
            if (c.responseCode != 200) throw IOException("Download failed (${c.responseCode})")
            c.inputStream.use { i ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 shl 10)
                    while (true) {
                        val n = i.read(buf); if (n < 0) break
                        o.write(buf, 0, n); md.update(buf, 0, n); got += n
                        if (got > size) throw IOException("The download is larger than announced")
                        onPct((got * 100 / size).toInt().coerceIn(0, 100))
                    }
                }
            }
            check(got == size) { "The download is incomplete." }
            check(md.digest().joinToString("") { "%02x".format(it) } == sha256) { "Checksum mismatch. The download was discarded." }
        } catch (e: Throwable) {
            out.delete(); throw e
        } finally { c.disconnect() }
    }

    fun checkApk(ctx: Context, f: File, code: Long) {
        val info = ctx.packageManager.getPackageArchiveInfo(f.path, 0)
        check(info?.packageName == ctx.packageName && info.longVersionCode == code) { "The downloaded file is not this app's update." }
    }

    /** Downloads and verifies the full APK. */
    fun download(ctx: Context, r: Release, onPct: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "archiver-${r.code}.apk")
        fetch(r.url, out, r.sha256, r.size, onPct)
        try { checkApk(ctx, out, r.code) } catch (e: Throwable) { out.delete(); throw e }
        return out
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
    var status by remember { mutableStateOf("") }

    fun fail(e: Throwable) { msg = e.message ?: "Update failed" }
    val ver = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } }
    Column {
        SettingRow(
            "Check for updates", if (busy && pct < 0) "Checking..." else "Version $ver", Icons.Default.SystemUpdate,
            Modifier.clickable(enabled = !busy) {
                scope.launch {
                    busy = true
                    runCatching { withContext(Dispatchers.IO) { Updater.latest(ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode) } }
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
                    val p = r.patch
                    val size = when {
                        !Prefs.deltaUpdates -> "${r.size shr 20} MB download"
                        p != null -> "Patch download: ${p.size / 1024} KB (the full update is ${r.size shr 20} MB)"
                        else -> "${r.size shr 20} MB download (no patch for your version)"
                    }
                    Text(size, style = MaterialTheme.typography.labelMedium)
                    if (status.isNotEmpty()) Text(status, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
                    Text(r.notes.replace(Regex("(?m)^- "), "\u2022 "), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton({
                    scope.launch {
                        pct = 0
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val p = r.patch
                                var apk: File? = null
                                if (Prefs.deltaUpdates && p != null) {
                                    status = "Downloading a patch (${p.size / 1024} KB)..."
                                    apk = runCatching { Delta.rebuild(ctx, r, p) { pct = it } }.getOrElse { status = "Patch not used (${it.message}). Downloading the full update..."; null }
                                }
                                installPackage(ctx, apk ?: Updater.download(ctx, r) { pct = it })
                            }
                        }.onFailure(::fail)
                        pct = -1; status = ""; found = null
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
