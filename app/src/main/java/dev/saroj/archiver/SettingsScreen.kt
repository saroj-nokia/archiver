package dev.saroj.archiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onClose: () -> Unit) {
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
            Choice("Theme", listOf(0 to "System", 1 to "Light", 2 to "Dark"), Prefs.theme, Prefs::setTheme)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Colours from wallpaper", Modifier.weight(1f))
                Switch(Prefs.dynamic, Prefs::setDynamic)
            }
            Choice(
                "Compression threads (fewer = less CPU and heat)",
                listOf(0 to "Auto", 1 to "1", 2 to "2", 4 to "4"), Prefs.threads, Prefs::setThreads,
            )
            Choice(
                "Default compression level",
                listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Maximum"), Prefs.level, Prefs::setLevel,
            )
            Text("Archiver 0.1.0", style = MaterialTheme.typography.bodySmall)
        }
    }
}
