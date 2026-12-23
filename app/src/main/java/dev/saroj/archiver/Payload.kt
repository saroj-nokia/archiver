package dev.saroj.archiver

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** Runs payload-dumper-go (built unmodified in CI, shipped as libpayload.so) to unpack Android OTA payload.bin files. */
object Payload {
    private lateinit var exe: String
    private lateinit var tmp: File

    fun init(ctx: Context) {
        exe = File(ctx.applicationInfo.nativeLibraryDir, "libpayload.so").path
        tmp = ctx.cacheDir
    }

    private fun start(args: List<String>): Process = ProcessBuilder(listOf(exe) + args).redirectErrorStream(true).apply {
        environment().apply { put("TMPDIR", tmp.path); put("HOME", tmp.path) }
    }.start().also { it.outputStream.close() }

    /** Partition name to size in bytes. Works on a raw payload.bin or an OTA zip. */
    fun partitions(f: File): Map<String, Long> {
        val p = start(listOf("-l", "-m", f.path))
        val lines = p.inputStream.bufferedReader().readLines()
        if (p.waitFor() != 0) throw IOException(lines.filter { it.isNotBlank() }.takeLast(3).joinToString("\n").ifEmpty { "Not a valid payload" })
        return lines.mapNotNull { l -> l.substringAfterLast(':', "").toLongOrNull()?.let { l.substringBeforeLast(':') to it * 1024 } }.toMap()
    }

    /**
     * Writes the chosen partition images into [to]. The tool checks every checksum and fails on a bad one.
     * shortcut: incremental (delta) OTAs need the old images (-old); not offered here yet.
     */
    fun extract(f: File, to: File, parts: List<String>, sizes: Map<String, Long>) {
        val need = parts.sumOf { sizes[it] ?: 0L }
        val free = generateSequence(to) { it.parentFile }.first { it.exists() }.usableSpace
        if (need > free - (32L shl 20)) throw NotEnoughSpace(need, free)
        val created = !to.exists()
        to.mkdirs()
        val done = HashMap<String, Int>()
        val tail = ArrayDeque<String>()
        try {
            val p = start(listOf("-m", "-o", to.path, "-p", parts.joinToString(","), f.path))
            try {
                p.inputStream.bufferedReader().forEachLine { l ->
                    val pc = l.substringAfterLast(':', "").trim().toIntOrNull()
                    if (pc != null) { done[l.substringBeforeLast(':')] = pc; Progress.pct = done.values.sum() / parts.size }
                    else if (l.isNotBlank()) { tail.addLast(l); if (tail.size > 4) tail.removeFirst() }
                }
            } finally { Progress.pct = -1 }
            if (p.waitFor() != 0) throw IOException(tail.joinToString("\n").ifEmpty { "Extraction failed" })
        } catch (e: Throwable) {
            if (created) to.rmTree()
            throw e
        }
    }
}

fun hasPayload(f: File) = f.name.equals("payload.bin", true) ||
    (f.extension.equals("zip", true) && runCatching { ZipFile(f).use { it.getEntry("payload.bin") != null } }.getOrDefault(false))

@Composable
fun PayloadDialog(f: File, onClose: () -> Unit, onExtract: (List<String>, Map<String, Long>) -> Unit) {
    val ctx = LocalContext.current
    var parts by remember(f) { mutableStateOf<Result<Map<String, Long>>?>(null) }
    var picked by remember(f) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(f) {
        parts = withContext(Dispatchers.IO) { runCatching { Payload.partitions(f) } }
        picked = parts?.getOrNull()?.keys.orEmpty()
    }
    val map = parts?.getOrNull()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Extract payload") },
        text = {
            when {
                parts == null -> Text("Reading partitions…")
                map == null -> Text(parts?.exceptionOrNull()?.message ?: "Can't read this payload")
                else -> LazyColumn {
                    items(map.entries.toList()) { (name, size) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = if (name in picked) picked - name else picked + name },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(name in picked, { picked = if (name in picked) picked - name else picked + name })
                            Text("$name  ·  ${Formatter.formatFileSize(ctx, size)}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onExtract(map!!.keys.filter { it in picked }, map) }, enabled = map != null && picked.isNotEmpty()) { Text("Extract") }
        },
        dismissButton = {
            Row {
                if (map != null) TextButton({ picked = if (picked.size == map.size) emptySet() else map.keys }) {
                    Text(if (picked.size == map.size) "None" else "All")
                }
                TextButton(onClose) { Text("Cancel") }
            }
        },
    )
}
