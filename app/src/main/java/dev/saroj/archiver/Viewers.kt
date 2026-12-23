package dev.saroj.archiver

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val MAX_TEXT = 1_000_000L

/** Text viewer/editor up to 1 MB. Only strict UTF-8 is editable; anything else opens read-only, so saving can never corrupt a file. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextScreen(f: File, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var orig by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var askDiscard by remember { mutableStateOf(false) }
    var readOnly by remember { mutableStateOf(false) }

    LaunchedEffect(f) {
        withContext(Dispatchers.IO) {
            runCatching {
                require(f.length() <= MAX_TEXT) { "Larger than 1 MB. Use \"Other app\" to open it." }
                val b = f.readBytes()
                // Not clean UTF-8 (e.g. .pb): show what is readable, read-only, so saving can't corrupt the file.
                runCatching {
                    require(b.take(8192).none { it == 0.toByte() })
                    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
                }.getOrElse {
                    readOnly = true
                    String(b, Charsets.UTF_8).map { c -> if (c < ' ' && c != '\n' && c != '\t') '\u00b7' else c }.joinToString("")
                }
            }
        }.fold({ orig = it; text = it }, { error = it.message ?: "Can't read this file" })
    }
    val dirty = orig != null && text != orig
    fun close() { if (dirty) askDiscard = true else onClose() }
    BackHandler { close() }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton({ close() }) { Icon(Icons.Default.Close, "Close") } },
                actions = {
                    if (dirty) TextButton({
                        scope.launch {
                            val t = text
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    val tmp = File(f.parentFile, ".${f.name}.tmp")
                                    tmp.writeText(t)
                                    Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
                                }
                            }.onSuccess { orig = t; snack.showSnackbar("Saved") }
                                .onFailure { snack.showSnackbar(it.message ?: "Couldn't save") }
                        }
                    }) { Text("Save") }
                },
            )
        },
    ) { pad ->
        val err = error
        when {
            err != null -> Text(err, Modifier.padding(pad).padding(24.dp))
            orig == null -> LinearProgressIndicator(Modifier.padding(pad).fillMaxWidth())
            else -> TextField(
                value = text,
                onValueChange = { text = it },
                readOnly = readOnly,
                modifier = Modifier.padding(pad).fillMaxSize(),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
    }
    if (askDiscard) AlertDialog(
        onDismissRequest = { askDiscard = false },
        title = { Text("Discard changes?") },
        confirmButton = { TextButton(onClose) { Text("Discard") } },
        dismissButton = { TextButton({ askDiscard = false }) { Text("Keep editing") } },
    )
}

/** Swipe between the folder's images; pinch to zoom, drag when zoomed. shortcut: no double-tap zoom, GIFs show first frame only. */
@Composable
fun ImageScreen(files: List<File>, start: Int, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val pager = rememberPagerState(start) { files.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { files[it].path }) { ZoomImage(files[it]) }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            Text(files[pager.currentPage].name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ZoomImage(f: File) {
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(f).size(2048).build(),
        contentDescription = f.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().onSizeChanged { box = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val e = awaitPointerEvent()
                        // one finger at 1x is left alone so the pager can swipe
                        if (e.changes.size > 1 || scale > 1f) {
                            scale = (scale * e.calculateZoom()).coerceIn(1f, 6f)
                            val pan = e.calculatePan()
                            val mx = box.width * (scale - 1) / 2
                            val my = box.height * (scale - 1) / 2
                            off = Offset((off.x + pan.x).coerceIn(-mx, mx), (off.y + pan.y).coerceIn(-my, my))
                            e.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                }
            }
            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y },
    )
}

/** Video and audio in a Media3 player; pauses when the app goes to the background. */
@Composable
fun MediaScreen(f: File, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(f))); prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) {
        val lifecycle = (ctx as ComponentActivity).lifecycle
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); player.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { PlayerView(it).apply { this.player = player } }, modifier = Modifier.fillMaxSize())
        IconButton(onClose, Modifier.statusBarsPadding()) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
    }
}
