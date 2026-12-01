package com.androidmanager.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.PathParser
import androidx.core.graphics.drawable.IconCompat
import com.androidmanager.MainActivity
import com.androidmanager.R
import com.androidmanager.ui.icon.GearGeometry

/**
 * Launcher icon color presets are implemented with <activity-alias> entries
 * (one per preset). Fully custom colors are added as a pinned home-screen shortcut
 * with a generated adaptive bitmap.
 */
object IconManager {

    private const val DEFAULT_PRESET = "blue"

    private fun aliasClass(id: String) =
        "com.androidmanager.alias.Icon" + id.replaceFirstChar { it.uppercase() }

    fun currentPreset(context: Context): String {
        val pm = context.packageManager
        for (p in GearGeometry.presets) {
            val state = pm.getComponentEnabledSetting(ComponentName(context.packageName, aliasClass(p.id)))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return p.id
        }
        return DEFAULT_PRESET
    }

    fun applyPreset(context: Context, id: String) {
        val pm = context.packageManager
        // enable the new one first so there is never a moment without a launcher entry
        pm.setComponentEnabledSetting(
            ComponentName(context.packageName, aliasClass(id)),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
        GearGeometry.presets.filter { it.id != id }.forEach {
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, aliasClass(it.id)),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
            )
        }
        Prefs.setLogo(Prefs.presetColors(id))
    }

    private val androidPaths: List<Path> by lazy {
        GearGeometry.gears.map {
            PathParser.createPathFromPathData(it.path).apply { fillType = Path.FillType.EVEN_ODD }
        }
    }

    /** Renders a full-bleed 108x108-viewport adaptive icon bitmap. */
    fun renderBitmap(sizePx: Int, colors: IconColors, withBackground: Boolean = true): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (withBackground) c.drawColor(colors.bg.toInt())
        val s = sizePx / 108f
        val gearColors = listOf(colors.gear1, colors.gear2, colors.gear3)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        GearGeometry.gears.forEachIndexed { i, g ->
            paint.color = gearColors[i].toInt()
            c.save()
            c.scale(s, s)
            c.translate(g.cx, g.cy)
            c.rotate(g.rotation)
            c.scale(GearGeometry.SCALE, GearGeometry.SCALE)
            c.drawPath(androidPaths[i], paint)
            c.restore()
        }
        return bmp
    }

    fun canPinShortcut(context: Context): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun pinCustomShortcut(context: Context, colors: IconColors): Boolean {
        if (!canPinShortcut(context)) return false
        val bmp = renderBitmap(432, colors)
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val info = ShortcutInfoCompat.Builder(context, "custom_icon_${System.currentTimeMillis()}")
            .setShortLabel(context.getString(R.string.app_name))
            .setLongLabel(context.getString(R.string.app_name))
            .setIcon(IconCompat.createWithAdaptiveBitmap(bmp))
            .setIntent(intent)
            .build()
        return runCatching { ShortcutManagerCompat.requestPinShortcut(context, info, null) }.getOrDefault(false)
    }
}
