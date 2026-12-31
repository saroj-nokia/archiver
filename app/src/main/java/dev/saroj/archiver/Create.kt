package dev.saroj.archiver

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (Prefs.glassUi) Text(title.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = gSub())
        else Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<Pair<T, String>>, value: T, onPick: (T) -> Unit, enabled: (T) -> Boolean = { true }, cols: Int = 0) {
    if (Prefs.glassUi && cols > 0) { // glass: equal-width cells in tidy rows instead of a ragged flow
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (v, t) -> GlassPill(t, value == v, enabled(v), Modifier.weight(1f), grid = true) { onPick(v) } }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, t) ->
            if (Prefs.glassUi) GlassPill(t, value == v, enabled(v)) { onPick(v) }
            else FilterChip(value == v, { onPick(v) }, enabled = enabled(v), label = { Text(t) })
        }
    }
}

@Composable
fun CreateDialog(defaultName: String, singleFile: Boolean, onCancel: () -> Unit, onOk: (String, Fmt, Int, String?, Int, CreateOpts) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    var fmt by remember { mutableStateOf(Fmt.SevenZ) }
    var level by remember { mutableIntStateOf(Prefs.level) }
    var pw by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var split by remember { mutableIntStateOf(0) }
    var method by remember(fmt) { mutableStateOf("") }
    var dict by remember { mutableIntStateOf(0) }
    var solid by remember { mutableStateOf(true) }
    var more by remember { mutableStateOf(false) }
    val canPw = fmt == Fmt.SevenZ || fmt == Fmt.Zip
    val canSplit = fmt == Fmt.SevenZ || fmt == Fmt.Zip || fmt == Fmt.Tar
    val methods = when (fmt) {
        Fmt.SevenZ -> listOf("" to "LZMA2", "LZMA" to "LZMA", "PPMd" to "PPMd", "BZip2" to "BZip2")
        Fmt.Zip -> listOf("" to "Deflate", "Deflate64" to "Deflate64", "BZip2" to "BZip2", "LZMA" to "LZMA", "PPMd" to "PPMd")
        else -> emptyList()
    }
    val hasMore = methods.isNotEmpty()
    val dicts = listOf(0 to "Auto", 1 to "1 MB", 4 to "4 MB", 16 to "16 MB", 64 to "64 MB")
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Create archive") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(if (Prefs.glassUi) 16.dp else 20.dp)) {
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = fieldShape(), colors = fieldColors(),
                    suffix = { Text(".${fmt.ext}") },
                )
                Group("Format") {
                    Chips(Fmt.entries.map { it to it.label }, fmt, { fmt = it }, enabled = { !it.single || singleFile }, cols = 4)
                    if (!singleFile) Text("GZ, BZ2 and XZ hold one file. Use TAR.GZ, TAR.BZ2 or TAR.XZ for several files or folders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (fmt != Fmt.Tar && fmt != Fmt.Wim) Group("Compression") {
                    val levels = listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Max")
                    if (Prefs.glassUi) GlassSegmented(levels, level, { level = it })
                    else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        levels.forEachIndexed { i, (l, t) ->
                            SegmentedButton(level == l, { level = l }, SegmentedButtonDefaults.itemShape(i, levels.size), icon = {}, contentPadding = PaddingValues(horizontal = 4.dp), label = { Text(t, maxLines = 1) })
                        }
                    }
                }
                if (canSplit) Group("Split into parts") {
                    Chips(listOf(0 to "Off", 100 to "100 MB", 700 to "700 MB", 1024 to "1 GB", 4000 to "4 GB"), split, { split = it }, cols = 5)
                }
                if (hasMore) Column {
                    val summary = listOfNotNull(
                        methods.firstOrNull { it.first == method }?.second,
                        if (fmt == Fmt.SevenZ && method != "BZip2") (dicts.first { it.first == dict }.second + " dictionary") else null,
                        if (fmt == Fmt.SevenZ && solid) "Solid" else null,
                    ).joinToString(" \u00b7 ")
                    Row(Modifier.fillMaxWidth().clickable { more = !more }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("More options", style = MaterialTheme.typography.titleSmall)
                            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (more) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (more) "Hide" else "Show")
                    }
                    if (more) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Group("Method") { Chips(methods, method, { method = it }, cols = 3) }
                        if (fmt == Fmt.SevenZ) {
                            if (method != "BZip2") Group("Dictionary size") { Chips(dicts, dict, { dict = it }, cols = 5) }
                            Row(Modifier.fillMaxWidth().clickable { solid = !solid }, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Solid archive", style = MaterialTheme.typography.bodyLarge)
                                    Text("Smaller, but slower to edit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(solid, null, colors = glassSwitch())
                            }
                        }
                    }
                }
                if (canPw) Group("Password") {
                    OutlinedTextField(
                        pw, { pw = it }, Modifier.fillMaxWidth(), placeholder = { Text("Optional") }, singleLine = true, shape = fieldShape(), colors = fieldColors(),
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton({ showPw = !showPw }) { Icon(if (showPw) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (showPw) "Hide password" else "Show password") }
                        },
                    )
                    if (fmt == Fmt.Zip && pw.isNotEmpty()) {
                        Text("ZIP is encrypted with AES-256. Older ZIP tools can't open it; 7z works everywhere 7-Zip does.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
