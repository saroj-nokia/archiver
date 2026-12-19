package dev.saroj.archiver

import android.content.Intent
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val ctx = LocalContext.current
            val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) { if (granted) Browser() else NeedAccess() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        granted = Environment.isExternalStorageManager()
    }

    @Composable
    private fun NeedAccess() {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Archiver needs access to all files to browse, extract and manage them.", textAlign = TextAlign.Center)
            Button(
                modifier = Modifier.padding(top = 24.dp),
                onClick = {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
                    )
                },
            ) { Text("Allow access") }
        }
    }
}

private sealed interface Dlg {
    data class Rename(val f: File) : Dlg
    data class Delete(val fs: List<File>) : Dlg
    data object NewFolder : Dlg
    data class Extract(val f: File) : Dlg
    data class Password(val f: File, val to: File, val err: String) : Dlg
    data class Install(val f: File) : Dlg
    data class OpenAs(val f: File) : Dlg
    data class Create(val fs: List<File>) : Dlg
}

private sealed interface View {
    data class TextDoc(val f: File) : View
    data class Images(val fs: List<File>, val i: Int) : View
    data class Media(val f: File) : View
    data class Archive(val f: File) : View
}

private val dateFmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Browser() {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var viewer by remember { mutableStateOf<View?>(null) }
    val snack = remember { SnackbarHostState() }
    val root = remember { Environment.getExternalStorageDirectory() }
    var dir by remember { mutableStateOf(root) }
    var sort by remember { mutableStateOf(SortBy.Name) }
    var desc by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf<String?>(null) }
    var sel by remember { mutableStateOf(emptySet<File>()) }
    var clip by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) } // files, isCut
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var files by remember { mutableStateOf(emptyList<File>()) }

    LaunchedEffect(dir, sort, desc, hidden, query, tick) {
        files = withContext(Dispatchers.IO) { dir.sortedChildren(sort, desc, hidden, query.orEmpty()) }
    }

    /** Runs a file operation off the main thread and shows its result (or error) as a message. */
    fun work(op: () -> String) {
        scope.launch {
            busy = true
            val msg = withContext(Dispatchers.IO) { runCatching(op).getOrElse { it.message ?: it.toString() } }
            busy = false; sel = emptySet(); tick++
            snack.showSnackbar(msg)
        }
    }

    fun extract(archive: File, to: File, pw: String?) {
        scope.launch {
            busy = true
            val err = withContext(Dispatchers.IO) { runCatching { extractArchive(archive, to, pw) }.exceptionOrNull() }
            busy = false; tick++
            if (err == null) snack.showSnackbar("Extracted to ${to.name}")
            else dlg = Dlg.Password(archive, to, err.message ?: err.toString())
        }
    }

    fun toggle(f: File) { sel = if (f in sel) sel - f else sel + f }

    LaunchedEffect(Unit) { // previews of files opened from inside archives are temporary
        withContext(Dispatchers.IO) { File(ctx.cacheDir, "preview").takeIf { it.exists() }?.rmTree() }
    }

    fun openFile(f: File) {
        when (f.kind()) {
            Kind.Archive -> viewer = View.Archive(f)
            Kind.Apk, Kind.Bundle -> { viewer = null; dlg = Dlg.Install(f) }
            Kind.Image -> {
                val imgs = if (f.parentFile == dir) files.filter { it.kind() == Kind.Image } else listOf(f)
                viewer = View.Images(imgs, imgs.indexOf(f).coerceAtLeast(0))
            }
            Kind.Video, Kind.Audio -> viewer = View.Media(f)
            Kind.Text -> viewer = View.TextDoc(f)
            Kind.Other -> { viewer = null; dlg = Dlg.OpenAs(f) }
        }
    }

    BackHandler(enabled = viewer == null && (sel.isNotEmpty() || query != null || dir != root)) {
        when {
            sel.isNotEmpty() -> sel = emptySet()
            query != null -> query = null
            else -> dir = dir.parentFile ?: root
        }
    }

    val v = viewer
    if (v != null) {
        when (v) {
            is View.TextDoc -> TextScreen(v.f) { viewer = null }
            is View.Images -> ImageScreen(v.fs, v.i) { viewer = null }
            is View.Media -> MediaScreen(v.f) { viewer = null }
            is View.Archive -> ArchiveScreen(v.f, { viewer = null }) { openFile(it) }
        }
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = {
                    when {
                        sel.isNotEmpty() -> Text("${sel.size} selected")
                        query != null -> TextField(
                            value = query.orEmpty(),
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text("Search this folder") },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                        else -> Text(if (dir == root) "Internal storage" else dir.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    when {
                        sel.isNotEmpty() -> IconButton({ sel = emptySet() }) { Icon(Icons.Default.Close, "Clear selection") }
                        query != null -> IconButton({ query = null }) { Icon(Icons.Default.Close, "Close search") }
                        dir != root -> IconButton({ dir = dir.parentFile ?: root }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Up")
                        }
                    }
                },
                actions = {
                    if (sel.isNotEmpty()) {
                        IconButton({ sel = files.toSet() }) { Icon(Icons.Default.SelectAll, "Select all") }
                        IconButton({ clip = sel.toList() to false; sel = emptySet() }) { Icon(Icons.Default.ContentCopy, "Copy") }
                        IconButton({ clip = sel.toList() to true; sel = emptySet() }) { Icon(Icons.Default.ContentCut, "Cut") }
                        if (sel.size == 1) IconButton({ dlg = Dlg.Rename(sel.first()) }) {
                            Icon(Icons.Default.DriveFileRenameOutline, "Rename")
                        }
                        IconButton({ dlg = Dlg.Create(sel.toList()) }) { Icon(Icons.Default.Archive, "Add to archive") }
                        IconButton({ dlg = Dlg.Delete(sel.toList()) }) { Icon(Icons.Default.Delete, "Delete") }
                    } else {
                        if (query == null) IconButton({ query = "" }) { Icon(Icons.Default.Search, "Search") }
                        IconButton({ grid = !grid }) {
                            if (grid) Icon(Icons.AutoMirrored.Filled.ViewList, "List view") else Icon(Icons.Default.GridView, "Grid view")
                        }
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            SortBy.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text("Sort by ${s.name.lowercase()}") },
                                    trailingIcon = { if (sort == s) Icon(Icons.Default.Check, null) },
                                    onClick = { sort = s; menu = false },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Descending") },
                                trailingIcon = { if (desc) Icon(Icons.Default.Check, null) },
                                onClick = { desc = !desc; menu = false },
                            )
                            DropdownMenuItem(
                                text = { Text("Show hidden files") },
                                trailingIcon = { if (hidden) Icon(Icons.Default.Check, null) },
                                onClick = { hidden = !hidden; menu = false },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            val c = clip
            if (c != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        val target = dir
                        clip = null
                        work {
                            c.first.forEach { f ->
                                require(!target.canonicalPath.startsWith(f.canonicalPath + File.separator)) {
                                    "Can't put ${f.name} inside itself"
                                }
                                if (c.second && f.parentFile == target) return@forEach // moving into the same folder
                                val d = uniqueDest(target, f.name)
                                if (c.second) f.moveTo(d) else f.copyTree(d)
                            }
                            if (c.second) "Moved" else "Copied"
                        }
                    },
                    icon = { Icon(Icons.Default.ContentPaste, null) },
                    text = { Text("Paste") },
                )
            } else {
                FloatingActionButton({ dlg = Dlg.NewFolder }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            val onOpen: (File) -> Unit = { f ->
                when {
                    sel.isNotEmpty() -> toggle(f)
                    f.isDirectory -> { dir = f; query = null }
                    else -> openFile(f)
                }
            }
            if (grid) {
                LazyVerticalGrid(GridCells.Adaptive(96.dp), contentPadding = PaddingValues(8.dp)) {
                    items(files, key = { it.path }) { f -> Entry(f, f in sel, true, { onOpen(f) }, { toggle(f) }) }
                }
            } else {
                LazyColumn {
                    items(files, key = { it.path }) { f -> Entry(f, f in sel, false, { onOpen(f) }, { toggle(f) }) }
                }
            }
            if (files.isEmpty() && !busy) {
                Text("Nothing here", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center)
            }
        }
    }

    when (val d = dlg) {
        null -> {}
        is Dlg.Rename -> InputDialog("Rename", "Name", d.f.name, onCancel = { dlg = null }) { n ->
            dlg = null
            work {
                require(n.isNotBlank() && '/' !in n) { "Invalid name" }
                val to = File(d.f.parentFile, n)
                check(!to.exists()) { "$n already exists" }
                check(d.f.renameTo(to)) { "Couldn't rename ${d.f.name}" }
                "Renamed"
            }
        }
        is Dlg.NewFolder -> InputDialog("New folder", "Name", "", onCancel = { dlg = null }) { n ->
            dlg = null
            val parent = dir
            work {
                require(n.isNotBlank() && '/' !in n) { "Invalid name" }
                val f = File(parent, n)
                check(!f.exists()) { "$n already exists" }
                check(f.mkdir()) { "Couldn't create $n" }
                "Created $n"
            }
        }
        is Dlg.Delete -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Delete ${d.fs.size} item(s)?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton({ dlg = null; work { d.fs.forEach { it.rmTree() }; "Deleted" } }) { Text("Delete") }
            },
            dismissButton = { TextButton({ dlg = null }) { Text("Cancel") } },
        )
        is Dlg.Extract -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.f.name) },
            text = { Text("Extract this archive?") },
            confirmButton = {
                TextButton({
                    dlg = null
                    val name = d.f.name.substringBeforeLast('.').removeSuffix(".tar")
                    extract(d.f, uniqueDest(d.f.parentFile ?: root, name), null)
                }) { Text("Extract to folder") }
            },
            dismissButton = {
                TextButton({ dlg = null; extract(d.f, d.f.parentFile ?: root, null) }) { Text("Extract here") }
            },
        )
        is Dlg.Install -> {
            val info = remember(d.f) {
                if (d.f.kind() == Kind.Apk) {
                    ctx.packageManager.getPackageArchiveInfo(d.f.path, 0)?.let { "${it.packageName} ${it.versionName.orEmpty()}" }
                } else "Split bundle: all matching parts are installed together"
            }
            AlertDialog(
                onDismissRequest = { dlg = null },
                title = { Text("Install ${d.f.name}?") },
                text = { Text(info ?: "Package details unavailable") },
                confirmButton = {
                    TextButton({
                        dlg = null
                        if (!ctx.packageManager.canRequestPackageInstalls()) {
                            ctx.startActivity(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")),
                            )
                            work { "Allow installs for Archiver, then tap the file again" }
                        } else work { installPackage(ctx, d.f); "Confirm on the system install screen" }
                    }) { Text("Install") }
                },
                dismissButton = {
                    if (d.f.kind() == Kind.Bundle) TextButton({ dlg = Dlg.Extract(d.f) }) { Text("Extract") }
                    else TextButton({ dlg = null }) { Text("Cancel") }
                },
            )
        }
        is Dlg.OpenAs -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.f.name) },
            text = { Text("No built-in viewer for this type.") },
            confirmButton = { TextButton({ dlg = null; viewer = View.TextDoc(d.f) }) { Text("As text") } },
            dismissButton = { TextButton({ dlg = null; openWith(ctx, d.f) }) { Text("Other app") } },
        )
        is Dlg.Create -> CreateDialog(
            d.fs.singleOrNull()?.nameWithoutExtension ?: dir.name.takeIf { dir != root } ?: "archive",
            { dlg = null },
        ) { name, fmt, level, pw ->
            dlg = null
            val target = dir
            work {
                require('/' !in name) { "Invalid name" }
                val items = collectItems(d.fs) // before the output exists, so it can't include itself
                val out = uniqueDest(target, if (name.endsWith(".${fmt.ext}", true)) name else "$name.${fmt.ext}")
                try {
                    createArchive(items, out, fmt, level, pw)
                } catch (e: Throwable) {
                    out.delete(); throw e
                }
                "Created ${out.name}"
            }
        }
        is Dlg.Password -> InputDialog(
            title = "Password needed?",
            label = "Password",
            initial = "",
            note = d.err,
            secret = true,
            onCancel = { dlg = null },
        ) { pw -> dlg = null; extract(d.f, d.to, pw) }
    }
}

