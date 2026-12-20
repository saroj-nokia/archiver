package dev.saroj.archiver

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** One open PDF. PdfRenderer allows a single open page at a time, so every render goes through [mutex]. */
private class PdfDoc(private val r: PdfRenderer, private val pfd: ParcelFileDescriptor) {
    val pages = r.pageCount
    private val mutex = Mutex()
    private var closed = false
    private val cache = object : LruCache<String, Bitmap>(60 shl 20) { // bounded so big PDFs can't exhaust memory
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun page(i: Int, w: Int): Bitmap = mutex.withLock {
        if (closed) throw CancellationException("closed")
        cache.get("$i@$w") ?: withContext(Dispatchers.IO) { r.openPage(i).use { p ->
            val b = Bitmap.createBitmap(w, (w * p.height / p.width.toFloat()).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            b.eraseColor(AColor.WHITE)
            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            cache.put("$i@$w", b); b
        } }
    }

    /** Waits for a running render to finish, then closes. */
    fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock { closed = true; cache.evictAll(); runCatching { r.close() }; runCatching { pfd.close() } }
        }
    }
}

private val INVERT = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f,
)))

/** Scroll through pages, pinch or double-tap to zoom, jump to a page, night mode. shortcut: no text search/selection (PdfRenderer can't), no password PDFs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfScreen(f: File, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val opened by produceState<Result<PdfDoc>?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                try { PdfDoc(PdfRenderer(pfd), pfd) } catch (e: Throwable) { pfd.close(); throw e }
            }
        }
    }
    val doc = opened?.getOrNull()
    DisposableEffect(doc) { onDispose { doc?.close() } } // key and closure both hold the doc itself, not the changing state

    val list = rememberLazyListState()
    var night by remember { mutableStateOf(false) }
    var goto by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (doc == null) f.name else "${list.firstVisibleItemIndex + 1} / ${doc.pages}", Modifier.clickable(enabled = doc != null) { goto = true }) },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton({ night = !night }) { Icon(if (night) Icons.Default.LightMode else Icons.Default.DarkMode, "Night mode") }
                    IconButton({ openWith(ctx, f) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open with another app") }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(if (night) Color(0xFF202020) else Color(0xFFB0B0B0)), contentAlignment = Alignment.Center) {
            val err = opened?.exceptionOrNull()
            when {
                opened == null -> CircularProgressIndicator()
                err != null -> Text("Can't open this PDF (damaged or password-protected).", Modifier.padding(24.dp), color = Color.White)
                doc != null -> BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                    val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                    val renderW = (widthPx * 1.5f).toInt() // sharper when zoomed, still bounded by the cache
                    val tstate = rememberTransformableState { zoom, pan, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        val maxX = (scale - 1f) * widthPx / 2
                        offX = (offX + pan.x).coerceIn(-maxX, maxX)
                        if (scale > 1f) scope.launch { list.scrollBy(-pan.y / scale) }
                    }
                    LazyColumn(
                        state = list,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; offX = 0f }) }
                            .transformable(tstate, canPan = { scale > 1f }, lockRotationOnZoomPan = true)
                            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offX; transformOrigin = TransformOrigin(0.5f, 0f) },
                    ) {
                        items(doc.pages) { i ->
                            val bmp by produceState<Bitmap?>(null, i, renderW) { value = runCatching { doc.page(i, renderW) }.getOrNull() }
                            bmp?.let { b ->
                                Image(
                                    remember(b) { b.asImageBitmap() }, "Page ${i + 1}",
                                    Modifier.fillMaxWidth().aspectRatio(b.width / b.height.toFloat()),
                                    colorFilter = if (night) INVERT else null,
                                )
                            } ?: Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(if (night) Color.Black else Color.White))
                        }
                    }
                }
            }
        }
    }

    if (goto && doc != null) InputDialog("Go to page", "1–${doc.pages}", "", onCancel = { goto = false }) { t ->
        goto = false
        t.trim().toIntOrNull()?.let { p -> scope.launch { list.scrollToItem((p - 1).coerceIn(0, doc.pages - 1)) } }
    }
}
