package dev.saroj.archiver

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App settings, backed by SharedPreferences. The values are Compose state so the UI updates when they change. */
object Prefs {
    private lateinit var sp: SharedPreferences

    var theme by mutableIntStateOf(0); private set // 0 system, 1 light, 2 dark
    var dynamic by mutableStateOf(true); private set
    var threads by mutableIntStateOf(0); private set // 0 = library default
    var level by mutableIntStateOf(5); private set
    var favorites by mutableStateOf(emptyList<String>()); private set
    var sort by mutableStateOf(SortBy.Name); private set
    var desc by mutableStateOf(false); private set
    var grid by mutableStateOf(false); private set
    var hidden by mutableStateOf(false); private set
    var liveBlur by mutableStateOf(false); private set // heavy: blur the list behind the glass bar as it scrolls
    var glassUi by mutableStateOf(false); private set // experimental look, off by default
    var deltaUpdates by mutableStateOf(false); private set // experimental, off by default

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        theme = sp.getInt("theme", 0)
        dynamic = sp.getBoolean("dynamic", true)
        threads = sp.getInt("threads", 0)
        level = sp.getInt("level", 5)
        favorites = sp.getString("favorites", "").orEmpty().split('\n').filter { it.isNotEmpty() }
        sort = SortBy.entries.getOrElse(sp.getInt("sort", 0)) { SortBy.Name }
        desc = sp.getBoolean("desc", false)
        grid = sp.getBoolean("grid", false)
        hidden = sp.getBoolean("hidden", false)
        deltaUpdates = sp.getBoolean("delta", false)
        glassUi = sp.getBoolean("glass", false)
        liveBlur = sp.getBoolean("liveblur", false)
    }

    fun putTheme(v: Int) { theme = v; sp.edit().putInt("theme", v).apply() }
    fun putDynamic(v: Boolean) { dynamic = v; sp.edit().putBoolean("dynamic", v).apply() }
    fun putThreads(v: Int) { threads = v; sp.edit().putInt("threads", v).apply() }
    fun putLiveBlur(v: Boolean) { liveBlur = v; sp.edit().putBoolean("liveblur", v).apply() }
    fun putGlass(v: Boolean) { glassUi = v; sp.edit().putBoolean("glass", v).apply() }
    fun putDelta(v: Boolean) { deltaUpdates = v; sp.edit().putBoolean("delta", v).apply() }
    fun putLevel(v: Int) { level = v; sp.edit().putInt("level", v).apply() }

    fun putFavorites(v: List<String>) {
        favorites = v; sp.edit().putString("favorites", v.joinToString("\n")).apply()
    }

    fun saveBrowse(s: SortBy, d: Boolean, g: Boolean, h: Boolean) {
        sort = s; desc = d; grid = g; hidden = h
        sp.edit().putInt("sort", s.ordinal).putBoolean("desc", d).putBoolean("grid", g).putBoolean("hidden", h).apply()
    }
}
