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

enum class Fmt(val ext: String, val label: String, val type: String) {
    SevenZ("7z", "7z", "7z"),
    Zip("zip", "ZIP", "zip"),
    Tar("tar", "TAR", "tar"),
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
                        Text("ZIP is encrypted with AES-256. Older ZIP tools can't open it; 7z works everywhere 7-Zip does.", style = MaterialTheme.typography.bodySmall)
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
