package com.androidmanager.data

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isUpdatedSystem: Boolean,
    val enabled: Boolean,
    val stopped: Boolean,
    val versionName: String,
    val versionCode: Long,
    val installTime: Long,
    val updateTime: Long,
    val sourceDir: String,
    val dataDir: String,
    val uid: Int,
    val targetSdk: Int,
    val minSdk: Int,
    val launchable: Boolean,
)

data class AppSizes(val app: Long, val data: Long, val cache: Long) {
    val total: Long get() = app + data
}

data class UsageEntry(val lastUsed: Long, val foregroundMs: Long)

data class PermissionEntry(val name: String, val granted: Boolean)

object AppRepository {

    @Suppress("DEPRECATION")
    private fun PackageManager.installedPackagesCompat(flags: Int = 0): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        else getInstalledPackages(flags)

    @Suppress("DEPRECATION")
    fun packageInfo(pm: PackageManager, pkg: String, flags: Int = 0): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getPackageInfo(pkg, flags)
    }.getOrNull()

    fun launchIntent(context: Context, pkg: String): Intent? {
        val pm = context.packageManager
        return pm.getLaunchIntentForPackage(pkg) ?: pm.getLeanbackLaunchIntentForPackage(pkg)
    }

    private fun toEntry(pm: PackageManager, pi: PackageInfo, launchable: Set<String>): AppEntry? {
        val ai = pi.applicationInfo ?: return null
        val isSys = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
        return AppEntry(
            packageName = pi.packageName,
            label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pi.packageName),
            isSystem = isSys,
            isUpdatedSystem = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0,
            enabled = ai.enabled,
            stopped = ai.flags and ApplicationInfo.FLAG_STOPPED != 0,
            versionName = pi.versionName ?: "—",
            versionCode = PackageInfoCompat.getLongVersionCode(pi),
            installTime = pi.firstInstallTime,
            updateTime = pi.lastUpdateTime,
            sourceDir = ai.sourceDir ?: "",
            dataDir = ai.dataDir ?: "",
            uid = ai.uid,
            targetSdk = ai.targetSdkVersion,
            minSdk = if (Build.VERSION.SDK_INT >= 24) ai.minSdkVersion else 0,
            launchable = pi.packageName in launchable,
        )
    }

    private fun launchablePackages(pm: PackageManager): Set<String> {
        val set = HashSet<String>()
        listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER).forEach { cat ->
            val intent = Intent(Intent.ACTION_MAIN).addCategory(cat)
            @Suppress("DEPRECATION")
            val list = if (Build.VERSION.SDK_INT >= 33)
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            else pm.queryIntentActivities(intent, 0)
            list.forEach { set += it.activityInfo.packageName }
        }
        return set
    }

    suspend fun loadApps(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launchable = launchablePackages(pm)
        pm.installedPackagesCompat().mapNotNull { toEntry(pm, it, launchable) }
            .sortedBy { it.label.lowercase() }
    }

    suspend fun loadApp(context: Context, pkg: String): AppEntry? = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        packageInfo(pm, pkg)?.let { toEntry(pm, it, launchablePackages(pm)) }
    }

    suspend fun permissions(context: Context, pkg: String): List<PermissionEntry> = withContext(Dispatchers.IO) {
        val pi = packageInfo(context.packageManager, pkg, PackageManager.GET_PERMISSIONS) ?: return@withContext emptyList()
        val names = pi.requestedPermissions ?: return@withContext emptyList()
        val flags = pi.requestedPermissionsFlags
        names.mapIndexed { i, n ->
            val granted = flags != null && i < flags.size &&
                flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            PermissionEntry(n, granted)
        }.sortedWith(compareByDescending<PermissionEntry> { it.granted }.thenBy { it.name })
    }

    /** Requires "Usage access" for other apps (Android 8+). Returns null when unavailable. */
    fun sizes(context: Context, pkg: String): AppSizes? {
        if (Build.VERSION.SDK_INT < 26) return null
        return runCatching {
            val ssm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
            val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle())
            AppSizes(st.appBytes, st.dataBytes, st.cacheBytes)
        }.getOrNull()
    }

    /** Usage of the last [days] days (needs "Usage access"). */
    fun usage(context: Context, days: Int = 1): Map<String, UsageEntry> {
        if (!Permissions.hasUsageAccess(context)) return emptyMap()
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val start = end - days * 24L * 3600 * 1000
            usm.queryAndAggregateUsageStats(start, end).mapValues { (_, u) ->
                UsageEntry(u.lastTimeUsed, u.totalTimeInForeground)
            }
        }.getOrDefault(emptyMap())
    }

    /** Packages with running services (only visible to third-party apps before Android 8). */
    @Suppress("DEPRECATION")
    fun runningServicePackages(context: Context): Set<String> {
        if (Build.VERSION.SDK_INT >= 26) return emptySet()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return runCatching { am.getRunningServices(500).map { it.service.packageName }.toSet() }
            .getOrDefault(emptySet())
    }

    /** Copies base.apk to Download/AndroidManager. Returns a readable target path or null. */
    suspend fun exportApk(context: Context, app: AppEntry): String? = withContext(Dispatchers.IO) {
        val src = File(app.sourceDir)
        if (!src.canRead()) return@withContext null
        val name = "${app.label.replace(Regex("[^\\p{L}\\p{N}._-]+"), "_")}_${app.versionName}.apk"
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AndroidManager")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                context.contentResolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } }
                "Download/AndroidManager/$name"
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AndroidManager")
                dir.mkdirs()
                val dst = File(dir, name)
                src.copyTo(dst, overwrite = true)
                dst.absolutePath
            }
        }.getOrNull()
    }
}

/** Small in-memory cache of app icons as Compose bitmaps. */
object IconCache {
    private val cache = object : LruCache<String, ImageBitmap>(300) {}

    fun peek(pkg: String): ImageBitmap? = cache.get(pkg)

    suspend fun load(context: Context, pkg: String, sizePx: Int): ImageBitmap? {
        cache.get(pkg)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val d = context.packageManager.getApplicationIcon(pkg)
                val bmp = d.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
                cache.put(pkg, bmp)
                bmp
            }.getOrNull()
        }
    }
}
