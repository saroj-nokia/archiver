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

/** [type] is 7-Zip's -t name. [tar]: pack as .tar first, then compress it (two steps). [single]: compresses exactly one file. */
enum class Fmt(val ext: String, val label: String, val type: String, val tar: Boolean = false, val single: Boolean = false) {
    SevenZ("7z", "7z", "7z"),
    Zip("zip", "ZIP", "zip"),
    Tar("tar", "TAR", "tar"),
    TarGz("tar.gz", "TAR.GZ", "gzip", tar = true),
    TarBz2("tar.bz2", "TAR.BZ2", "bzip2", tar = true),
    TarXz("tar.xz", "TAR.XZ", "xz", tar = true),
    Gz("gz", "GZ", "gzip", single = true),
    Bz2("bz2", "BZ2", "bzip2", single = true),
    Xz("xz", "XZ", "xz", single = true),
    Wim("wim", "WIM", "wim"),
}

/** Advanced options. [method] "" = the format's default; [dictMb] 0 = automatic. */
data class CreateOpts(val method: String = "", val dictMb: Int = 0, val solid: Boolean = true)

@Composable
fun CreateDialog(defaultName: String, singleFile: Boolean, onCancel: () -> Unit, onOk: (String, Fmt, Int, String?, Int, CreateOpts) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    var fmt by remember { mutableStateOf(Fmt.SevenZ) }
    var level by remember { mutableIntStateOf(Prefs.level) }
    var pw by remember { mutableStateOf("") }
    var split by remember { mutableIntStateOf(0) }
    var method by remember(fmt) { mutableStateOf("") }
    var dict by remember { mutableIntStateOf(0) }
    var solid by remember { mutableStateOf(true) }
    val canPw = fmt == Fmt.SevenZ || fmt == Fmt.Zip
    val canSplit = fmt == Fmt.SevenZ || fmt == Fmt.Zip || fmt == Fmt.Tar
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Create archive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fmt.entries.forEach { f ->
                        FilterChip(fmt == f, { fmt = f }, enabled = !f.single || singleFile, label = { Text(f.label) })
                    }
                }
                if (fmt.single || !singleFile && Fmt.entries.any { it.single }) {
                    if (!singleFile) Text("GZ, BZ2 and XZ hold one file; pick TAR.GZ/TAR.BZ2/TAR.XZ for several or for folders.", style = MaterialTheme.typography.bodySmall)
                }
                if (canSplit) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "No split", 100 to "100 MB", 700 to "700 MB", 1024 to "1 GB", 4000 to "4 GB").forEach { (m, t) ->
                        FilterChip(split == m, { split = m }, label = { Text(t) })
                    }
                }
                if (fmt != Fmt.Tar && fmt != Fmt.Wim) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Maximum").forEach { (l, t) ->
                            FilterChip(level == l, { level = l }, label = { Text(t) })
                        }
                    }
                }
                val methods = when (fmt) {
                    Fmt.SevenZ -> listOf("" to "LZMA2", "LZMA" to "LZMA", "PPMd" to "PPMd", "BZip2" to "BZip2")
                    Fmt.Zip -> listOf("" to "Deflate", "Deflate64" to "Deflate64", "BZip2" to "BZip2", "LZMA" to "LZMA", "PPMd" to "PPMd")
                    else -> emptyList()
                }
                if (methods.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    methods.forEach { (m, t) -> FilterChip(method == m, { method = m }, label = { Text(t) }) }
                }
                if (fmt == Fmt.SevenZ) {
                    if (method != "BZip2") Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Auto dictionary", 1 to "1 MB", 4 to "4 MB", 16 to "16 MB", 64 to "64 MB").forEach { (m, t) ->
                            FilterChip(dict == m, { dict = m }, label = { Text(t) })
                        }
                    }
                    FilterChip(solid, { solid = !solid }, label = { Text("Solid (smaller, slower to edit)") })
                }
                if (canPw) {
                    OutlinedTextField(
                        pw, { pw = it }, label = { Text("Password (optional)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    if (fmt == Fmt.Zip && pw.isNotEmpty()) {
                        Text("ZIP is encrypted with AES-256. Older ZIP tools can't open it; 7z works everywhere 7-Zip does.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onOk(name.trim(), fmt, level, if (canPw) pw.ifEmpty { null } else null, if (canSplit) split else 0, CreateOpts(method, dict, solid)) }, enabled = name.isNotBlank()) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}
