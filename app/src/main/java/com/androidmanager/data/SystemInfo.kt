package com.androidmanager.data

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import java.io.File
import kotlin.math.max

enum class DeviceType { PHONE, TABLET, TV }

data class MemInfo(val total: Long, val avail: Long, val threshold: Long, val low: Boolean) {
    val used: Long get() = (total - avail).coerceAtLeast(0)
    val usedFraction: Float get() = if (total > 0) used.toFloat() / total else 0f
}

data class StorageInfo(val total: Long, val free: Long) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    val usedFraction: Float get() = if (total > 0) used.toFloat() / total else 0f
}

data class BatteryInfo(
    val present: Boolean,
    val level: Int,
    val temperature: Float,
    val voltage: Int,
    val health: Int,
    val status: Int,
    val plugged: Int,
    val technology: String?,
    val currentNowUa: Int?,
)

data class CpuInfo(
    val cores: Int,
    val curFreqs: List<Long>,
    val maxFreqs: List<Long>,
    val hardware: String,
    val abis: String,
) {
    /** Approximate load from the current/max frequency ratio (/proc/stat is closed since Android 8). */
    val loadEstimate: Float
        get() {
            val pairs = curFreqs.zip(maxFreqs).filter { it.second > 0 }
            if (pairs.isEmpty()) return 0f
            return pairs.map { (it.first.toFloat() / it.second).coerceIn(0f, 1f) }.average().toFloat()
        }
}

data class DisplayInfo(val width: Int, val height: Int, val dpi: Int, val refresh: Float, val widthDp: Int, val heightDp: Int)

object SystemInfo {

    fun deviceType(context: Context): DeviceType {
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        if (ui.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        ) return DeviceType.TV
        return if (context.resources.configuration.smallestScreenWidthDp >= 600) DeviceType.TABLET else DeviceType.PHONE
    }

    fun memory(context: Context): MemInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return MemInfo(mi.totalMem, mi.availMem, mi.threshold, mi.lowMemory)
    }

    fun storage(): StorageInfo {
        return runCatching {
            val st = StatFs(Environment.getDataDirectory().path)
            StorageInfo(st.totalBytes, st.availableBytes)
        }.getOrDefault(StorageInfo(0, 0))
    }

    fun externalStorage(): StorageInfo? = runCatching {
        val dir = Environment.getExternalStorageDirectory()
        val st = StatFs(dir.path)
        StorageInfo(st.totalBytes, st.availableBytes)
    }.getOrNull()

    fun battery(context: Context): BatteryInfo {
        val i: Intent? = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val present = i?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false) ?: false
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val current = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
        return BatteryInfo(
            present = present && level >= 0,
            level = if (scale > 0 && level >= 0) level * 100 / scale else 0,
            temperature = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            voltage = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0,
            health = i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0,
            status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0,
            plugged = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0,
            technology = i?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY),
            currentNowUa = current,
        )
    }

    private fun readLong(path: String): Long =
        runCatching { File(path).readText().trim().toLong() }.getOrDefault(0L)

    private val hardwareName: String by lazy {
        val fromCpuInfo = runCatching {
            File("/proc/cpuinfo").readLines()
                .firstOrNull { it.startsWith("Hardware", true) || it.startsWith("model name", true) }
                ?.substringAfter(':')?.trim()
        }.getOrNull()
        val soc = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}".trim() else null
        listOfNotNull(soc?.takeIf { it.isNotBlank() && !it.contains("unknown", true) }, fromCpuInfo, Build.HARDWARE)
            .firstOrNull { it.isNotBlank() } ?: "—"
    }

    fun cpu(): CpuInfo {
        val cores = Runtime.getRuntime().availableProcessors()
        val cur = (0 until cores).map { readLong("/sys/devices/system/cpu/cpu$it/cpufreq/scaling_cur_freq") }
        val mx = (0 until cores).map {
            max(readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq"),
                readLong("/sys/devices/system/cpu/cpu$it/cpufreq/scaling_max_freq"))
        }
        return CpuInfo(cores, cur, mx, hardwareName, Build.SUPPORTED_ABIS.joinToString(", "))
    }

    @Suppress("DEPRECATION")
    fun display(context: Context): DisplayInfo {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val d: Display? = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        d?.getRealMetrics(metrics)
        val cfg = context.resources.configuration
        return DisplayInfo(
            metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
            d?.refreshRate ?: 0f, cfg.screenWidthDp, cfg.screenHeightDp
        )
    }

    fun network(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull() ?: return "—"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi‑Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
            else -> "Other"
        }
    }

    fun sensorsCount(context: Context): Int =
        (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
            ?.getSensorList(Sensor.TYPE_ALL)?.size ?: 0

    /** 0..6 per PowerManager.THERMAL_STATUS_*, or -1 if unsupported. */
    fun thermalStatus(context: Context): Int {
        if (Build.VERSION.SDK_INT < 29) return -1
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.currentThermalStatus
    }

    fun uptimeMs(): Long = SystemClock.elapsedRealtime()

    fun kernel(): String = System.getProperty("os.version") ?: "—"

    /** Simple 0..100 "health" score shown on the dashboard. */
    fun healthScore(mem: MemInfo, storage: StorageInfo, battery: BatteryInfo?, activeApps: Int): Int {
        var s = 100f
        s -= max(0f, mem.usedFraction * 100 - 50) * 0.6f
        s -= max(0f, storage.usedFraction * 100 - 60) * 0.5f
        if (battery != null && battery.present && battery.temperature > 40) s -= (battery.temperature - 40) * 2
        s -= minOf(15f, activeApps * 0.5f)
        if (mem.low) s -= 10
        return s.toInt().coerceIn(0, 100)
    }
}
