package dev.saroj.archiver

import androidx.compose.foundation.background
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.AlertDialog as M3AlertDialog
import androidx.compose.material3.DropdownMenu as M3DropdownMenu
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.view.WindowManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext

// Experimental "glass" look. Level 1 only: translucent fills with a light edge, no live blur, so it costs
// next to nothing on a weak GPU. shortcut: no backdrop blur or refraction, add only after measuring on the SD685.

private val darkTheme @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Soft three-colour gradient the glass panels sit on. */
@Composable
fun Modifier.glassBackdrop(): Modifier {
    val d = darkTheme
    val base = if (d) Color(0xFF0A0F1F) else Color(0xFFEEF2FB)
    val a = if (d) Color(0xCC3A56D4) else Color(0xFFA9C3FF)
    val b = if (d) Color(0xCC8A3FC7) else Color(0xFFF2B6E6)
    val c = if (d) Color(0xCC0E9E86) else Color(0xFFA6ECD3)
    return drawBehind {
        val r = size.maxDimension * 0.75f
        drawRect(base)
        drawRect(Brush.radialGradient(listOf(a, Color.Transparent), Offset(0f, 0f), r))
        drawRect(Brush.radialGradient(listOf(b, Color.Transparent), Offset(size.width, size.height * 0.4f), r))
        drawRect(Brush.radialGradient(listOf(c, Color.Transparent), Offset(0f, size.height), r))
    }
}

@Composable
fun Modifier.glass(shape: Shape): Modifier {
    val d = darkTheme
    return background(Color.White.copy(if (d) 0.10f else 0.55f), shape)
        .border(1.dp, Color.White.copy(if (d) 0.22f else 0.8f), shape)
}

// Colours from the mockup. Fixed on purpose: the look is the same with or without dynamic colour.
@Composable fun gAccent() = if (darkTheme) Color(0xFF7DB2FF) else Color(0xFF1B5FD6)
@Composable fun gOnAccent() = if (darkTheme) Color(0xFF0A0F1F) else Color.White
@Composable fun gSub() = MaterialTheme.colorScheme.onSurface.copy(0.68f)
@Composable fun gChip() = Color.White.copy(if (darkTheme) 0.18f else 0.75f)
@Composable fun gSep() = if (darkTheme) Color.White.copy(0.12f) else Color(0xFF0B1220).copy(0.10f)
@Composable fun gTile() = if (darkTheme) Color.White.copy(0.16f) else Color(0xFF0B1220).copy(0.07f)
/** Tinted, see-through panel for dialogs and sheets; the page behind is blurred while one is open. */
@Composable fun gSheet() = if (darkTheme) Color(0xFF262C46).copy(0.8f) else Color.White.copy(0.8f)
@Composable fun gEdge() = Color.White.copy(if (darkTheme) 0.22f else 0.85f)

@Composable
fun GlassDivider(start: androidx.compose.ui.unit.Dp = 16.dp) {
    if (Prefs.glassUi) Box(Modifier.fillMaxWidth().padding(start = start).height(1.dp).background(gSep()))
}

/** Glass press: springs down a little and a soft highlight blooms under the finger. Goes first in the chain, it replaces the ripple. */
@Composable
fun Modifier.glassClick(shape: Shape, enabled: Boolean = true, role: Role? = null, scaleTo: Float = 0.94f, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(src) {
        src.interactions.collect {
            when (it) {
                is PressInteraction.Press -> { at = it.pressPosition; pressed = true }
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
            }
        }
    }
    val p by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow), label = "press")
    // scaleTo = 1 is highlight only, with no graphics layer: used for list rows
    return (if (scaleTo < 1f) Modifier.graphicsLayer { val k = 1f - (1f - scaleTo) * p; scaleX = k; scaleY = k } else Modifier).clip(shape)
        .drawWithContent {
            drawContent()
            val a = p.coerceIn(0f, 1f) * 0.35f
            if (a > 0f) drawRect(Brush.radialGradient(listOf(Color.White.copy(a), Color.Transparent), at, size.maxDimension * 0.6f))
        }
        .combinedClickable(interactionSource = src, indication = null, enabled = enabled, role = role, onLongClick = onLongClick, onClick = onClick)
}