@Composable
internal fun InputDialog(
    title: String,
    label: String,
    initial: String,
    note: String? = null,
    secret: Boolean = false,
    onCancel: () -> Unit,
    onOk: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column {
                if (note != null) Text(note, Modifier.padding(bottom = 12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(label) },
                    singleLine = true,
                    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
                )
            }
        },
        confirmButton = { TextButton({ onOk(text) }) { Text("OK") } },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Entry(f: File, picked: Boolean, grid: Boolean, onClick: () -> Unit, onPick: () -> Unit) {
    val icon = when {
        picked -> Icons.Default.Check
        f.isDirectory -> Icons.Default.Folder
        f.isArchive() || f.kind() == Kind.Bundle -> Icons.Default.FolderZip
        else -> Icons.Default.Description
    }
    val thumb = !picked && f.kind().let { it == Kind.Image || it == Kind.Video }
    val tint = if (f.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (picked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    if (grid) {
        Column(
            Modifier.padding(4.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                .combinedClickable(onClick = onClick, onLongClick = onPick).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (thumb) {
                AsyncImage(f, null, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
            } else Icon(icon, null, Modifier.size(40.dp), tint)
            Text(
                f.name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    } else {
        val ctx = LocalContext.current
        val date = dateFmt.format(Date(f.lastModified()))
        ListItem(
            modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onPick),
            colors = ListItemDefaults.colors(containerColor = bg),
            leadingContent = {
                if (thumb) {
                    AsyncImage(
                        f, null,
                        Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPick),
                        contentScale = ContentScale.Crop,
                    )
                } else Icon(icon, null, Modifier.size(28.dp).clickable(onClick = onPick), tint)
            },
            headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Text(if (f.isDirectory) date else "${Formatter.formatShortFileSize(ctx, f.length())} · $date")
            },
        )
    }
}
