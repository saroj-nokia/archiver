package dev.saroj.archiver

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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

    /**
     * Renders only the part of page [i] that is on screen, at the real zoom [s], so zoomed text stays sharp.
     * [w] is the page's on-screen width at 1x; [l],[t],[cw],[ch] is the wanted rectangle inside the page at 1x. Size is bounded by the screen.
     */
    suspend fun clip(i: Int, w: Float, s: Float, l: Float, t: Float, cw: Float, ch: Float): Bitmap? = mutex.withLock {
        if (closed) return@withLock null
        withContext(Dispatchers.IO) {
            r.openPage(i).use { p ->
                val b = Bitmap.createBitmap((cw * s).roundToInt().coerceAtLeast(1), (ch * s).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                b.eraseColor(AColor.WHITE)
                val k = w * s / p.width
                p.render(b, null, Matrix().apply { setScale(k, k); postTranslate(-l * s, -t * s) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                b
            }
        }
    }

    /** Waits for a running render to finish, then closes. */
    fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock { closed = true; cache.evictAll(); runCatching { r.close() }; runCatching { pfd.close() } }
        }
    }
}

/** Sharp, zoom-resolution copy of the visible part of a page: (left, top, width, height) in the page's 1x pixels. */
private class HiRes(val bmp: Bitmap, val l: Float, val t: Float, val w: Float, val h: Float)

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
                    val dens = LocalDensity.current
                    val widthPx = with(dens) { maxWidth.toPx() }
                    val heightPx = with(dens) { maxHeight.toPx() }
                    val renderW = (widthPx * 1.5f).toInt() // base quality; zoomed views get a sharper overlay below
                    var hi by remember(doc) { mutableStateOf<Map<Int, HiRes>>(emptyMap()) }
                    val decay = rememberSplineBasedDecay<Float>()
                    var fling by remember { mutableStateOf<Job?>(null) }

                    // Once the view stops moving, redraw what's visible at the real zoom level.
                    LaunchedEffect(doc, widthPx, heightPx) {
                        snapshotFlow { Triple(scale, offX, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset) }.collectLatest { (s, ox, _) ->
                            delay(150)
                            if (s < 1.2f) { hi = emptyMap(); return@collectLatest }
                            val x0 = (-ox - widthPx / 2) / s + widthPx / 2
                            val x1 = (widthPx - ox - widthPx / 2) / s + widthPx / 2
                            val out = HashMap<Int, HiRes>()
                            for (it in list.layoutInfo.visibleItemsInfo) {
                                val cl = max(0f, x0); val cr = min(widthPx, x1)
                                val ct = max(0f, it.offset.toFloat()); val cb = min(heightPx / s, (it.offset + it.size).toFloat())
                                if (cr - cl < 2f || cb - ct < 2f) continue
                                val b = doc.clip(it.index, widthPx, s, cl, ct - it.offset, cr - cl, cb - ct) ?: continue
                                out[it.index] = HiRes(b, cl, ct - it.offset, cr - cl, cb - ct)
                            }
                            hi = out
                        }
                    }

                    LazyColumn(
                        state = list,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; offX = 0f }) }
                            .pointerInput(Unit) {
                                // Runs before the list's own scrolling: handles pinch always, and drag+fling only while zoomed.
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    fling?.cancel()
                                    val vt = VelocityTracker()
                                    var multi = false
                                    do {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        if (ev.changes.count { it.pressed } > 1) multi = true
                                        if (multi || scale > 1f) {
                                            val zoom = ev.calculateZoom(); val pan = ev.calculatePan(); val c = ev.calculateCentroid()
                                            if (zoom != 1f || pan != Offset.Zero) {
                                                val s0 = scale
                                                val s1 = (s0 * zoom).coerceIn(1f, 5f)
                                                val half = widthPx / 2
                                                offX = (c.x - half - (c.x - offX - half) * s1 / s0 + pan.x).coerceIn(-(s1 - 1f) * half, (s1 - 1f) * half)
                                                scale = s1
                                                list.dispatchRawDelta(c.y / s0 - c.y / s1 - pan.y / s1)
                                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                            ev.changes.firstOrNull { it.pressed }?.let { vt.addPosition(it.uptimeMillis, it.position) }
                                        }
                                    } while (ev.changes.any { it.pressed })
                                    if (!multi && scale > 1f) {
                                        val v = -vt.calculateVelocity().y / scale
                                        fling = scope.launch {
                                            list.scroll {
                                                var last = 0f
                                                AnimationState(0f, v).animateDecay(decay) {
                                                    val d = value - last; last = value
                                                    if (abs(scrollBy(d) - d) > 0.5f) cancelAnimation() // hit the end
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offX; transformOrigin = TransformOrigin(0.5f, 0f) },
                    ) {
                        items(doc.pages) { i ->
                            val bmp by produceState<Bitmap?>(null, i, renderW) { value = runCatching { doc.page(i, renderW) }.getOrNull() }
                            val cf = if (night) INVERT else null
                            bmp?.let { b ->
                                Box(Modifier.fillMaxWidth()) {
                                    Image(
                                        remember(b) { b.asImageBitmap() }, "Page ${i + 1}",
                                        Modifier.fillMaxWidth().aspectRatio(b.width / b.height.toFloat()), colorFilter = cf,
                                    )
                                    hi[i]?.let { h ->
                                        Image(
                                            remember(h) { h.bmp.asImageBitmap() }, null,
                                            Modifier.offset { IntOffset(h.l.roundToInt(), h.t.roundToInt()) }
                                                .size(with(dens) { h.w.toDp() }, with(dens) { h.h.toDp() }),
                                            contentScale = ContentScale.FillBounds, colorFilter = cf,
                                        )
                                    }
                                }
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
