package dev.saroj.archiver

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.material3.TopAppBar as M3TopAppBar

/**
 * The stock bar fades its background colour on a theme switch while the page changes at once, which shows as a grey flash.
 * Keyed on the surface colour, a new bar starts out in the new colour instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAppBar(title: @Composable () -> Unit, navigationIcon: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    key(MaterialTheme.colorScheme.surface) { M3TopAppBar(title, navigationIcon = navigationIcon, actions = actions) }
}
