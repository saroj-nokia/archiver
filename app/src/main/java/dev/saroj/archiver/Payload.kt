package dev.saroj.archiver

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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

    /** Partitions that need the old images (an incremental OTA); empty for a full one. The tool marks them "(size, delta)" in its list. */
    fun deltaPartitions(f: File): Set<String> {
        val p = start(listOf("-l", f.path))
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        return deltaNames(out)
    }

    internal fun deltaNames(listing: String) = Regex("""([\w.-]+) \([^)]*, delta\)""").findAll(listing).map { it.groupValues[1] }.toSet()

    /** The tool's "not supported yet" failure, as a message for the user; null for any other failure. */
    internal fun gapMessage(toolError: String): String? {
        val gap = toolError.substringAfter("are not supported yet: ", "").lineSequence().first().replace("; ", ", ")
        return if (gap.isEmpty()) null else "Can't rebuild these partitions yet, the extractor doesn't support their update method: $gap.\n\nUntick them and extract the rest."
    }

    /**
     * Writes the chosen partition images into [to]. The tool checks every checksum and fails on a bad one.
     * For an incremental OTA, [old] is the folder with the previous version's <name>.img files.
     */
    fun extract(f: File, to: File, parts: List<String>, sizes: Map<String, Long>, old: File? = null) {
        val need = parts.sumOf { sizes[it] ?: 0L }
        val free = generateSequence(to) { it.parentFile }.first { it.exists() }.usableSpace
        if (need > free - (32L shl 20)) throw NotEnoughSpace(need, free)
        val created = !to.exists()
        to.mkdirs()
        val done = HashMap<String, Int>()
        val tail = ArrayDeque<String>()
        try {
            val p = start(buildList {
                add("-m"); add("-o"); add(to.path); add("-p"); add(parts.joinToString(","))
                if (old != null) { add("-old"); add(old.path) }
                add(f.path)
            })
            try {
                p.inputStream.bufferedReader().forEachLine { l ->
                    val pc = l.substringAfterLast(':', "").trim().toIntOrNull()
                    if (pc != null) { done[l.substringBeforeLast(':')] = pc; Progress.pct = done.values.sum() / parts.size }
                    else if (l.isNotBlank()) { tail.addLast(l); if (tail.size > 4) tail.removeFirst() }
                }
            } finally { Progress.pct = -1 }
            if (p.waitFor() != 0) {
                val msg = tail.joinToString("\n")
                // the tool checks this before doing any work, so the other partitions are still fine to extract
                throw IOException(gapMessage(msg) ?: msg.ifEmpty { "Extraction failed" })
            }
        } catch (e: Throwable) {
            if (created) to.rmTree()
            throw e
        }
    }
}

fun hasPayload(f: File) = f.name.equals("payload.bin", true) ||
    (f.extension.equals("zip", true) && runCatching { ZipFile(f).use { it.getEntry("payload.bin") != null } }.getOrDefault(false))

@Composable
fun PayloadDialog(f: File, onClose: () -> Unit, onExtract: (List<String>, Map<String, Long>, File?) -> Unit) {
    val ctx = LocalContext.current
    var parts by remember(f) { mutableStateOf<Result<Map<String, Long>>?>(null) }
    var picked by remember(f) { mutableStateOf(emptySet<String>()) }
    var delta by remember(f) { mutableStateOf(emptySet<String>()) }
    var oldDir by remember(f) { mutableStateOf("") }
    LaunchedEffect(f) {
        parts = withContext(Dispatchers.IO) { runCatching { Payload.partitions(f) } }
        picked = parts?.getOrNull()?.keys.orEmpty()
        withContext(Dispatchers.IO) {
            delta = runCatching { Payload.deltaPartitions(f) }.getOrDefault(emptySet())
            // the newest sibling folder that holds .img files is most likely the previous version's extracted images
            if (delta.isNotEmpty()) oldDir = f.parentFile?.listFiles { d -> d.isDirectory && d.list { _, n -> n.endsWith(".img") }?.isNotEmpty() == true }
                ?.maxByOrNull { it.lastModified() }?.path.orEmpty()
        }
    }
    val map = parts?.getOrNull()
    val missing = remember(delta, picked, oldDir) { picked.filter { it in delta && !File(oldDir, "$it.img").isFile } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Extract payload") },
        text = {
            when {
                parts == null -> Text("Reading partitions…")
                map == null -> Text(parts?.exceptionOrNull()?.message ?: "Can't read this payload")
                else -> LazyColumn {
                    if (delta.isNotEmpty()) item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Incremental update. It is applied on top of the previous version's images, so first extract the previous full OTA and choose that folder here.", style = MaterialTheme.typography.bodyMedium)
                            Text("Many OEM incrementals use update methods the extractor can't rebuild yet (PUFFDIFF, ZUCCHINI, LZ4DIFF), usually on system, product or vendor. Those partitions fail with a message; untick them and the rest still extract.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                oldDir, { oldDir = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Old images folder") },
                                isError = missing.isNotEmpty(),
                                supportingText = { Text(if (oldDir.isBlank()) "Folder with system.img, vendor.img…" else if (missing.isEmpty()) "Old images found" else "Missing: ${missing.joinToString { "$it.img" }}") },
                            )
                        }
                    }
                    items(map.entries.toList()) { (name, size) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = if (name in picked) picked - name else picked + name },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(name in picked, { picked = if (name in picked) picked - name else picked + name }, colors = glassCheck())
                            Text("$name  ·  ${Formatter.formatFileSize(ctx, size)}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onExtract(map!!.keys.filter { it in picked }, map, if (delta.isEmpty()) null else File(oldDir)) }, enabled = map != null && picked.isNotEmpty() && missing.isEmpty()) { Text("Extract") }
        },
        dismissButton = {
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                if (map != null) TextButton({ picked = if (picked.size == map.size) emptySet() else map.keys }) {
                    Text(if (picked.size == map.size) "None" else "All")
                }
                TextButton(onClose) { Text("Cancel") }
            }
        },
    )
}
