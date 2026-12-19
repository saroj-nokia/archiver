package dev.saroj.archiver

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IOutCreateCallback
import net.sf.sevenzipjbinding.IOutFeatureSetEncryptHeader
import net.sf.sevenzipjbinding.IOutFeatureSetLevel
import net.sf.sevenzipjbinding.IOutFeatureSetSolid
import net.sf.sevenzipjbinding.IOutFeatureSetMultithreading
import net.sf.sevenzipjbinding.IOutItemAllFormats
import net.sf.sevenzipjbinding.ISequentialInStream
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.OutItemFactory
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import net.sf.sevenzipjbinding.impl.RandomAccessFileOutStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.Date

enum class Fmt(val ext: String, val label: String, val format: ArchiveFormat) {
    SevenZ("7z", "7z", ArchiveFormat.SEVEN_ZIP),
    Zip("zip", "ZIP", ArchiveFormat.ZIP),
    Tar("tar", "TAR", ArchiveFormat.TAR),
}

class Item(val file: File, val path: String, val isDir: Boolean)

/** Lists the selected files and folders (recursively) with archive-relative paths. Symlinks are skipped. */
fun collectItems(selected: List<File>): List<Item> {
    val out = ArrayList<Item>()
    for (root in selected) {
        val base = root.toPath().parent
        Files.walkFileTree(root.toPath(), object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                out += Item(dir.toFile(), base.relativize(dir).toString().replace('\\', '/'), true)
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (attrs.isRegularFile) out += Item(file.toFile(), base.relativize(file).toString().replace('\\', '/'), false)
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
        })
    }
    return out
}

/** Writes [items] to [out]. Throws on failure; the caller deletes the partial file. */
fun createArchive(items: List<Item>, out: File, fmt: Fmt, level: Int, password: String?, splitMb: Int = 0) {
    nativeLibs
    val cb = Creator(items, password)
    RandomAccessFile(out, "rw").use { raf ->
        val a = SevenZip.openOutArchive(fmt.format)
        try {
            (a as? IOutFeatureSetLevel)?.setLevel(level)
            (a as? IOutFeatureSetSolid)?.setSolid(true)
            if (Prefs.threads > 0) (a as? IOutFeatureSetMultithreading)?.setThreadCount(Prefs.threads)
            if (password != null) (a as? IOutFeatureSetEncryptHeader)?.setHeaderEncryption(true)
            raf.setLength(0)
            a.createArchive(RandomAccessFileOutStream(raf), items.size, cb)
        } finally {
            cb.closeCurrent()
            a.close()
        }
    }
    cb.failure?.let { throw SevenZipException(it) }
    if (splitMb > 0) splitFile(out, splitMb * 1024L * 1024L)
}

internal class Creator(val items: List<Item>, val pw: String?, val keep: List<Int> = emptyList()) :
    IOutCreateCallback<IOutItemAllFormats>, ICryptoGetTextPassword {
    var failure: String? = null
    private var cur: RandomAccessFileInStream? = null

    fun closeCurrent() { runCatching { cur?.close() }; cur = null }

    override fun getItemInformation(index: Int, factory: OutItemFactory<IOutItemAllFormats>): IOutItemAllFormats {
        if (index < keep.size) return factory.createOutItem(keep[index]) // untouched entry of the old archive
        val it = items[index - keep.size]
        return factory.createOutItem().apply {
            setPropertyPath(it.path)
            setPropertyIsDir(it.isDir)
            setPropertyLastModificationTime(Date(it.file.lastModified()))
            if (!it.isDir) setDataSize(it.file.length())
        }
    }

    override fun getStream(index: Int): ISequentialInStream? {
        closeCurrent()
        if (index < keep.size) return null
        val it = items[index - keep.size]
        if (it.isDir) return null
        return RandomAccessFileInStream(RandomAccessFile(it.file, "r")).also { s -> cur = s }
    }

    override fun setOperationResult(ok: Boolean) {
        closeCurrent()
        if (!ok && failure == null) failure = "Couldn't add a file to the archive"
    }

    override fun setTotal(total: Long) {}
    override fun setCompleted(complete: Long) {}
    override fun cryptoGetTextPassword(): String? = pw
}

@Composable
fun CreateDialog(defaultName: String, onCancel: () -> Unit, onOk: (String, Fmt, Int, String?, Int) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    var fmt by remember { mutableStateOf(Fmt.SevenZ) }
    var level by remember { mutableIntStateOf(Prefs.level) }
    var pw by remember { mutableStateOf("") }
    var split by remember { mutableIntStateOf(0) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Create archive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fmt.entries.forEach { f -> FilterChip(fmt == f, { fmt = f }, label = { Text(f.label) }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "No split", 100 to "100 MB", 700 to "700 MB", 1024 to "1 GB", 4000 to "4 GB").forEach { (m, t) ->
                        FilterChip(split == m, { split = m }, label = { Text(t) })
                    }
                }
                if (fmt != Fmt.Tar) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Maximum").forEach { (l, t) ->
                            FilterChip(level == l, { level = l }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(
                        pw, { pw = it }, label = { Text("Password (optional)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    if (fmt == Fmt.Zip && pw.isNotEmpty()) {
                        Text("ZIP passwords use weak legacy encryption. Choose 7z for strong encryption.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onOk(name.trim(), fmt, level, if (fmt == Fmt.Tar) null else pw.ifEmpty { null }, split) }, enabled = name.isNotBlank()) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}
