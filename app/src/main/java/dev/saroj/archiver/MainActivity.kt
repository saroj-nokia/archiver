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
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.ensureActive
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ChevronRight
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
    val haze = rememberHazeState()
    val crossBlur = crossWindowBlur() // dialogs get the system blur; the sheet and drawer still use the page blur
    var modeRaw by remember { mutableIntStateOf(0) } // glass bar: 0 browse, 1 recent, 2 archives
    val mode = if (Prefs.glassUi) modeRaw else 0
    var scanned by remember { mutableStateOf(emptyList<FI>()) }
    var scanning by remember { mutableStateOf(false) }
    val q = query.orEmpty()
    val scanShown = remember(scanned, q) { if (q.isEmpty()) scanned else scanned.filter { it.name.contains(q, ignoreCase = true) } }
    val shown = if (mode == 0) infos else scanShown
    val files = remember(shown) { shown.map { it.f } }

    LaunchedEffect(sort, desc, grid, hidden) { Prefs.saveBrowse(sort, desc, grid, hidden) }

    LaunchedEffect(mode, vroot, hidden, tick) { // Recent / Archives: one scan, only while that tab is open
        if (mode == 0) return@LaunchedEffect
        scanned = emptyList()
        scanning = true
        try {
            scanned = withContext(Dispatchers.IO) { vroot.newestFiles(mode == 2, hidden, alive = { ensureActive() }) }
        } finally { scanning = false }
    }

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

    BackHandler(enabled = viewer == null && (drawer.isOpen || sel.isNotEmpty() || query != null || mode != 0 || dir != vroot)) {
        when {
            drawer.isOpen -> scope.launch { drawer.close() }
            sel.isNotEmpty() -> sel = emptySet()
            query != null -> query = null
            mode != 0 -> modeRaw = 0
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
            ModalDrawerSheet(
                drawerContainerColor = if (Prefs.glassUi) gSheet() else DrawerDefaults.modalContainerColor,
                drawerShape = if (Prefs.glassUi) RoundedCornerShape(topEnd = 34.dp, bottomEnd = 34.dp) else DrawerDefaults.shape,
                modifier = if (Prefs.glassUi) Modifier.border(1.dp, gEdge(), RoundedCornerShape(topEnd = 34.dp, bottomEnd = 34.dp)) else Modifier,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DrawerHeading("Storage")
                    vols.forEach { (name, f) ->
                        NavigationDrawerItem(
 colors = glassNav(),
                            label = { Text(name) },
                            icon = { Icon(if (f == root) Icons.Default.PhoneAndroid else Icons.Default.SdCard, null) },
                            selected = f == vroot && dir == vroot,
                            onClick = { dir = f; query = null; sel = emptySet(); scope.launch { drawer.close() } },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    DrawerHeading("Favorites")
                    Prefs.favorites.forEach { path ->
                        NavigationDrawerItem(
 colors = glassNav(),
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
 colors = glassNav(),
                        label = { Text("Add this folder") },
                        icon = { Icon(Icons.Default.Star, null) },
                        selected = false,
                        onClick = { Prefs.putFavorites(Prefs.favorites + dir.path) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    NavigationDrawerItem(
 colors = glassNav(),
                        label = { Text("Android/data, root, Shizuku") },
                        icon = { Icon(Icons.Default.Folder, null) },
                        selected = false,
                        onClick = { viewer = View.Priv; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    if (!Prefs.glassUi) NavigationDrawerItem(
 colors = glassNav(),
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
    val sortMenu: @Composable () -> Unit = {
        if (Prefs.glassUi) {
            DropdownMenuItem(
                text = { Text(if (grid) "List view" else "Grid view") },
                onClick = { grid = !grid; menu = false },
            )
            DropdownMenuItem(text = { Text("New tab") }, onClick = { newTab(); menu = false })
        }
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
            if (Prefs.glassUi) GlassFab(Icons.Default.Add, "New folder") { dlg = Dlg.NewFolder }
            else FloatingActionButton({ dlg = Dlg.NewFolder }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
        }
    }
    Scaffold(
        modifier = if (Prefs.glassUi && ((dlg != null && !crossBlur) || dlg is Dlg.Options || drawer.targetValue == DrawerValue.Open)) Modifier.blur(16.dp) else Modifier, // static while a dialog is open, so drawn once
        snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = if (Prefs.glassUi) 80.dp else 0.dp)) },
        topBar = {
            if (!Prefs.glassUi) TopAppBar(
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
                        if (query == null) IconButton({ query = "" }) { Icon(Icons.Default.Search, "Search") }
                        IconButton({ grid = !grid }) {
                            if (grid) Icon(Icons.AutoMirrored.Filled.ViewList, "List view") else Icon(Icons.Default.GridView, "Grid view")
                        }
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            sortMenu()
                        }
                    }
                },
            )
        },
        floatingActionButton = { if (!Prefs.glassUi) fab() },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
        val listState = rememberLazyListState()
        val gridState = rememberLazyGridState()
        Column(Modifier.fillMaxSize()) {
            if (Prefs.glassUi) {
                val title = when {
                    sel.isNotEmpty() -> "${sel.size} selected"
                    mode == 1 -> "Recent"
                    mode == 2 -> "Archives"
                    dir == vroot -> vname
                    else -> dir.name
                }
                GlassHeader(vname, title, collapse = {
                    val i = if (grid) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
                    val o = if (grid) gridState.firstVisibleItemScrollOffset else listState.firstVisibleItemScrollOffset
                    if (i > 0) 1f else (o / 160f).coerceIn(0f, 1f)
                }) {
                    if (sel.isNotEmpty()) GlassIconButton(Icons.Default.Close, "Clear selection") { sel = emptySet() }
                    else if (query == null) GlassIconButton(Icons.Default.Search, "Search") { query = "" }
                    Box {
                        GlassIconButton(Icons.Default.MoreVert, "More") { if (sel.isNotEmpty()) dlg = Dlg.Options(sel.toList()) else menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) { sortMenu() }
                    }
                }
                val pill = RoundedCornerShape(50)
                if (query != null) TextField(
                    value = q, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text(if (mode == 0) "Search this folder" else "Search") },
                    shape = pill,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp).glass(pill),
                ) else if (mode == 0) {
                    val rel = dir.path.removePrefix(vroot.path).split('/').filter { it.isNotEmpty() }
                    val parts = if (rel.size > 2) listOf("\u2026") + rel.takeLast(2) else rel
                    Row(
                        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp).clip(pill).background(MaterialTheme.colorScheme.surface.copy(0.45f), pill).glass(pill)
                            .clickable { if (dir != vroot) dir = dir.parentFile ?: vroot else scope.launch { drawer.open() } }.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(vname, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (parts.isEmpty()) MaterialTheme.colorScheme.onSurface else gSub(), maxLines = 1)
                        parts.forEachIndexed { i, part ->
                            Icon(Icons.Default.ChevronRight, null, Modifier.size(14.dp), tint = gSub())
                            Text(part, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (i == parts.lastIndex) MaterialTheme.colorScheme.onSurface else gSub(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (!Prefs.glassUi || tabs.size > 1) Row(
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
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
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
            val panel = if (g) Modifier.weight(1f).padding(horizontal = 16.dp).glass(shape).clip(shape) else Modifier
            val tail = if (g) 108.dp else 0.dp // room for the floating bar
            Box(panel) {
            if (grid) {
                LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.hazeSource(haze), gridState, contentPadding = PaddingValues(8.dp, 8.dp, 8.dp, 8.dp + tail)) {
                    items(shown, key = { it.f.path }) { fi -> Entry(fi, fi.f in sel, true, { onOpen(fi.f) }, { if (sel.isEmpty()) dlg = Dlg.Options(listOf(fi.f)) else toggle(fi.f) }) }
                }
            } else {
                LazyColumn(Modifier.hazeSource(haze), listState, contentPadding = PaddingValues(bottom = tail)) {
                    itemsIndexed(shown, key = { _, x -> x.f.path }) { i, fi ->
                        val open = { onOpen(fi.f) }
                        val pick = { if (sel.isEmpty()) dlg = Dlg.Options(listOf(fi.f)) else toggle(fi.f) }
                        if (g) Column {
                            GlassRow(fi, fi.f in sel, open, pick)
                            if (i < shown.lastIndex) GlassDivider(70.dp)
                        } else Entry(fi, fi.f in sel, false, open, pick)
                    }
                }
            }
            if (shown.isEmpty() && !busy && !scanning) {
                Text("Nothing here", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center)
            }
            }
        }
        if (Prefs.glassUi) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassTabBar(
                listOf(Icons.Default.Folder to "Browse", Icons.Default.History to "Recent", Icons.Default.FolderZip to "Archives", Icons.Default.Tune to "Settings"),
                mode,
                {
                    sel = emptySet(); query = null
                    when (it) {
                        0 -> if (modeRaw == 0) dir = vroot else modeRaw = 0
                        3 -> viewer = View.Config
                        else -> modeRaw = it
                    }
                },
                Modifier.weight(1f), haze,
            )
            if (mode == 0) fab()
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
            val opts = mutableListOf<Triple<ImageVector, String, () -> Unit>>()
            fun opt(i: ImageVector, t: String, act: () -> Unit) { opts += Triple(i, t, act) }
            if (one != null) {
                opt(Icons.Default.FolderOpen, "Open") { if (one.isDirectory) { dir = one; query = null; modeRaw = 0 } else openFile(one) }
                opt(Icons.Default.Info, "Info") { dlg = Dlg.Info(one) }
                if (one.kind() == Kind.Apk) {
                    opt(Icons.Default.InstallMobile, "Install") { dlg = Dlg.Install(one) }
                    opt(Icons.Default.FolderZip, "As archive") { viewer = View.Archive(one) }
                }
                if (one.kind() == Kind.Archive || one.kind() == Kind.Bundle) opt(Icons.Default.Unarchive, "Extract\u2026") { dlg = Dlg.Extract(one) }
                if (isPayload) opt(Icons.Default.Memory, "Payload\u2026") { dlg = Dlg.Payload(one) }
            }
            opt(Icons.Default.CheckCircle, if (sel.isEmpty()) "Select" else "Select all") { sel = if (sel.isEmpty()) fs.toSet() else files.toSet() }
            opt(Icons.Default.ContentCopy, "Copy") { clip = fs to false; sel = emptySet() }
            opt(Icons.Default.ContentCut, "Cut") { clip = fs to true; sel = emptySet() }
            if (one != null) opt(Icons.Default.DriveFileRenameOutline, "Rename") { dlg = Dlg.Rename(one) }
            opt(Icons.Default.Archive, "Compress") { dlg = Dlg.Create(fs) }
            if (one != null && one.isDirectory && one.path !in Prefs.favorites) {
                opt(Icons.Default.Star, "Favorite") { Prefs.putFavorites(Prefs.favorites + one.path) }
            }
            opt(Icons.Default.Delete, "Delete") { dlg = Dlg.Delete(fs) }
            ModalBottomSheet(
                onDismissRequest = { dlg = null }, sheetState = optionsSheetState(),
                containerColor = if (Prefs.glassUi) gSheet() else BottomSheetDefaults.ContainerColor, shape = glassShape(BottomSheetDefaults.ExpandedShape),
            ) {
                if (Prefs.glassUi) GlassActions(fs, opts) { dlg = null }
                else Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    Text(
                        one?.name ?: "${fs.size} items", Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    opts.forEach { (_, t, act) -> OptionRow(t) { dlg = null; act() } }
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
                    Row(horizontalArrangement = Arrangement.spacedBy(if (Prefs.glassUi) 10.dp else 0.dp)) {
                        TextButton({ dlg = null }) { Text("Cancel") }
                        TextButton({ dlg = null; viewer = View.Archive(d.f) }) { Text("As archive") }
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
                    visualTransformation = hiddenText(secret),
                    keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
                )
            }
        },
        confirmButton = { TextButton({ onOk(text) }) { Text("OK") } },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
/** The glass version of the options list: what is selected on top, the actions as a grid of tiles, then Cancel. */
@Composable
private fun GlassActions(fs: List<File>, opts: List<Triple<ImageVector, String, () -> Unit>>, close: () -> Unit) {
    val ctx = LocalContext.current
    val one = fs.singleOrNull()
    val names = fs.joinToString(", ") { it.name }
    val total = remember(fs) { fs.sumOf { if (it.isDirectory) 0L else it.length() } }
    val tile = RoundedCornerShape(22.dp)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).background(Brush.verticalGradient(listOf(Color(0xFF8FB4FF), Color(0xFF5B8CF5))), RoundedCornerShape(14.dp)),
                Alignment.Center,
            ) {
                Icon(if (one?.isDirectory == true) Icons.Default.Folder else if (one != null) Icons.Default.Description else Icons.Default.FolderZip, null, Modifier.size(24.dp), tint = Color(0xFF08122B))
            }
            Column(Modifier.weight(1f)) {
                Text(if (one != null) one.name else "${fs.size} selected", fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        one != null -> if (one.isDirectory) "Folder" else Formatter.formatShortFileSize(ctx, total)
                        total > 0 -> "$names  \u00b7  ${Formatter.formatShortFileSize(ctx, total)}"
                        else -> names
                    },
                    fontSize = 13.sp, color = gSub(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        opts.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (icon, label, act) ->
                    Column(
                        Modifier.weight(1f).clip(tile).background(Color.White.copy(0.12f), tile).border(1.dp, gEdge().copy(0.5f), tile)
                            .clickable(role = Role.Button) { close(); act() }.padding(top = 12.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(icon, null, Modifier.size(24.dp))
                        Text(label, Modifier.padding(horizontal = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        val pill = RoundedCornerShape(25.dp)
        Box(
            Modifier.padding(top = 2.dp).fillMaxWidth().height(50.dp).clip(pill).background(Color.White.copy(0.14f), pill).border(1.dp, gEdge().copy(0.5f), pill)
                .clickable(role = Role.Button, onClick = close),
            Alignment.Center,
        ) { Text("Cancel", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/** One row of the glass list: a coloured tile (or thumbnail), name and details, and a check mark when picked. */
@Composable
private fun GlassRow(fi: FI, picked: Boolean, onClick: () -> Unit, onPick: () -> Unit) {
    val ctx = LocalContext.current
    val sub = remember(fi) {
        val date = dateFmt.format(Date(fi.time))
        if (fi.isDir) date else "${Formatter.formatShortFileSize(ctx, fi.size)} \u00b7 $date"
    }
    val tile = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().height(61.dp).background(if (picked) gAccent().copy(0.22f) else Color.Transparent)
            .glassClick(RectangleShape, scaleTo = 1f, onLongClick = onPick, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val cover = rememberCover(fi)
        if (!picked && (fi.kind == Kind.Image || fi.kind == Kind.Video)) {
            AsyncImage(fi.f, null, Modifier.size(40.dp).clip(tile), contentScale = ContentScale.Crop)
        } else if (!picked && cover != null) {
            Image(cover, null, Modifier.size(40.dp).clip(tile), contentScale = ContentScale.Crop)
        } else {
            val ink: Color
            val icon: ImageVector
            val fill: Brush
            when {
                fi.isDir -> { fill = Brush.verticalGradient(listOf(Color(0xFFFFD166), Color(0xFFF4A62A))); ink = Color(0xFF2A1A00); icon = Icons.Default.Folder }
                fi.kind == Kind.Archive || fi.kind == Kind.Bundle -> { fill = Brush.verticalGradient(listOf(Color(0xFF8FB4FF), Color(0xFF5B8CF5))); ink = Color(0xFF08122B); icon = Icons.Default.FolderZip }
                else -> { fill = SolidColor(gTile()); ink = MaterialTheme.colorScheme.onSurface; icon = kindIcon(fi) }
            }
            Box(Modifier.size(40.dp).background(fill, tile), Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = ink) }
        }
        Column(Modifier.weight(1f)) {
            Text(fi.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 13.sp, color = gSub(), maxLines = 1)
        }
        if (picked) Box(Modifier.size(24.dp).background(gAccent(), CircleShape), Alignment.Center) {
            Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = gOnAccent())
        }
    }
}

@Composable
private fun DrawerHeading(text: String) {
    if (Prefs.glassUi) Text(text.uppercase(), Modifier.padding(horizontal = 28.dp, vertical = 16.dp), color = gSub(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
    else Text(text, Modifier.padding(horizontal = 28.dp, vertical = 16.dp), style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun OptionRow(text: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(text, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun Entry(fi: FI, picked: Boolean, grid: Boolean, onClick: () -> Unit, onPick: () -> Unit) {
    val f = fi.f
    val icon = when {
        picked -> Icons.Default.Check
        fi.isDir -> Icons.Default.Folder
        else -> kindIcon(fi)
    }
    val cover = if (picked) null else rememberCover(fi)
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
            } else if (cover != null) Image(cover, null, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
            else Icon(icon, null, Modifier.size(40.dp), tint)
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
                // one 40dp slot for every kind, so the names line up whether the row has a thumbnail or a glyph
                Box(Modifier.size(40.dp), Alignment.Center) {
                if (thumb) {
                    AsyncImage(
                        f, null,
                        Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPick),
                        contentScale = ContentScale.Crop,
                    )
                } else if (cover != null) {
                    Image(cover, null, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPick), contentScale = ContentScale.Crop)
                } else Icon(icon, null, Modifier.size(28.dp).clickable(onClick = onPick), tint)
                }
            },
            supportingContent = {
                Text(sub)
            },
) { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
