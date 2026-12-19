package dev.saroj.archiver

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.sf.sevenzipjbinding.PropID
import java.io.File
import java.util.Date

class ArcEntry(val index: Int, val path: String, val isDir: Boolean, val size: Long, val time: Date?)

/** Reads the entry list without extracting anything. Throws if the archive needs a password to open. */
fun listArchive(archive: File, password: String?): List<ArcEntry> {
    return withArchive(archive, password) { ia ->
        (0 until ia.numberOfItems).map { i ->
            val p = (ia.getStringProperty(i, PropID.PATH) ?: archive.nameWithoutExtension)
                .replace('\\', '/').trim('/')
            ArcEntry(
                i, p, ia.getProperty(i, PropID.IS_FOLDER) == true,
                (ia.getProperty(i, PropID.SIZE) as? Long) ?: 0L,
                ia.getProperty(i, PropID.LAST_MODIFICATION_TIME) as? Date,
            )
        }
    }
}

private class Node(val name: String, val path: String, val isDir: Boolean, val size: Long, val time: Date?)

/** One virtual folder level; folders that exist only as a prefix of file paths are synthesised. */
private fun children(entries: List<ArcEntry>, cur: String): List<Node> {
    val prefix = if (cur.isEmpty()) "" else "$cur/"
    val map = LinkedHashMap<String, Node>()
    for (e in entries) {
        if (!e.path.startsWith(prefix)) continue
        val rest = e.path.removePrefix(prefix)
        if (rest.isEmpty()) continue
        val slash = rest.indexOf('/')
        if (slash < 0) map[rest] = Node(rest, e.path, e.isDir, e.size, e.time)
        else rest.substring(0, slash).let { n -> map.getOrPut(n) { Node(n, prefix + n, true, 0, null) } }
    }
    return map.values.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() }))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArchiveScreen(archive: File, clip: List<File>?, onClose: () -> Unit, onOpen: (File) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var entries by remember { mutableStateOf<List<ArcEntry>?>(null) }
    var pw by remember { mutableStateOf<String?>(null) }
    var askPw by remember { mutableStateOf<String?>(null) } // error text while the password dialog is up
    var retry by remember { mutableStateOf<(() -> Unit)?>(null) }
    var cur by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var askExtract by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(archive, pw, reload) {
        withContext(Dispatchers.IO) { runCatching { listArchive(archive, pw) } }
            .fold({ entries = it; askPw = null }, { askPw = it.message ?: "Can't open this archive" })
    }

    fun indices(paths: Set<String>): IntArray? = entries?.filter { e ->
        paths.any { e.path == it || e.path.startsWith("$it/") }
    }?.map { it.index }?.sorted()?.toIntArray()

    /** Runs [op]; a failure asks for a password (the usual cause) and offers a retry. */
    fun run(op: () -> String) {
        scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { runCatching(op) }
            busy = false
            r.onSuccess { sel = emptySet(); reload++; snack.showSnackbar(it) }
                .onFailure { askPw = it.message ?: "Failed"; retry = { run(op) } }
        }
    }

    fun extractTo(dest: File) {
        val paths = sel
        run { extractArchive(archive, dest, pw, if (paths.isEmpty()) null else indices(paths)); "Extracted to ${dest.name}" }
    }

    fun openEntry(n: Node) {
        scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = File(ctx.cacheDir, "preview/${System.nanoTime()}")
                    extractArchive(archive, dest, pw, indices(setOf(n.path)))
                    File(dest, n.path)
                }
            }
            busy = false
            r.onSuccess { onOpen(it) }.onFailure { snack.showSnackbar(it.message ?: "Couldn't open ${n.name}") }
        }
    }

    fun up() { if (cur.isEmpty()) onClose() else cur = cur.substringBeforeLast('/', "") }
    BackHandler { if (sel.isNotEmpty()) sel = emptySet() else up() }

    val list = remember(entries, cur) { entries?.let { children(it, cur) }.orEmpty() }
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (sel.isNotEmpty()) "${sel.size} selected" else if (cur.isEmpty()) archive.name else cur.substringAfterLast('/'),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (sel.isNotEmpty()) IconButton({ sel = emptySet() }) { Icon(Icons.Default.Close, "Clear selection") }
                    else IconButton({ up() }) { Icon(if (cur.isEmpty()) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (entries != null) {
                        if (sel.isNotEmpty()) IconButton({ askDelete = true }) { Icon(Icons.Default.Delete, "Delete from archive") }
                        IconButton({ askExtract = true }) { Icon(Icons.Default.Unarchive, "Extract") }
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Test archive") }, onClick = { menu = false; run { testArchive(archive, pw) } })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!clip.isNullOrEmpty() && entries != null) ExtendedFloatingActionButton(
                onClick = {
                    val at = cur
                    run {
                        val items = collectItems(clip).map { Item(it.file, if (at.isEmpty()) it.path else "$at/${it.path}", it.isDir) }
                        updateArchive(archive, pw, emptySet(), items)
                        "Added ${clip.size} item(s)"
                    }
                },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add ${clip.size} here") },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (busy || (entries == null && askPw == null)) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn {
                items(list, key = { it.path }) { n ->
                    val picked = n.path in sel
                    val toggle = { sel = if (picked) sel - n.path else sel + n.path }
                    val icon = when {
                        picked -> Icons.Default.Check
                        n.isDir -> Icons.Default.Folder
                        File(n.name).kind() == Kind.Archive -> Icons.Default.FolderZip
                        else -> Icons.Default.Description
                    }
                    ListItem(
                        modifier = Modifier.combinedClickable(
                            onClick = { if (sel.isNotEmpty()) toggle() else if (n.isDir) cur = n.path else openEntry(n) },
                            onLongClick = toggle,
                        ),
                        colors = ListItemDefaults.colors(
                            containerColor = if (picked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        ),
                        leadingContent = {
                            Icon(icon, null, Modifier.size(28.dp).clickable(onClick = toggle), MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        headlineContent = { Text(n.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (n.isDir) null else {
                            { Text(Formatter.formatShortFileSize(ctx, n.size)) }
                        },
                    )
                }
            }
        }
    }

    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("Delete ${sel.size} item(s) from the archive?") },
        text = { Text("The archive is rewritten without them. This can't be undone.") },
        confirmButton = {
            TextButton({
                askDelete = false
                val gone = indices(sel)?.toSet().orEmpty()
                run { updateArchive(archive, pw, gone, emptyList()); "Deleted from archive" }
            }) { Text("Delete") }
        },
        dismissButton = { TextButton({ askDelete = false }) { Text("Cancel") } },
    )
    if (askExtract) AlertDialog(
        onDismissRequest = { askExtract = false },
        title = { Text(if (sel.isEmpty()) "Extract everything?" else "Extract ${sel.size} item(s)?") },
        confirmButton = {
            TextButton({
                askExtract = false
                extractTo(uniqueDest(archive.parentFile!!, archive.stem()))
            }) { Text("To folder") }
        },
        dismissButton = { TextButton({ askExtract = false; extractTo(archive.parentFile!!) }) { Text("Here") } },
    )
    askPw?.let { err ->
        InputDialog(
            "Password needed?", "Password", "", note = err, secret = true,
            onCancel = { askPw = null; retry = null; if (entries == null) onClose() },
        ) { p ->
            askPw = null; pw = p
            retry?.invoke(); retry = null
        }
    }
}
