package com.androidmanager.data

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import com.androidmanager.ui.icon.GearGeometry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Colors of the 3-gear logo: background + one color per gear (ARGB). */
data class IconColors(val bg: Long, val gear1: Long, val gear2: Long, val gear3: Long)

object Prefs {
    private lateinit var sp: SharedPreferences

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(false)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _amoled = MutableStateFlow(false)
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()

    private val _accent = MutableStateFlow(DEFAULT_ACCENT)
    val accent: StateFlow<Long> = _accent.asStateFlow()

    private val _logo = MutableStateFlow(presetColors("blue"))
    val logo: StateFlow<IconColors> = _logo.asStateFlow()

    private val _showSystemTasks = MutableStateFlow(false)
    val showSystemTasks: StateFlow<Boolean> = _showSystemTasks.asStateFlow()

    const val DEFAULT_ACCENT = 0xFF1565C0L

    fun init(context: Context) {
        sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _themeMode.value = runCatching { ThemeMode.valueOf(sp.getString("theme", "SYSTEM")!!) }
            .getOrDefault(ThemeMode.SYSTEM)
        _dynamicColor.value = sp.getBoolean("dynamic", false)
        _amoled.value = sp.getBoolean("amoled", false)
        _accent.value = sp.getLong("accent", DEFAULT_ACCENT)
        _showSystemTasks.value = sp.getBoolean("sys_tasks", false)
        val d = presetColors("blue")
        _logo.value = IconColors(
            sp.getLong("logo_bg", d.bg), sp.getLong("logo_g1", d.gear1),
            sp.getLong("logo_g2", d.gear2), sp.getLong("logo_g3", d.gear3)
        )
    }

    fun setThemeMode(m: ThemeMode) { _themeMode.value = m; sp.edit { putString("theme", m.name) } }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; sp.edit { putBoolean("dynamic", v) } }
    fun setAmoled(v: Boolean) { _amoled.value = v; sp.edit { putBoolean("amoled", v) } }
    fun setAccent(v: Long) { _accent.value = v; sp.edit { putLong("accent", v) } }
    fun setShowSystemTasks(v: Boolean) { _showSystemTasks.value = v; sp.edit { putBoolean("sys_tasks", v) } }

    fun setLogo(c: IconColors) {
        _logo.value = c
        sp.edit {
            putLong("logo_bg", c.bg); putLong("logo_g1", c.gear1)
            putLong("logo_g2", c.gear2); putLong("logo_g3", c.gear3)
        }
    }

    fun presetColors(id: String): IconColors {
        val p = GearGeometry.presets.firstOrNull { it.id == id } ?: GearGeometry.presets.first()
        return IconColors(p.bg, p.gear1, p.gear2, p.gear3)
    }

    // ---- Language: "" = Automatic (system; Russian if device is Russian, otherwise English)
    fun currentLanguage(): String {
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        return when {
            tags.isBlank() -> ""
            tags.startsWith("ru") -> "ru"
            else -> "en"
        }
    }

    fun setLanguage(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isBlank()) LocaleListCompat.getEmptyLocaleList()
            else LocaleListCompat.forLanguageTags(tag)
        )
    }
}