/** Floating pill: Browse, Recent, Archives, Settings. The selected tab gets a lighter capsule. */
@Composable
fun GlassTabBar(items: List<Pair<ImageVector, String>>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, haze: HazeState? = null) {
    val bar = RoundedCornerShape(32.dp)
    val live = haze != null && Prefs.liveBlur
    val chip = gChip()
    // the selected capsule slides with a spring and stretches while it travels
    val pos by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.6f, stiffness = 420f), label = "tab")
    Row(
        modifier.height(64.dp).clip(bar)
            .then(if (live) Modifier.hazeBlur(input = HazeInput.Sources(haze), style = HazeBlurStyle { blurRadius(20.dp) }) else Modifier)
            .background(MaterialTheme.colorScheme.surface.copy(if (live) 0.35f else 0.7f), bar).glass(bar).padding(6.dp)
            .drawBehind {
                val w = size.width / items.size
                val cw = w * (1f + 0.35f * minOf(1f, abs(pos - selected)))
                drawRoundRect(chip, Offset(pos * w + (w - cw) / 2, 0f), Size(cw, size.height), CornerRadius(26.dp.toPx()))
            },
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            val pill = RoundedCornerShape(26.dp)
            Column(
                Modifier.weight(1f).fillMaxHeight().glassClick(pill, role = Role.Tab, scaleTo = 0.9f) { onPick(i) },
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                val c = if (on) MaterialTheme.colorScheme.onSurface else gSub()
                val pop by animateFloatAsState(if (on) 1.15f else 1f, spring(dampingRatio = 0.35f, stiffness = 500f), label = "pop")
                Icon(icon, null, Modifier.size(22.dp).graphicsLayer { scaleX = pop; scaleY = pop }, tint = c)
                Text(label, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun GlassIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.glassClick(CircleShape, role = Role.Button, onClick = onClick).size(44.dp).background(MaterialTheme.colorScheme.surface.copy(0.45f), CircleShape).glass(CircleShape), Alignment.Center) {
        Icon(icon, desc, Modifier.size(22.dp))
    }
}

@Composable
fun GlassFab(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.glassClick(CircleShape, role = Role.Button, scaleTo = 0.88f, onClick = onClick).size(64.dp).background(gAccent(), CircleShape).border(1.dp, gEdge(), CircleShape), Alignment.Center) {
        Icon(icon, desc, Modifier.size(28.dp), tint = gOnAccent())
    }
}

/** Large title with a small line above it and round buttons on the right. */
@Composable
fun GlassHeader(subtitle: String?, title: String, back: (() -> Unit)? = null, collapse: () -> Float = { 0f }, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        // the header gets shorter as it collapses, anchored at the bottom so the list moves up under it
        Modifier.layout { m, c ->
            val pl = m.measure(c)
            val h = (pl.height * (1f - 0.3f * collapse())).toInt()
            layout(pl.width, h) { pl.place(0, h - pl.height) }
        }.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (back != null) Box(Modifier.padding(end = 12.dp, bottom = 4.dp)) { GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", back) }
        Column(Modifier.weight(1f)) {
            if (subtitle != null) Text(subtitle, Modifier.graphicsLayer { alpha = 1f - collapse() }, color = gSub(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(title, Modifier.graphicsLayer { val k = 1f - 0.3f * collapse(); scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f) }, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(10.dp), content = actions)
    }
}

/** Exclusive choice as a rounded track with a lighter thumb. */
@Composable
fun GlassSegmented(options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val d = darkTheme
    val track = RoundedCornerShape(50)
    Row(modifier.fillMaxWidth().background(if (d) Color.Black.copy(0.28f) else Color(0xFF0B1220).copy(0.07f), track).padding(4.dp)) {
        options.forEach { (v, t) ->
            val on = v == value
            Box(
                Modifier.weight(1f).clip(track).background(if (on) Color.White.copy(if (d) 0.2f else 0.95f) else Color.Transparent, track)
                    .clickable(role = Role.RadioButton) { onPick(v) }.padding(vertical = 9.dp),
                Alignment.Center,
            ) {
                Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(if (on) 1f else 0.78f))
            }
        }
    }
}

@Composable
fun GlassPill(label: String, selected: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier, grid: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.alpha(if (enabled) 1f else 0.4f).glassClick(shape, enabled, Role.RadioButton, 0.95f, onClick = onClick)
            .background(if (selected) gAccent() else Color.White.copy(if (darkTheme) 0.10f else 0.7f), shape)
            .then(if (selected) Modifier else Modifier.border(1.dp, if (darkTheme) Color.White.copy(0.22f) else Color(0xFF0B1220).copy(0.12f), shape))
            .padding(horizontal = if (grid) 4.dp else 16.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        Text(label, maxLines = 1, fontSize = if (grid) 13.sp else 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold, color = if (selected) gOnAccent() else MaterialTheme.colorScheme.onSurface)
    }
}

/** Dialogs and sheets stay mostly opaque so text stays readable without a blur behind it. */
@Composable
fun glassOr(normal: Color): Color = if (Prefs.glassUi) MaterialTheme.colorScheme.surface.copy(alpha = 0.88f) else normal

@Composable
fun glassShape(normal: Shape): Shape = if (Prefs.glassUi) RoundedCornerShape(34.dp) else normal

@Composable
fun glassDialogColor() = glassOr(AlertDialogDefaults.containerColor)

@Composable
fun glassDialogShape() = glassShape(AlertDialogDefaults.shape)

// Same-package stand-ins for the stock components: every screen picks up the glass look without touching its call sites.
/** 0 outside a dialog button slot, 1 in the dismiss slot, 2 in the confirm slot: decides how a glass button is drawn. */
private val LocalDialogBtn = compositionLocalOf { 0 }

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null, icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null, text: (@Composable () -> Unit)? = null,
) {
    if (!Prefs.glassUi) {
        M3AlertDialog(onDismissRequest, confirmButton, modifier, dismissButton, icon, title, text)
        return
    }
    val shape = RoundedCornerShape(34.dp)
    val blur = if (crossWindowBlur()) 16.dp else Dp.Unspecified // the system blurs whatever is behind the dialog window
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false, blurBehindRadius = blur)) {
        // A dialog is its own window, so text colour is not inherited: some dialogs sit outside any Surface and would show black text.
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 300f)) }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { Column(
            modifier.graphicsLayer { val v = enter.value; alpha = v.coerceIn(0f, 1f); scaleX = 0.92f + 0.08f * v; scaleY = scaleX }.padding(horizontal = 14.dp, vertical = 24.dp).fillMaxWidth()
                .background(gSheet(), shape).glass(shape).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        ) {
            icon?.invoke()
            if (title != null) Box(Modifier.padding(bottom = 14.dp)) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)) { title() }
            }
            if (text != null) Box(Modifier.weight(1f, fill = false)) {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(10.dp, Alignment.End), Alignment.CenterVertically) {
                if (dismissButton != null) CompositionLocalProvider(LocalDialogBtn provides 1) { dismissButton() }
                CompositionLocalProvider(LocalDialogBtn provides 2) { confirmButton() }
            }
        } }
    }
}

