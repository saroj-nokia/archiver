package dev.saroj.archiver

import android.Manifest
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings as SettingsIcon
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
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
        Prefs.init(applicationContext)
        SevenZ.init(applicationContext)
        Payload.init(applicationContext)
        // Leftovers from the last run (a downloaded update, previews, staging) are never needed again; clear them once, off the main thread.
        Thread { listOf("update", "preview", "stage").forEach { File(cacheDir, it).rmTree() } }.start()
        if (Build.VERSION.SDK_INT >= 33) registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val ctx = LocalContext.current
            val dark = when (Prefs.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            // The app theme can differ from the system theme, so tell the system which icon colour the bars need.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF), android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)) { dark },
                )
                onDispose {}
            }
            val scheme = when {
                Prefs.dynamic && dark -> dynamicDarkColorScheme(ctx)
                Prefs.dynamic -> dynamicLightColorScheme(ctx)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = scheme) {
                val glass = Prefs.glassUi
                Surface(
                    Modifier.fillMaxSize().then(if (glass) Modifier.glassBackdrop() else Modifier),
                    color = if (glass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) { if (granted) Browser() else NeedAccess() }
                InstallResultDialog()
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
    data class Options(val fs: List<File>) : Dlg
    data class Notice(val title: String, val text: String) : Dlg
    data class Payload(val f: File) : Dlg
    data class Info(val f: File) : Dlg
}

private sealed interface View {
    data class TextDoc(val f: File) : View
    data class Images(val fs: List<File>, val i: Int) : View
    data class Media(val f: File) : View
    data class Pdf(val f: File) : View
    data class Archive(val f: File) : View
    data object Config : View
    data object Priv : View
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
    var sort by remember { mutableStateOf(Prefs.sort) }
    var desc by remember { mutableStateOf(Prefs.desc) }
    var grid by remember { mutableStateOf(Prefs.grid) }
    var hidden by remember { mutableStateOf(Prefs.hidden) }
    var tabs by remember { mutableStateOf(listOf(root)) }
    var active by remember { mutableIntStateOf(0) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val vols = remember(drawer.targetValue) {
        ctx.getSystemService(StorageManager::class.java).storageVolumes
            .filter { it.state == Environment.MEDIA_MOUNTED }
            .mapNotNull { v -> v.directory?.let { (if (v.isPrimary) "Internal storage" else v.getDescription(ctx)) to it } }
    }
    val vroot = vols.map { it.second }.filter { dir.path == it.path || dir.path.startsWith(it.path + "/") }
        .maxByOrNull { it.path.length } ?: root
    val vname = vols.firstOrNull { it.second == vroot }?.first ?: "Storage"
    var query by remember { mutableStateOf<String?>(null) }
    var overlay by remember { mutableStateOf<View?>(null) }
    var sel by remember { mutableStateOf(emptySet<File>()) }
    var clip by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) } // files, isCut
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var infos by remember { mutableStateOf(emptyList<FI>()) }
    val files = remember(infos) { infos.map { it.f } }

    LaunchedEffect(sort, desc, grid, hidden) { Prefs.saveBrowse(sort, desc, grid, hidden) }

    LaunchedEffect(dir, sort, desc, hidden, query, tick) {
        infos = withContext(Dispatchers.IO) { dir.sortedChildren(sort, desc, hidden, query.orEmpty()) }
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
            else if (err is NotEnoughSpace) dlg = Dlg.Notice("Not enough storage", err.message.orEmpty())
            else dlg = Dlg.Password(archive, to, err.message ?: err.toString())
        }
    }

    fun toggle(f: File) { sel = if (f in sel) sel - f else sel + f }

    fun switchTo(i: Int) {
        val l = tabs.toMutableList(); l[active] = dir
        tabs = l; active = i; dir = l[i]; sel = emptySet(); query = null
    }

    fun newTab() {
        val l = tabs.toMutableList(); l[active] = dir; l.add(dir)
        tabs = l; active = l.lastIndex; sel = emptySet()
    }

    fun closeTab(i: Int) {
        val l = tabs.toMutableList(); l[active] = dir; l.removeAt(i)
        val a = if (i < active) active - 1 else minOf(active, l.lastIndex)
        tabs = l; active = a; dir = l[a]; sel = emptySet(); query = null
    }

    LaunchedEffect(Unit) { // previews of files opened from inside archives are temporary
        withContext(Dispatchers.IO) { File(ctx.cacheDir, "preview").takeIf { it.exists() }?.rmTree() }
    }

    fun openFile(f: File) {
        if (f.name.equals("payload.bin", true)) { dlg = Dlg.Payload(f); return }
        when (f.kind()) {
            Kind.Archive -> viewer = View.Archive(f)
            Kind.Apk, Kind.Bundle -> { viewer = null; dlg = Dlg.Install(f) }
            Kind.Image -> {
                val imgs = if (f.parentFile == dir) files.filter { it.kind() == Kind.Image } else listOf(f)
                viewer = View.Images(imgs, imgs.indexOf(f).coerceAtLeast(0))
            }
            Kind.Video, Kind.Audio -> viewer = View.Media(f)
            Kind.Text -> viewer = View.TextDoc(f)
            Kind.Pdf -> viewer = View.Pdf(f)
            Kind.Other -> { viewer = null; dlg = Dlg.OpenAs(f) }
        }
    }

    BackHandler(enabled = viewer == null && (drawer.isOpen || sel.isNotEmpty() || query != null || dir != vroot)) {
        when {
            drawer.isOpen -> scope.launch { drawer.close() }
            sel.isNotEmpty() -> sel = emptySet()
            query != null -> query = null
            else -> dir = dir.parentFile ?: vroot
        }
    }

    /** Files opened from inside an archive: shown on top, so Back returns to the archive, and their temp copy is deleted on close. */
    fun openPreview(f: File) {
        overlay = when (f.kind()) {
            Kind.Image -> View.Images(listOf(f), 0)
            Kind.Video, Kind.Audio -> View.Media(f)
            Kind.Text -> View.TextDoc(f)
            Kind.Pdf -> View.Pdf(f)
            Kind.Archive -> View.Archive(f)
            else -> null
        }
        if (overlay == null) openFile(f)
    }

    fun closeOverlay() {
        val root = File(ctx.cacheDir, "preview")
        val f = when (val o = overlay) {
            is View.TextDoc -> o.f; is View.Images -> o.fs.firstOrNull(); is View.Media -> o.f
            is View.Pdf -> o.f; is View.Archive -> o.f; else -> null
        }
        overlay = null
        if (f != null && f.path.startsWith(root.path + File.separator)) {
            val dir = File(root, f.relativeTo(root).path.substringBefore('/'))
            scope.launch(Dispatchers.IO) { runCatching { dir.rmTree() } }
        }
    }

    val v = viewer
    if (v != null) {
        Box(Modifier.fillMaxSize()) {
        when (v) {
            is View.TextDoc -> TextScreen(v.f) { viewer = null }
            is View.Images -> ImageScreen(v.fs, v.i) { viewer = null }
            is View.Media -> MediaScreen(v.f) { viewer = null }
            is View.Pdf -> PdfScreen(v.f) { viewer = null }
            is View.Archive -> ArchiveScreen(v.f, clip?.first, { viewer = null }) { openPreview(it) }
            is View.Config -> SettingsScreen { viewer = null }
            is View.Priv -> PrivScreen(dir, clip?.first) { viewer = null }
        }
        overlay?.let { o ->
            Surface(Modifier.fillMaxSize()) {
                when (o) {
                    is View.TextDoc -> TextScreen(o.f) { closeOverlay() }
                    is View.Images -> ImageScreen(o.fs, o.i) { closeOverlay() }
                    is View.Media -> MediaScreen(o.f) { closeOverlay() }
                    is View.Pdf -> PdfScreen(o.f) { closeOverlay() }
                    is View.Archive -> ArchiveScreen(o.f, null, { closeOverlay() }) { openPreview(it) }
                    else -> {}
                }
            }
        }
        }
        return
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = glassOr(DrawerDefaults.containerColor)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Storage", Modifier.padding(horizontal = 28.dp, vertical = 16.dp), style = MaterialTheme.typography.titleSmall)
                    vols.forEach { (name, f) ->
                        NavigationDrawerItem(
                            label = { Text(name) },
                            icon = { Icon(if (f == root) Icons.Default.PhoneAndroid else Icons.Default.SdCard, null) },
                            selected = f == vroot && dir == vroot,
                            onClick = { dir = f; query = null; sel = emptySet(); scope.launch { drawer.close() } },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    Text("Favorites", Modifier.padding(horizontal = 28.dp, vertical = 16.dp), style = MaterialTheme.typography.titleSmall)
                    Prefs.favorites.forEach { path ->
                        NavigationDrawerItem(
                            label = { Text(File(path).name.ifEmpty { path }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            icon = { Icon(Icons.Default.Folder, null) },
                            badge = {
                                IconButton({ Prefs.putFavorites(Prefs.favorites - path) }) { Icon(Icons.Default.Close, "Remove favorite") }
                            },
                            selected = false,
                            onClick = {
                                val f = File(path)
                                if (f.isDirectory) { dir = f; query = null; sel = emptySet() } else work { "$path no longer exists" }
                                scope.launch { drawer.close() }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    if (dir.path !in Prefs.favorites) NavigationDrawerItem(
                        label = { Text("Add this folder") },
                        icon = { Icon(Icons.Default.Star, null) },
                        selected = false,
                        onClick = { Prefs.putFavorites(Prefs.favorites + dir.path) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text("Android/data, root, Shizuku") },
                        icon = { Icon(Icons.Default.Folder, null) },
                        selected = false,
                        onClick = { viewer = View.Priv; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text("Settings") },
                        icon = { Icon(Icons.Default.SettingsIcon, null) },
                        selected = false,
                        onClick = { viewer = View.Config; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                    )
                }
            }
        },
    ) {
    val fab: @Composable () -> Unit = {
        val c = clip
        if (c != null) {
            ExtendedFloatingActionButton(
 containerColor = glassFab(), contentColor = glassFabContent(),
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
            FloatingActionButton({ dlg = Dlg.NewFolder }, containerColor = glassFab(), contentColor = glassFabContent()) { Icon(Icons.Default.CreateNewFolder, "New folder") }
        }
    }
    Scaffold(
        modifier = if (Prefs.glassUi && dlg != null) Modifier.blur(16.dp) else Modifier, // static while a dialog is open, so drawn once
        snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = if (Prefs.glassUi) 80.dp else 0.dp)) },
        topBar = {
            TopAppBar(
                title = {
                    when {
                        sel.isNotEmpty() -> Text("${sel.size} selected", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        else -> Text(if (dir == vroot) vname else dir.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    when {
                        sel.isNotEmpty() -> IconButton({ sel = emptySet() }) { Icon(Icons.Default.Close, "Clear selection") }
                        query != null -> IconButton({ query = null }) { Icon(Icons.Default.Close, "Close search") }
                        dir != vroot -> IconButton({ dir = dir.parentFile ?: vroot }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Up")
                        }
                        else -> IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Menu") }
                    }
                },
                actions = {
                    if (sel.isNotEmpty()) {
                        IconButton({ sel = files.toSet() }) { Icon(Icons.Default.SelectAll, "Select all") }
                        IconButton({ dlg = Dlg.Options(sel.toList()) }) { Icon(Icons.Default.MoreVert, "Options") }
                    } else {
                        if (query == null && !Prefs.glassUi) IconButton({ query = "" }) { Icon(Icons.Default.Search, "Search") }
                        IconButton({ grid = !grid }) {
                            if (grid) Icon(Icons.AutoMirrored.Filled.ViewList, "List view") else Icon(Icons.Default.GridView, "Grid view")
                        }
                        if (Prefs.glassUi) IconButton({ viewer = View.Config }) { Icon(Icons.Default.SettingsIcon, "Settings") }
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
        floatingActionButton = { if (!Prefs.glassUi) fab() },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { i, t ->
                    val d = if (i == active) dir else t
                    FilterChip(
                        selected = i == active,
                        onClick = { if (i != active) switchTo(i) },
                        label = { Text(if (d == root) "Internal" else d.name.ifEmpty { "/" }, maxLines = 1) },
                        colors = glassChip(),
                        trailingIcon = if (tabs.size > 1) {
                            { Icon(Icons.Default.Close, "Close tab", Modifier.size(18.dp).clickable { closeTab(i) }) }
                        } else null,
                    )
                }
                IconButton({ newTab() }) { Icon(Icons.Default.Add, "New tab") }
            }
            if (busy) Progress.pct.let { p -> if (p in 0..100) LinearProgressIndicator({ p / 100f }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth()) }
            val onOpen: (File) -> Unit = { f ->
                when {
                    sel.isNotEmpty() -> toggle(f)
                    f.isDirectory -> { dir = f; query = null }
                    else -> openFile(f)
                }
            }
            val g = Prefs.glassUi
            val shape = RoundedCornerShape(28.dp)
            val panel = if (g) Modifier.weight(1f).padding(horizontal = 12.dp).glass(shape).clip(shape) else Modifier
            val tail = if (g) 96.dp else 0.dp // room for the floating bar
            Box(panel) {
            if (grid) {
                LazyVerticalGrid(GridCells.Adaptive(96.dp), contentPadding = PaddingValues(8.dp, 8.dp, 8.dp, 8.dp + tail)) {
                    items(infos, key = { it.f.path }) { fi -> Entry(fi, fi.f in sel, true, { onOpen(fi.f) }, { if (sel.isEmpty()) dlg = Dlg.Options(listOf(fi.f)) else toggle(fi.f) }) }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = tail)) {
                    items(infos, key = { it.f.path }) { fi -> Entry(fi, fi.f in sel, false, { onOpen(fi.f) }, { if (sel.isEmpty()) dlg = Dlg.Options(listOf(fi.f)) else toggle(fi.f) }) }
                }
            }
            if (files.isEmpty() && !busy) {
                Text("Nothing here", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center)
            }
            }
        }
        if (Prefs.glassUi) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassTabBar(
                listOf(Icons.Default.Folder to "Browse", Icons.Default.SdCard to "Places", Icons.Default.Search to "Search"),
                if (query != null) 2 else 0,
                { when (it) {
                    0 -> { dir = vroot; query = null; sel = emptySet() }
                    1 -> scope.launch { drawer.open() }
                    else -> query = ""
                } },
                Modifier.weight(1f),
            )
            fab()
        }
        }
    }
    }

    when (val d = dlg) {
        null -> {}
        is Dlg.Payload -> PayloadDialog(d.f, { dlg = null }) { parts, sizes, old ->
            dlg = null
            val out = uniqueDest(d.f.parentFile ?: root, (if (d.f.extension == "bin") "payload" else d.f.stem()) + " images")
            work { Payload.extract(d.f, out, parts, sizes, old); "Extracted ${parts.size} partition(s) to ${out.name}" }
        }
        is Dlg.Notice -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.title) },
            text = { Text(d.text) },
            confirmButton = { TextButton({ dlg = null }) { Text("OK") } },
        )
        is Dlg.Info -> InfoDialog(d.f) { dlg = null }
        is Dlg.Options -> {
            val fs = d.fs
            val one = fs.singleOrNull()
            val isPayload = remember(one) { one != null && hasPayload(one) }
            val R: @Composable (String, () -> Unit) -> Unit = { t, act -> OptionRow(t) { dlg = null; act() } }
            ModalBottomSheet(
                onDismissRequest = { dlg = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = glassOr(BottomSheetDefaults.ContainerColor), shape = glassShape(BottomSheetDefaults.ExpandedShape),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    Text(
                        one?.name ?: "${fs.size} items", Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (one != null) {
                        R("Open") { if (one.isDirectory) { dir = one; query = null } else openFile(one) }
                        R("Info") { dlg = Dlg.Info(one) }
                        if (one.kind() == Kind.Apk) {
                            R("Install") { dlg = Dlg.Install(one) }
                            R("Open as archive") { viewer = View.Archive(one) }
                        }
                        if (one.kind() == Kind.Archive || one.kind() == Kind.Bundle) R("Extract…") { dlg = Dlg.Extract(one) }
                        if (isPayload) R("Extract payload partitions…") { dlg = Dlg.Payload(one) }
                    }
                    R(if (sel.isEmpty()) "Select" else "Select all") { sel = if (sel.isEmpty()) fs.toSet() else files.toSet() }
                    R("Copy") { clip = fs to false; sel = emptySet() }
                    R("Cut") { clip = fs to true; sel = emptySet() }
                    if (one != null) R("Rename") { dlg = Dlg.Rename(one) }
                    R("Add to archive") { dlg = Dlg.Create(fs) }
                    if (one != null && one.isDirectory && one.path !in Prefs.favorites) {
                        R("Add to favorites") { Prefs.putFavorites(Prefs.favorites + one.path) }
                    }
                    R("Delete") { dlg = Dlg.Delete(fs) }
                }
            }
        }
        is Dlg.Rename -> InputDialog("Rename", "Name", d.f.name, onCancel = { dlg = null }) { n ->
            dlg = null
            work {
                require(n.isNotBlank() && '/' !in n && n != "." && n != "..") { "Invalid name" }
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
                require(n.isNotBlank() && '/' !in n && n != "." && n != "..") { "Invalid name" }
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
                    extract(d.f, uniqueDest(d.f.parentFile ?: root, d.f.stem()), null)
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
                    Row {
                        TextButton({ dlg = null }) { Text("Cancel") }
                        TextButton({ dlg = null; viewer = View.Archive(d.f) }) { Text("Open as archive") }
                    }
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
            d.fs.size == 1 && d.fs[0].isFile,
            { dlg = null },
        ) { name, fmt, level, pw, split, opts ->
            dlg = null
            val target = dir
            work {
                require('/' !in name) { "Invalid name" }
                val out = uniqueDest(target, if (name.endsWith(".${fmt.ext}", true)) name else "$name.${fmt.ext}")
                try {
                    createArchive(d.fs, out, fmt, level, pw, split, opts)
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
private fun OptionRow(text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun Entry(fi: FI, picked: Boolean, grid: Boolean, onClick: () -> Unit, onPick: () -> Unit) {
    val f = fi.f
    val icon = when {
        picked -> Icons.Default.Check
        fi.isDir -> Icons.Default.Folder
        fi.kind == Kind.Archive || fi.kind == Kind.Bundle -> Icons.Default.FolderZip
        else -> Icons.Default.Description
    }
    val thumb = !picked && (fi.kind == Kind.Image || fi.kind == Kind.Video)
    val tint = if (fi.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
        // built once per row, not on every redraw (selecting a file redraws all visible rows)
        val sub = remember(fi) {
            val date = dateFmt.format(Date(fi.time))
            if (fi.isDir) date else "${Formatter.formatShortFileSize(ctx, fi.size)} \u00b7 $date"
        }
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
                Text(sub)
            },
        )
    }
}
