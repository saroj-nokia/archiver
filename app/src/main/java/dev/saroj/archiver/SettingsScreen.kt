package dev.saroj.archiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
private fun Choice(title: String, options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, t) -> FilterChip(value == v, { onPick(v) }, label = { Text(t) }) }
        }
    }
}

@Composable
fun SettingsScreen(onClose: () -> Unit) {
    var about by remember { mutableStateOf(false) }
    if (about) AboutScreen { about = false } else SettingsMain(onClose) { about = true }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMain(onClose: () -> Unit, onAbout: () -> Unit) {
    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Choice("Theme", listOf(0 to "System", 1 to "Light", 2 to "Dark"), Prefs.theme, Prefs::putTheme)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Colours from wallpaper", Modifier.weight(1f))
                Switch(Prefs.dynamic, Prefs::putDynamic)
            }
            Choice(
                "Compression threads (fewer = less CPU and heat)",
                listOf(0 to "Auto", 1 to "1", 2 to "2", 4 to "4"), Prefs.threads, Prefs::putThreads,
            )
            Choice(
                "Default compression level",
                listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Maximum"), Prefs.level, Prefs::putLevel,
            )
            UpdateRow()
            val ctx = LocalContext.current
            var news by remember { mutableStateOf(false) }
            val ver = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } }
            Text("Archiver $ver  -  What's new", Modifier.clickable { news = true }, MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            TextButton(onAbout) { Text("About and credits") }
            if (news) AlertDialog(
                onDismissRequest = { news = false },
                title = { Text("What's new") },
                text = {
                    val lines = remember { runCatching { ctx.assets.open("CHANGELOG.md").bufferedReader().readText().lines() }.getOrDefault(listOf("Changelog unavailable")) }
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        lines.filter { it.isNotBlank() }.forEach {
                            if (it.startsWith("## ")) Text(it.drop(3), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            else Text(if (it.startsWith("- ")) "\u2022 " + it.drop(2) else it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = { TextButton({ news = false }) { Text("Close") } },
            )
        }
    }
}