/** Inside a glass dialog the text buttons become pills: the confirm one filled with the accent colour. */
@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val slot = LocalDialogBtn.current
    if (!Prefs.glassUi || slot == 0) {
        M3TextButton(onClick, modifier, enabled, content = content)
        return
    }
    val shape = RoundedCornerShape(23.dp)
    val primary = slot == 2
    Row(
        modifier.alpha(if (enabled) 1f else 0.4f).glassClick(shape, enabled, Role.Button, onClick = onClick).height(46.dp).defaultMinSize(minWidth = 96.dp)
            .background(if (primary) gAccent() else gChip(), shape).border(1.dp, gEdge(), shape).padding(horizontal = 16.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (primary) gOnAccent() else MaterialTheme.colorScheme.onSurface) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)) { content() }
        }
    }
}

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    M3DropdownMenu(
        expanded, onDismissRequest, modifier,
        shape = glassShape(MenuDefaults.shape), containerColor = glassOr(MenuDefaults.containerColor), content = content,
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Scaffold(
    modifier: Modifier = Modifier, topBar: @Composable () -> Unit = {}, snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    containerColor: Color = if (Prefs.glassUi) Color.Transparent else MaterialTheme.colorScheme.background,
    content: @Composable (PaddingValues) -> Unit,
) = M3Scaffold(modifier, topBar, snackbarHost = snackbarHost, floatingActionButton = floatingActionButton, containerColor = containerColor, content = content)

@Composable
fun glassChip() =
    if (Prefs.glassUi) FilterChipDefaults.filterChipColors(containerColor = Color.Transparent, selectedContainerColor = MaterialTheme.colorScheme.primary.copy(0.28f))
    else FilterChipDefaults.filterChipColors()

@Composable
fun glassFab() = if (Prefs.glassUi) gAccent() else FloatingActionButtonDefaults.containerColor

@Composable
fun glassFabContent() = if (Prefs.glassUi) gOnAccent() else MaterialTheme.colorScheme.onPrimaryContainer

@Composable
fun fieldShape(): Shape = if (Prefs.glassUi) RoundedCornerShape(16.dp) else OutlinedTextFieldDefaults.shape

@Composable
fun fieldColors() =
    if (Prefs.glassUi) OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White.copy(if (darkTheme) 0.08f else 0.7f),
        unfocusedContainerColor = Color.White.copy(if (darkTheme) 0.08f else 0.7f),
    ) else OutlinedTextFieldDefaults.colors()

// Material's default checked colours go pale on the glass background, which hides the tick; use the accent with a dark tick.
@Composable
fun glassCheck() =
    if (Prefs.glassUi) CheckboxDefaults.colors(checkedColor = gAccent(), checkmarkColor = gOnAccent(), uncheckedColor = gSub()) else CheckboxDefaults.colors()

@Composable
fun glassSwitch() =
    if (Prefs.glassUi) SwitchDefaults.colors(checkedTrackColor = gAccent(), checkedThumbColor = gOnAccent(), checkedBorderColor = gAccent()) else SwitchDefaults.colors()

@Composable
fun glassNav() =
    if (Prefs.glassUi) NavigationDrawerItemDefaults.colors(selectedContainerColor = gAccent().copy(0.22f), unselectedContainerColor = Color.Transparent)
    else NavigationDrawerItemDefaults.colors()

// shortcut: Material 1.13 deprecates these in favour of state-based text fields and rememberBottomSheetState; they still work,
// and switching means rewriting the password fields around TextFieldState. Revisit when they are removed.
@Suppress("DEPRECATION")
fun hiddenText(hidden: Boolean): VisualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun optionsSheetState(): SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

/** True when the system can blur behind a window (Android 12+, and not switched off by battery saver or the device maker). */
@Composable
fun crossWindowBlur(): Boolean {
    val ctx = LocalContext.current
    return remember { ctx.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled }
}
