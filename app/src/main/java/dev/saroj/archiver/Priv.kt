package dev.saroj.archiver

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.system.exitProcess

/** Runs inside Shizuku's process with shell privileges. */
class ExecService : IExec.Stub() {
    override fun destroy() { exitProcess(0) }

    override fun run(cmd: String): String {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().take(900_000) // stay under the Binder limit
        return "${p.waitFor()}\n$out"
    }
}

class ShellResult(val code: Int, val out: String)

interface Shell { fun run(cmd: String): ShellResult }

object RootShell : Shell {
    override fun run(cmd: String): ShellResult {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        return ShellResult(p.waitFor(), out)
    }
}

class ShizukuShell(private val svc: IExec) : Shell {
    override fun run(cmd: String): ShellResult {
        val r = svc.run(cmd)
        return ShellResult(r.substringBefore('\n').toIntOrNull() ?: -1, r.substringAfter('\n', ""))
    }
}

private var shizukuBinding: Pair<Shizuku.UserServiceArgs, ServiceConnection>? = null

/** Releases the Shizuku service process; without this every visit to the screen would leave one more binding behind. */
fun disconnectShizuku() {
    shizukuBinding?.let { (a, c) -> runCatching { Shizuku.unbindUserService(a, c, true) } }
    shizukuBinding = null
}

private suspend fun connectShizuku(): Shell = withTimeout(10_000) {
    disconnectShizuku()
    suspendCancellableCoroutine { cont ->
        val args = Shizuku.UserServiceArgs(ComponentName("dev.saroj.archiver", ExecService::class.java.name))
            .daemon(false).processNameSuffix("exec").version(1)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                if (cont.isActive) cont.resumeWith(Result.success(ShizukuShell(IExec.Stub.asInterface(binder))))
            }

            override fun onServiceDisconnected(name: ComponentName) {}
        }
        shizukuBinding = args to conn
        cont.invokeOnCancellation { disconnectShizuku() }
        Shizuku.bindUserService(args, conn)
    }
}

/** Single-quotes a value for sh, so file names can never be run as commands. */
private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
private fun join(dir: String, name: String) = if (dir == "/") "/$name" else "$dir/$name"

private class PNode(val name: String, val isDir: Boolean, val size: Long)

private val LS = Regex("""^([-dlbcps])[rwxsStT-]{9}\S*\s+\d+\s+\S+\s+\S+\s+(\d+)(?:,\s*\d+)?\s+\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}\s+(.*)$""")

private fun parseLs(out: String): List<PNode> = out.lineSequence().mapNotNull { l ->
    LS.matchEntire(l)?.let { m ->
        val type = m.groupValues[1]
        PNode(m.groupValues[3].substringBefore(" -> "), type == "d" || type == "l", m.groupValues[2].toLongOrNull() ?: 0L)
    }?.takeIf { '/' !in it.name && it.name != "." && it.name != ".." } // a hostile file name must not smuggle in a path
}.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() })).toList()

/** Refuses paths whose deletion could wreck the phone (top-level system folders, whole storage). */
private fun protectedPath(raw: String): Boolean {
    val p = java.nio.file.Paths.get(raw).normalize().toString().replaceFirst(Regex("^/sdcard(?=/|$)"), "/storage/emulated/0")
    val segs = p.split('/').filter { it.isNotEmpty() }
    val internal = "/storage/emulated/0"
    // Shared storage: its top folders and Android/data, Android/obb themselves stay; single app folders below them can go.
    return if (p == internal || p.startsWith("$internal/")) segs.size - 3 < 3 else segs.size < 3
}

private fun Shell.ok(cmd: String): String {
    val r = run(cmd)
    check(r.code == 0) { r.out.trim().take(300).ifEmpty { "Command failed (${r.code})" } }
    return r.out
}

private val PRESETS = listOf(
    "Android/data" to "/sdcard/Android/data",
    "Android/obb" to "/sdcard/Android/obb",
    "Whole storage (/sdcard)" to "/sdcard",
    "Root of the phone (/)" to "/",
)

