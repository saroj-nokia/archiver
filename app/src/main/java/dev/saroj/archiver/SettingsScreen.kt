package dev.saroj.archiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
}

@Composable
fun SettingRow(title: String, summary: String?, icon: ImageVector, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = trailing,
        modifier = modifier,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** A setting with a few exclusive choices: title and summary, then a segmented button row under it. */
@Composable
private fun Choice(title: String, summary: String?, icon: ImageVector, options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    Column {
        SettingRow(title, summary, icon)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp, bottom = 8.dp)) {
            options.forEachIndexed { i, (v, t) ->
                SegmentedButton(
                    selected = value == v, onClick = { onPick(v) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                    icon = {}, contentPadding = PaddingValues(horizontal = 4.dp), label = { Text(t, maxLines = 1) },
                )
            }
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
    val ctx = LocalContext.current
    var news by remember { mutableStateOf(false) }
    val g = Prefs.glassUi
    Scaffold(
        containerColor = if (g) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        val panel = RoundedCornerShape(28.dp)
        Column(
            Modifier.padding(pad).then(if (g) Modifier.padding(12.dp).glass(panel).clip(panel) else Modifier)
                .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            Section("Appearance")
            Choice("Theme", null, Icons.Default.Brightness6, listOf(0 to "System", 1 to "Light", 2 to "Dark"), Prefs.theme, Prefs::putTheme)
            SettingRow(
                "Dynamic colour", "Use colours from your wallpaper", Icons.Default.Palette,
                Modifier.clickable { Prefs.putDynamic(!Prefs.dynamic) },
            ) { Switch(Prefs.dynamic, null) }

            Choice(
                "Interface style", "Glass is experimental: a translucent look, a little more GPU work on older phones",
                Icons.Default.AutoAwesome, listOf(0 to "Classic", 1 to "Glass"), if (g) 1 else 0,
            ) { Prefs.putGlass(it == 1) }

            Section("Archives")
            Choice(
                "Compression threads", "Fewer threads use less CPU and heat", Icons.Default.Memory,
                listOf(0 to "Auto", 1 to "1", 2 to "2", 4 to "4"), Prefs.threads, Prefs::putThreads,
            )
            Choice(
                "Default compression level", "Used when you create an archive", Icons.Default.Compress,
                listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Max"), Prefs.level, Prefs::putLevel,
            )

            Section("App")
            UpdateRow()
            SettingRow(
                "Incremental updates (experimental)", "Download a small patch instead of the full APK when one exists. Falls back to the full download if anything goes wrong.",
                Icons.Default.Science, Modifier.clickable { Prefs.putDelta(!Prefs.deltaUpdates) },
            ) { Switch(Prefs.deltaUpdates, null) }
            SettingRow("What's new", "Changes in each version", Icons.Default.NewReleases, Modifier.clickable { news = true })
            SettingRow("About and credits", "Licence, source code and the projects Archiver is built on", Icons.Default.Info, Modifier.clickable(onClick = onAbout))
        }
    }
    if (news) AlertDialog(
        onDismissRequest = { news = false },
        containerColor = glassDialogColor(), shape = glassDialogShape(),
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
