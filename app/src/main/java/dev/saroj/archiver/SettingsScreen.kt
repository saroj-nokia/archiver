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
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
}

/** A titled group of rows: a plain heading in Classic, a rounded glass card under a small caps heading in Glass. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    if (!Prefs.glassUi) {
        Section(title)
        Column(content = content)
        return
    }
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        Text(title.uppercase(), Modifier.padding(start = 8.dp, bottom = 8.dp), color = gSub(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(0.45f), shape).glass(shape).clip(shape), content = content)
    }
}

@Composable
private fun StyleCard(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit, preview: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.clickable(role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(150.dp).clip(shape).border(2.dp, if (selected) gAccent() else Color.White.copy(0.22f), shape), content = preview)
        Text(label, Modifier.padding(top = 8.dp), fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold)
    }
}

/** Two little pictures of the interface styles; tapping one switches. */
@Composable
private fun StylePicker() {
    val g = Prefs.glassUi
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Interface style", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "EXPERIMENTAL", Modifier.background(Color(0xE6FFB74D), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
                color = Color(0xFF2A1700), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyleCard("Classic", !g, Modifier.weight(1f), { Prefs.putGlass(false) }) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1D2433)))
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().height(14.dp).background(Color(0xFF2C3650), RoundedCornerShape(4.dp)))
                    repeat(3) { Box(Modifier.fillMaxWidth().height(16.dp).background(Color(0xFF2A3348), RoundedCornerShape(4.dp))) }
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(30.dp).background(Color(0xFF9EC1FF), RoundedCornerShape(10.dp)))
            }
            StyleCard("Glass", g, Modifier.weight(1f), { Prefs.putGlass(true) }) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3A56D4), Color(0xFF8A3FC7), Color(0xFF0A0F1F)))))
                val c = RoundedCornerShape(14.dp)
                Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp).fillMaxWidth().height(78.dp).background(Color.White.copy(0.14f), c).border(1.dp, Color.White.copy(0.3f), c))
                Box(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 48.dp, bottom = 10.dp).fillMaxWidth().height(28.dp).background(Color.White.copy(0.14f), c).border(1.dp, Color.White.copy(0.3f), c))
                Box(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 10.dp).size(28.dp).background(Color(0xFF7DB2FF), CircleShape))
            }
        }
        Text("Glass uses more of the GPU. If scrolling feels slow, switch back to Classic.", Modifier.padding(top = 12.dp), fontSize = 13.sp, lineHeight = 18.sp, color = gSub())
    }
}

@Composable
fun SettingRow(title: String, summary: String?, icon: ImageVector, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title, fontWeight = if (Prefs.glassUi) FontWeight.SemiBold else null) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = if (Prefs.glassUi) null else { { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) } },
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
        if (Prefs.glassUi) GlassSegmented(options, value, onPick, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
        else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp, bottom = 8.dp)) {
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
        topBar = {
            if (!g) TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (g) GlassHeader(null, "Settings", back = onClose)
            Group("Appearance") {
                Choice("Theme", null, Icons.Default.Brightness6, listOf(0 to "System", 1 to "Light", 2 to "Dark"), Prefs.theme, Prefs::putTheme)
                GlassDivider()
                SettingRow(
                    "Dynamic colour", "Use colours from your wallpaper", Icons.Default.Palette,
                    Modifier.clickable { Prefs.putDynamic(!Prefs.dynamic) },
                ) { Switch(Prefs.dynamic, null, colors = glassSwitch()) }
                GlassDivider()
                StylePicker()
                if (g) {
                    GlassDivider()
                    SettingRow(
                        "Live blur (heavy)", "Blurs the list behind the bottom bar while you scroll. Uses more GPU: switch it off if scrolling feels slow.",
                        Icons.Default.BlurOn, Modifier.clickable { Prefs.putLiveBlur(!Prefs.liveBlur) },
                    ) { Switch(Prefs.liveBlur, null, colors = glassSwitch()) }
                }
            }
            Group("Archives") {
                Choice(
                    "Compression threads", "Fewer threads use less CPU and heat", Icons.Default.Memory,
                    listOf(0 to "Auto", 1 to "1", 2 to "2", 4 to "4"), Prefs.threads, Prefs::putThreads,
                )
                GlassDivider()
                Choice(
                    "Default compression level", "Used when you create an archive", Icons.Default.Compress,
                    listOf(0 to "Store", 1 to "Fast", 5 to "Normal", 9 to "Max"), Prefs.level, Prefs::putLevel,
                )
            }
            Group("App") {
                UpdateRow()
                GlassDivider()
                SettingRow(
                    "Incremental updates (experimental)", "Download a small patch instead of the full APK when one exists. Falls back to the full download if anything goes wrong.",
                    Icons.Default.Science, Modifier.clickable { Prefs.putDelta(!Prefs.deltaUpdates) },
                ) { Switch(Prefs.deltaUpdates, null, colors = glassSwitch()) }
                GlassDivider()
                SettingRow("What's new", "Changes in each version", Icons.Default.NewReleases, Modifier.clickable { news = true })
                GlassDivider()
                SettingRow("About and credits", "Licence, source code and the projects Archiver is built on", Icons.Default.Info, Modifier.clickable(onClick = onAbout))
            }
        }
    }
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
