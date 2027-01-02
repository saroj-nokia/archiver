package dev.saroj.archiver

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import java.io.File

/** Picture sources for the file list. Own types, so Coil's file handling is left alone (images and videos still pass a plain File). */
class ApkArt(val f: File)
class AudioArt(val f: File)

private const val ART_PX = 160

/** The app's own icon, read straight out of the .apk without installing it. */
@Suppress("DEPRECATION")
private fun apkIcon(ctx: Context, f: File): Bitmap? = try {
    val pm = ctx.packageManager
    val ai = pm.getPackageArchiveInfo(f.path, 0)?.applicationInfo
    if (ai == null) null else {
        // without these the icon resources are looked up in an installed app, not in this file
        ai.sourceDir = f.path
        ai.publicSourceDir = f.path
        val d = ai.loadIcon(pm)
        val bmp = Bitmap.createBitmap(ART_PX, ART_PX, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, ART_PX, ART_PX)
        d.draw(Canvas(bmp))
        bmp
    }
} catch (_: Exception) { null }

/** Embedded cover art of an audio file, decoded at tile size; null when the file has none. */
private fun audioArt(f: File): Bitmap? {
    val m = MediaMetadataRetriever()
    return try {
        m.setDataSource(f.path)
        val b = m.embeddedPicture ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var s = 1
        while (o.outWidth / (s * 2) >= ART_PX && o.outHeight / (s * 2) >= ART_PX) s *= 2
        BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
    } catch (_: Exception) { null } finally { m.release() }
}

private fun fetcherOf(load: () -> Bitmap?) = object : Fetcher {
    override suspend fun fetch(): FetchResult? = load()?.let { ImageFetchResult(it.asImage(), false, DataSource.DISK) }
}

/** Teaches Coil the two extra picture sources; call once before the first screen is drawn. */
fun installArt() {
    SingletonImageLoader.setSafe { ctx ->
        ImageLoader.Builder(ctx).components {
            add(Keyer<ApkArt> { d, _ -> "apk:${d.f.path}:${d.f.lastModified()}" })
            add(Keyer<AudioArt> { d, _ -> "audio:${d.f.path}:${d.f.lastModified()}" })
            add(Fetcher.Factory<ApkArt> { d, _, _ -> fetcherOf { apkIcon(ctx, d.f) } })
            add(Fetcher.Factory<AudioArt> { d, _, _ -> fetcherOf { audioArt(d.f) } })
        }.build()
    }
}

private val FIRMWARE = setOf("img", "bin")

private fun artOf(fi: FI): Any? = when (fi.kind) {
    Kind.Image, Kind.Video -> fi.f
    Kind.Apk -> ApkArt(fi.f)
    Kind.Audio -> AudioArt(fi.f)
    else -> null
}

private fun kindIcon(fi: FI): ImageVector = when {
    fi.isDir -> Icons.Default.Folder
    fi.kind == Kind.Archive || fi.kind == Kind.Bundle -> Icons.Default.FolderZip
    fi.kind == Kind.Apk -> Icons.Default.Android
    fi.kind == Kind.Audio -> Icons.Default.Audiotrack
    fi.kind == Kind.Video -> Icons.Default.Movie
    fi.kind == Kind.Image -> Icons.Default.Image
    fi.kind == Kind.Pdf -> Icons.Default.PictureAsPdf
    fi.kind == Kind.Text -> Icons.Default.Description
    fi.ext.lowercase() in FIRMWARE -> Icons.Default.Memory
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

private fun grad(a: Long, b: Long): Brush = Brush.verticalGradient(listOf(Color(a), Color(b)))

/** Glass look: a soft gradient tile per kind of file (folders and archives keep their yellow and blue). */
@Composable
private fun glassTone(fi: FI): Pair<Brush, Color> = when {
    fi.isDir -> grad(0xFFFFD166, 0xFFF4A62A) to Color(0xFF2A1A00)
    fi.kind == Kind.Archive || fi.kind == Kind.Bundle -> grad(0xFF8FB4FF, 0xFF5B8CF5) to Color(0xFF08122B)
    fi.kind == Kind.Apk -> grad(0xFF7EE0A1, 0xFF34B76A) to Color(0xFF04210F)
    fi.kind == Kind.Audio -> grad(0xFFFF9AC1, 0xFFE5508C) to Color(0xFF330716)
    fi.kind == Kind.Pdf -> grad(0xFFFF9A8F, 0xFFE5483B) to Color(0xFF330A06)
    fi.kind == Kind.Image -> grad(0xFFC3A6FF, 0xFF8D63EE) to Color(0xFF170A38)
    fi.kind == Kind.Video -> grad(0xFF7FE3DC, 0xFF2BAFA6) to Color(0xFF03211F)
    fi.ext.lowercase() in FIRMWARE -> grad(0xFFB7C0D6, 0xFF7D8AA6) to Color(0xFF0E1526)
    else -> SolidColor(gTile()) to MaterialTheme.colorScheme.onSurface
}

/** Normal look: Material tonal containers, so the tiles follow the wallpaper colours. */
@Composable
private fun tonalTone(fi: FI): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when {
        fi.isDir -> primaryContainer to onPrimaryContainer
        fi.kind == Kind.Archive || fi.kind == Kind.Bundle -> secondaryContainer to onSecondaryContainer
        fi.kind == Kind.Pdf -> errorContainer to onErrorContainer
        fi.kind == Kind.Apk || fi.kind == Kind.Audio || fi.kind == Kind.Video || fi.kind == Kind.Image -> tertiaryContainer to onTertiaryContainer
        else -> surfaceContainerHighest to onSurfaceVariant
    }
}

@Composable
private fun KindTile(fi: FI, glass: Boolean) {
    val (fill, ink) = if (glass) glassTone(fi) else tonalTone(fi).let { SolidColor(it.first) to it.second }
    Box(Modifier.fillMaxSize().background(fill), Alignment.Center) {
        Icon(kindIcon(fi), null, Modifier.fillMaxSize(0.55f), tint = ink)
    }
}

/**
 * Leading picture of a file row: the file's own thumbnail, APK icon or cover art once loaded, otherwise a tile for its kind.
 * Picked rows show a check (normal look) or keep the tile (glass look, where the row itself is tinted and ticked).
 */
@Composable
fun RowArt(fi: FI, picked: Boolean, glass: Boolean, size: Dp, modifier: Modifier = Modifier, onPick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(size * 0.3f)
    var box = modifier.size(size).clip(shape)
    if (onPick != null) box = box.clickable(onClick = onPick)
    Box(box, Alignment.Center) {
        if (picked && !glass) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                Icon(Icons.Default.Check, null, Modifier.fillMaxSize(0.55f), tint = MaterialTheme.colorScheme.onPrimary)
            }
        } else if (picked) {
            KindTile(fi, true)
        } else {
            val model = remember(fi.f.path, fi.time) { artOf(fi) }
            var ok by remember(fi.f.path, fi.time) { mutableStateOf(false) }
            var failed by remember(fi.f.path, fi.time) { mutableStateOf(false) }
            if (!ok) KindTile(fi, glass) // shown while loading, and for good if there is no picture
            if (model != null && !failed) {
                AsyncImage(
                    model, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    onSuccess = { ok = true }, onError = { failed = true },
                )
            }
        }
    }
}
