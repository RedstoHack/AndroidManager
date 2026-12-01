package com.androidmanager.data

import android.content.Context
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

enum class JunkType { APP_CACHE, TEMP, LOG, THUMBNAILS, APK, EMPTY_DIR, LARGE }

/** [contentsOnly] = delete what is inside the folder but keep the folder itself. */
data class JunkItem(val file: File, val size: Long, val type: JunkType, val contentsOnly: Boolean = false) {
    val path: String get() = file.absolutePath
}

data class ScanProgress(val scannedFiles: Int, val currentPath: String, val found: Long)

object Cleaner {

    private const val LARGE_FILE = 100L * 1024 * 1024
    private const val MAX_DEPTH = 14
    private const val MAX_FILES = 400_000

    private val tempExt = setOf("tmp", "temp", "bak", "old", "chk", "dmp", "part", "crdownload")
    private val logExt = setOf("log", "trace", "logcat")
    private val protectedTopDirs = setOf(
        "android", "dcim", "download", "downloads", "music", "pictures", "movies", "documents",
        "alarms", "notifications", "podcasts", "ringtones", "audiobooks", "recordings"
    )

    fun dirSize(f: File): Long {
        if (!f.exists()) return 0
        if (f.isFile) return f.length()
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(f)
        var guard = 0
        while (stack.isNotEmpty() && guard < 200_000) {
            val cur = stack.removeLast()
            val children = cur.listFiles() ?: continue
            for (c in children) {
                guard++
                if (c.isDirectory) stack.addLast(c) else total += c.length()
            }
        }
        return total
    }

    fun ownCacheSize(context: Context): Long =
        dirSize(context.cacheDir) + (context.externalCacheDir?.let { dirSize(it) } ?: 0L)

    fun clearOwnCache(context: Context): Long {
        val size = ownCacheSize(context)
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        return size
    }

    suspend fun scan(context: Context, onProgress: (ScanProgress) -> Unit): List<JunkItem> = withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory()
        val result = ArrayList<JunkItem>()
        var scanned = 0
        var found = 0L
        val ownPkg = context.packageName

        // 1. External app caches: Android/data/<pkg>/cache (readable on Android 10 and lower)
        if (Build.VERSION.SDK_INT < 30) {
            File(root, "Android/data").listFiles()?.forEach { pkgDir ->
                val cache = File(pkgDir, "cache")
                if (pkgDir.name != ownPkg && cache.isDirectory) {
                    val s = dirSize(cache)
                    if (s > 0) {
                        result += JunkItem(cache, s, JunkType.APP_CACHE, contentsOnly = true); found += s
                    }
                }
            }
        }

        // 2. Walk shared storage
        data class Node(val f: File, val depth: Int)
        val stack = ArrayDeque<Node>()
        stack.addLast(Node(root, 0))
        val emptyDirs = ArrayList<File>()
        while (stack.isNotEmpty() && scanned < MAX_FILES) {
            coroutineContext.ensureActive()
            val (dir, depth) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            if (children.isEmpty() && depth >= 2) {
                emptyDirs += dir
                continue
            }
            for (c in children) {
                scanned++
                val name = c.name
                val lower = name.lowercase()
                if (c.isDirectory) {
                    if (depth == 0 && lower == "android") continue // app-private areas
                    if (lower == ".thumbnails" || lower == ".thumbs" || lower == "thumbnails" && dir.name.equals("DCIM", true)) {
                        val s = dirSize(c)
                        if (s > 0) { result += JunkItem(c, s, JunkType.THUMBNAILS, contentsOnly = true); found += s }
                        continue
                    }
                    if (depth == 0 && lower in protectedTopDirs) {
                        if (depth + 1 <= MAX_DEPTH) stack.addLast(Node(c, depth + 1))
                        continue
                    }
                    if (depth + 1 <= MAX_DEPTH) stack.addLast(Node(c, depth + 1))
                } else {
                    val len = c.length()
                    val ext = lower.substringAfterLast('.', "")
                    val type = when {
                        ext in tempExt || lower.startsWith("~") || lower.endsWith("~") -> JunkType.TEMP
                        ext in logExt -> JunkType.LOG
                        ext == "apk" || ext == "apks" || ext == "xapk" -> JunkType.APK
                        len >= LARGE_FILE -> JunkType.LARGE
                        else -> null
                    }
                    if (type != null) {
                        result += JunkItem(c, len, type)
                        if (type != JunkType.LARGE) found += len
                    }
                }
                if (scanned % 300 == 0) onProgress(ScanProgress(scanned, c.absolutePath.removePrefix(root.absolutePath), found))
            }
        }
        emptyDirs.forEach { result += JunkItem(it, 0, JunkType.EMPTY_DIR) }
        onProgress(ScanProgress(scanned, "", found))
        result.sortedByDescending { it.size }
    }

    suspend fun delete(items: Collection<JunkItem>): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        for (it in items) {
            val f = it.file
            val ok = runCatching {
                when {
                    f.isDirectory && it.contentsOnly -> { f.listFiles()?.forEach { c -> c.deleteRecursively() }; true }
                    f.isDirectory -> f.delete()
                    else -> f.delete()
                }
            }.getOrDefault(false)
            if (ok) freed += it.size
        }
        freed
    }
}
