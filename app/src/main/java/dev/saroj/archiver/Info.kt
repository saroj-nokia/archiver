package dev.saroj.archiver

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date
import java.util.zip.ZipFile

/** Rows of (label, value); an empty value makes the label a section heading. */
private class Info(val rows: List<Pair<String, String>>, val icon: Bitmap? = null)

@Composable
fun InfoDialog(f: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var info by remember(f) { mutableStateOf<Info?>(null) }
    LaunchedEffect(f) {
        info = withContext(Dispatchers.IO) {
            runCatching { fileInfo(ctx, f) }.getOrElse { Info(listOf("Error" to (it.message ?: it.toString()))) }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(f.name, maxLines = 2) },
        text = {
            val i = info
            if (i == null) Text("Reading…") else LazyColumn {
                i.icon?.let { item { Image(it.asImageBitmap(), null, Modifier.size(64.dp).padding(bottom = 8.dp)) } }
                items(i.rows) { (k, v) ->
                    if (v.isEmpty()) Text(k, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    else Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Close") } },
    )
}

private fun dur(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

private fun fileInfo(ctx: Context, f: File): Info {
    val r = ArrayList<Pair<String, String>>()
    fun add(k: String, v: String?) { if (!v.isNullOrBlank()) r += k to v }
    fun size(n: Long) = "${Formatter.formatFileSize(ctx, n)} ($n bytes)"
    add("Location", f.parent)
    add("Modified", DateFormat.getDateTimeInstance().format(Date(f.lastModified())))
    add("Access", (if (f.canRead()) "read " else "") + (if (f.canWrite()) "write" else ""))
    if (f.isDirectory) {
        var files = 0; var dirs = 0; var bytes = 0L
        f.walkTopDown().onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }.filter { it != f }
            .forEach { if (it.isDirectory) dirs++ else { files++; bytes += it.length() } }
        add("Contains", "$files files, $dirs folders")
        add("Total size", size(bytes))
        return Info(r)
    }
    add("Size", size(f.length()))
    add("Type", MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "unknown")
    when (f.kind()) {
        Kind.Audio, Kind.Video -> media(f, r)
        Kind.Image -> image(f, r)
        Kind.Pdf -> runCatching {
            android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                android.graphics.pdf.PdfRenderer(fd).use { pr ->
                    r += "Pages" to pr.pageCount.toString()
                    if (pr.pageCount > 0) pr.openPage(0).use { p -> r += "Page size" to "${p.width} × ${p.height} pt (${"%.1f".format(p.width / 72.0 * 25.4)} × ${"%.1f".format(p.height / 72.0 * 25.4)} mm)" }
                }
            }
        }
        Kind.Apk -> return apk(ctx, f, r)
        else -> {}
    }
    return Info(r)
}

private fun media(f: File, r: MutableList<Pair<String, String>>) {
    val m = MediaMetadataRetriever()
    try {
        m.setDataSource(f.path)
        fun key(k: Int) = m.extractMetadata(k)
        fun add(l: String, v: String?) { if (!v.isNullOrBlank()) r += l to v }
        key(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { add("Duration", dur(it)) }
        key(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { add("Overall bitrate", "${it / 1000} kbps") }
        add("Container", key(MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
        r += "Tags" to ""
        add("Title", key(MediaMetadataRetriever.METADATA_KEY_TITLE))
        add("Artist", key(MediaMetadataRetriever.METADATA_KEY_ARTIST))
        add("Album", key(MediaMetadataRetriever.METADATA_KEY_ALBUM))
        add("Album artist", key(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST))
        add("Composer", key(MediaMetadataRetriever.METADATA_KEY_COMPOSER))
        add("Genre", key(MediaMetadataRetriever.METADATA_KEY_GENRE))
        add("Track", key(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER))
        add("Year", key(MediaMetadataRetriever.METADATA_KEY_YEAR))
        add("Date", key(MediaMetadataRetriever.METADATA_KEY_DATE))
        add("Location", key(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        val rot = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
        if (rot != null && rot != "0") add("Rotation", "$rot°")
    } finally { runCatching { m.release() } }
    val x = MediaExtractor()
    try {
        x.setDataSource(f.path)
        for (i in 0 until x.trackCount) {
            val t = x.getTrackFormat(i)
            val mime = t.getString(MediaFormat.KEY_MIME).orEmpty()
            r += "Track ${i + 1}: $mime" to ""
            fun int(k: String) = if (t.containsKey(k)) t.getInteger(k) else null
            if (mime.startsWith("video/")) {
                if (int(MediaFormat.KEY_WIDTH) != null) r += "Resolution" to "${int(MediaFormat.KEY_WIDTH)} × ${int(MediaFormat.KEY_HEIGHT)}"
                if (t.containsKey(MediaFormat.KEY_FRAME_RATE)) r += "Frame rate" to "${runCatching { t.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrElse { t.getFloat(MediaFormat.KEY_FRAME_RATE).toInt() }} fps"
            }
            if (mime.startsWith("audio/")) {
                int(MediaFormat.KEY_SAMPLE_RATE)?.let { r += "Sample rate" to "$it Hz" }
                int(MediaFormat.KEY_CHANNEL_COUNT)?.let { r += "Channels" to "$it" }
            }
            int(MediaFormat.KEY_BIT_RATE)?.let { r += "Bitrate" to "${it / 1000} kbps" }
            if (t.containsKey(MediaFormat.KEY_LANGUAGE)) r += "Language" to t.getString(MediaFormat.KEY_LANGUAGE)!!
        }
    } finally { runCatching { x.release() } }
}

private fun image(f: File, r: MutableList<Pair<String, String>>) {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    if (o.outWidth > 0) r += "Dimensions" to "${o.outWidth} × ${o.outHeight}"
    runCatching {
        val e = ExifInterface(f.path)
        listOf("Camera make" to ExifInterface.TAG_MAKE, "Camera model" to ExifInterface.TAG_MODEL, "Taken" to ExifInterface.TAG_DATETIME,
            "Exposure" to ExifInterface.TAG_EXPOSURE_TIME, "Aperture f/" to ExifInterface.TAG_F_NUMBER,
            "ISO" to "PhotographicSensitivity", "Focal length" to ExifInterface.TAG_FOCAL_LENGTH)
            .forEach { (l, t) -> e.getAttribute(t)?.let { r += l to it } }
    }
}

@Suppress("DEPRECATION")
private fun apk(ctx: Context, f: File, r: MutableList<Pair<String, String>>): Info {
    val pm = ctx.packageManager
    val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
        PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.GET_SIGNING_CERTIFICATES or
        PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA
    val pi = pm.getPackageArchiveInfo(f.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        ?: return Info(r + ("Package" to "Not a valid APK (or unreadable)"))
    val ai = pi.applicationInfo!!.apply { sourceDir = f.path; publicSourceDir = f.path }
    val rows = ArrayList<Pair<String, String>>()
    fun add(k: String, v: String?) { if (!v.isNullOrBlank()) rows += k to v }
    rows += "App" to ""
    add("Name", pm.getApplicationLabel(ai).toString())
    add("Package", pi.packageName)
    add("Version", "${pi.versionName} (${pi.longVersionCode})")
    add("Min SDK", ai.minSdkVersion.toString())
    add("Target SDK", ai.targetSdkVersion.toString())
    add("Compile SDK", ai.compileSdkVersion.takeIf { it > 0 }?.toString())
    add("Shared user id", pi.sharedUserId)
    add("Install location", when (pi.installLocation) { 0 -> "auto"; 1 -> "internal only"; 2 -> "prefer external"; else -> null })
    val inst = runCatching { pm.getPackageInfo(pi.packageName, 0) }.getOrNull()
    add("On this phone", if (inst == null) "Not installed" else {
        val c = inst.longVersionCode.compareTo(pi.longVersionCode)
        "Installed ${inst.versionName} (${inst.longVersionCode}) — " + when { c == 0 -> "same version"; c < 0 -> "this APK is an update"; else -> "this APK is older (downgrade)" }
    })
    val fl = ai.flags
    add("Flags", listOfNotNull(
        "debuggable".takeIf { fl and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 },
        "test only".takeIf { fl and android.content.pm.ApplicationInfo.FLAG_TEST_ONLY != 0 },
        "allows backup".takeIf { fl and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP != 0 },
        "large heap".takeIf { fl and android.content.pm.ApplicationInfo.FLAG_LARGE_HEAP != 0 },
        "no code".takeIf { fl and android.content.pm.ApplicationInfo.FLAG_HAS_CODE == 0 },
    ).joinToString())
    runCatching {
        ZipFile(f).use { z ->
            val names = z.entries().toList().map { it.name }
            add("CPU types (ABIs)", names.filter { it.startsWith("lib/") }.map { it.split('/')[1] }.distinct().joinToString().ifEmpty { "none (pure Java/Kotlin)" })
            add("DEX files", names.count { it.matches(Regex("classes\\d*\\.dex")) }.toString())
            add("Files in APK", names.size.toString())
        }
    }
    pi.signingInfo?.let { s ->
        rows += "Signature" to ""
        val signers = if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        signers.forEach { add("SHA-256", MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString(":") { b -> "%02X".format(b) }) }
        if (s.hasMultipleSigners()) add("Note", "multiple signers")
    }
    pi.reqFeatures?.takeIf { it.isNotEmpty() }?.let { fs ->
        rows += "Required features" to ""
        fs.forEach { add(it.name ?: "OpenGL ES ${it.glEsVersion}", if (it.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED != 0) "required" else "optional") }
    }
    fun comps(title: String, a: Array<out android.content.pm.ComponentInfo>?) {
        if (a.isNullOrEmpty()) return
        rows += "$title (${a.size})" to ""
        add("", a.joinToString("\n") { it.name.removePrefix(pi.packageName) })
    }
    pi.requestedPermissions?.let { p -> rows += "Permissions (${p.size})" to ""; add("", p.joinToString("\n") { it.removePrefix("android.permission.") }) }
    comps("Activities", pi.activities); comps("Services", pi.services); comps("Receivers", pi.receivers); comps("Providers", pi.providers)
    val icon = runCatching { pm.getApplicationIcon(ai).toBitmap(128, 128) }.getOrNull()
    return Info(rows + ("File" to "") + r, icon)
}