/**
 * Browse and copy files the normal app can't reach (Android/data, Android/obb, system folders) through root or Shizuku.
 * It lists with ls and copies/deletes with shell commands, so nothing here is opened or edited in place.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PrivScreen(dest: File, clip: List<File>?, onClose: () -> Unit) {
    DisposableEffect(Unit) { onDispose { disconnectShizuku() } }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var shell by remember { mutableStateOf<Shell?>(null) }
    var path by remember { mutableStateOf<String?>(null) }
    var nodes by remember { mutableStateOf(emptyList<PNode>()) }
    var sel by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var askDelete by remember { mutableStateOf(false) }

    fun up() {
        val p = path
        when {
            sel.isNotEmpty() -> sel = emptySet()
            p == null || shell == null -> onClose()
            p == "/" || p.count { it == '/' } <= 1 -> path = null
            else -> { path = p.substringBeforeLast('/').ifEmpty { "/" }; sel = emptySet() }
        }
    }
    BackHandler { up() }

    LaunchedEffect(shell, path, tick) {
        val s = shell ?: return@LaunchedEffect
        val p = path ?: return@LaunchedEffect
        busy = true
        withContext(Dispatchers.IO) { runCatching { parseLs(s.ok("ls -lA ${q(p)}")) } }
            .onSuccess { nodes = it }
            .onFailure { nodes = emptyList(); snack.showSnackbar(it.message ?: "Can't open $p") }
        busy = false
    }

    fun work(op: Shell.() -> String) {
        val s = shell ?: return
        scope.launch {
            busy = true
            val m = withContext(Dispatchers.IO) { runCatching { s.op() }.getOrElse { it.message ?: it.toString() } }
            busy = false; sel = emptySet(); tick++
            snack.showSnackbar(m)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (sel.isNotEmpty()) "${sel.size} selected" else path?.substringAfterLast('/')?.ifEmpty { "/" } ?: "Root and Shizuku",
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton({ up() }) {
                        Icon(if (sel.isNotEmpty()) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (sel.isNotEmpty() && path != null) {
                        val p = path!!
                        IconButton({
                            val names = sel
                            work { names.forEach { ok("cp -an ${q(join(p, it))} ${q(dest.path + "/")}") }; "Copied to ${dest.name}" }
                        }) { Icon(Icons.Default.ContentCopy, "Copy to the folder I came from") }
                        IconButton({ askDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                },
            )
        },
        floatingActionButton = {
            val p = path
            if (p != null && shell != null) {
                if (!clip.isNullOrEmpty()) ExtendedFloatingActionButton(
                    onClick = { work { clip.forEach { ok("cp -rn ${q(it.path)} ${q(p + "/")}") }; "Pasted ${clip.size} item(s)" } },
                    icon = { Icon(Icons.Default.ContentPaste, null) },
                    text = { Text("Paste ${clip.size} here") },
                ) else FloatingActionButton({
                    work { ok("mkdir ${q(join(p, "New folder"))}"); "Created New folder" }
                }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                shell == null -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "Reach folders Android blocks for normal apps (Android/data, Android/obb, system folders). " +
                            "This needs root, or the Shizuku app running.",
                    )
                    Button({
                        scope.launch {
                            busy = true
                            val r = withContext(Dispatchers.IO) { runCatching { RootShell.run("id") } }
                            busy = false
                            if (r.getOrNull()?.out?.contains("uid=0") == true) shell = RootShell
                            else snack.showSnackbar("Root isn't available or was denied")
                        }
                    }) { Text("Use root") }
                    Button({
                        scope.launch {
                            when {
                                !Shizuku.pingBinder() -> snack.showSnackbar("Shizuku isn't running. Install it and start it first.")
                                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> {
                                    Shizuku.requestPermission(1)
                                    snack.showSnackbar("Allow Archiver in the Shizuku prompt, then tap again")
                                }
                                else -> {
                                    busy = true
                                    runCatching { connectShizuku() }
                                        .onSuccess { shell = it }
                                        .onFailure { snack.showSnackbar("Couldn't connect to Shizuku") }
                                    busy = false
                                }
                            }
                        }
                    }) { Text("Use Shizuku") }
                }
                path == null -> LazyColumn {
                    items(PRESETS) { (label, p) ->
                        ListItem(
                            modifier = Modifier.combinedClickable(onClick = { path = p }),
                            leadingContent = { Icon(Icons.Default.Folder, null) },
                            headlineContent = { Text(label) },
                            supportingContent = { Text(p) },
                        )
                    }
                }
                else -> {
                    val p = path!!
                    LazyColumn {
                        items(nodes, key = { it.name }) { n ->
                            val picked = n.name in sel
                            val toggle = { sel = if (picked) sel - n.name else sel + n.name }
                            ListItem(
                                modifier = Modifier.combinedClickable(
                                    onClick = { if (sel.isNotEmpty()) toggle() else if (n.isDir) { path = join(p, n.name) } else toggle() },
                                    onLongClick = toggle,
                                ),
                                colors = ListItemDefaults.colors(
                                    containerColor = if (picked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                ),
                                leadingContent = {
                                    Icon(if (picked) Icons.Default.Check else if (n.isDir) Icons.Default.Folder else Icons.Default.Description, null)
                                },
                                headlineContent = { Text(n.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                    if (nodes.isEmpty() && !busy) Text("Empty, or not readable", Modifier.fillMaxWidth().padding(32.dp))
                }
            }
        }
    }

    if (askDelete) {
        val p = path.orEmpty()
        val blocked = sel.any { protectedPath(join(p, it)) }
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(if (blocked) "Can't delete this" else "Delete ${sel.size} item(s)?") },
            text = {
                Text(if (blocked) "That path is protected." else "${sel.joinToString { join(p, it) }}\n\nThis can't be undone.")
            },
            confirmButton = {
                if (!blocked) TextButton({
                    askDelete = false
                    val names = sel
                    work {
                        // the check above is on the text of the path; resolve links in the folder part so a link cannot lead past it
                        val real = ok("realpath ${q(p)} || readlink -f ${q(p)}").trim()
                        check(names.none { protectedPath(join(real, it)) }) { "That path is protected." }
                        names.forEach { ok("rm -rf ${q(join(real, it))}") }; "Deleted"
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton({ askDelete = false }) { Text("Cancel") } },
        )
    }
}
