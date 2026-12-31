package dev.saroj.archiver

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp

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

/** Floating pill with a few tabs; the selected one is tinted. */
@Composable
fun GlassTabBar(items: List<Pair<ImageVector, String>>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.glass(RoundedCornerShape(32.dp)).padding(6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Column(
                Modifier.clip(RoundedCornerShape(26.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary.copy(0.22f) else Color.Transparent)
                    .clickable(role = Role.Tab) { onPick(i) }.padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** Dialogs and sheets stay mostly opaque so text stays readable without a blur behind it. */
@Composable
fun glassOr(normal: Color): Color = if (Prefs.glassUi) MaterialTheme.colorScheme.surface.copy(alpha = 0.85f) else normal

@Composable
fun glassShape(normal: Shape): Shape = if (Prefs.glassUi) RoundedCornerShape(34.dp) else normal

@Composable
fun glassDialogColor() = glassOr(AlertDialogDefaults.containerColor)

@Composable
fun glassDialogShape() = glassShape(AlertDialogDefaults.shape)
