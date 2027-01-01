package dev.saroj.archiver

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Fallback glyph per file type, for files that have no artwork of their own. */
fun kindIcon(fi: FI): ImageVector = if (fi.isDir) Icons.Default.Folder else when (fi.kind) {
    Kind.Archive, Kind.Bundle -> Icons.Default.FolderZip
    Kind.Apk -> Icons.Default.Android
    Kind.Audio -> Icons.Default.MusicNote
    Kind.Video -> Icons.Default.Movie
    Kind.Image -> Icons.Default.Image
    Kind.Pdf -> Icons.Default.PictureAsPdf
    Kind.Text -> Icons.Default.Description
    Kind.Other -> Icons.AutoMirrored.Filled.InsertDriveFile
}

private const val PX = 128
private val covers = object : LruCache<String, ImageBitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}
// files known to have no artwork, so scrolling back does not re-open them
private val none = object : LinkedHashMap<String, Unit>() {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>) = size > 2000
}
// two at a time: a fling over a folder of APKs must not flood the weak CPU
private val gate = Semaphore(2)

private fun load(ctx: Context, fi: FI): Bitmap? = runCatching {
    when (fi.kind) {
        Kind.Apk -> {
            val pm = ctx.packageManager
            val path = fi.f.path
            val ai = pm.getPackageArchiveInfo(path, 0)?.applicationInfo ?: return@runCatching null
            ai.sourceDir = path
            ai.publicSourceDir = path
            val d = ai.loadIcon(pm)
            Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, PX, PX); d.draw(Canvas(it)) }
        }
        Kind.Audio -> MediaMetadataRetriever().use { r ->
            r.setDataSource(fi.f.path)
            val b = r.embeddedPicture ?: return@use null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            o.inSampleSize = maxOf(1, minOf(o.outWidth, o.outHeight) / PX)
            o.inJustDecodeBounds = false
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
        }
        else -> null
    }
}.getOrNull()

/** The file's own artwork: app icon of an APK, embedded cover of audio. Null while loading or when it has none. */
@Composable
fun rememberCover(fi: FI): ImageBitmap? {
    if (fi.kind != Kind.Apk && fi.kind != Kind.Audio) return null
    val ctx = LocalContext.current.applicationContext
    val key = "${fi.f.path}:${fi.time}"
    var bmp by remember(key) { mutableStateOf(covers.get(key)) }
    LaunchedEffect(key) {
        if (bmp == null && synchronized(none) { key !in none }) {
            val b = gate.withPermit { withContext(Dispatchers.IO) { load(ctx, fi) } }?.asImageBitmap()
            if (b != null) covers.put(key, b).also { bmp = b } else synchronized(none) { none[key] = Unit }
        }
    }
    return bmp
}
