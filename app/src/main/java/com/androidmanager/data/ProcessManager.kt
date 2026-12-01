package com.androidmanager.data

import android.app.ActivityManager
import android.content.Context
import com.androidmanager.service.ForceStopController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class KillResult(val closed: Int, val freedBytes: Long)

/**
 * Without root, Android lets a regular app:
 *  - kill background processes of other apps (KILL_BACKGROUND_PROCESSES);
 *  - force-stop apps only through the system "App info" screen, which we can
 *    automate with our accessibility service (optional, user-enabled).
 */
object ProcessManager {

    /** Non-stopped apps that are not this app (system apps included only if [includeSystem]). */
    fun killCandidates(context: Context, apps: List<AppEntry>, includeSystem: Boolean = false): List<String> =
        apps.filter { !it.stopped && it.packageName != context.packageName && (includeSystem || !it.isSystem || it.isUpdatedSystem) }
            .map { it.packageName }

    suspend fun killBackground(context: Context, packages: Collection<String>): KillResult = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val before = SystemInfo.memory(context).avail
        var n = 0
        packages.filter { it != context.packageName }.forEach {
            runCatching { am.killBackgroundProcesses(it); n++ }
        }
        delay(900) // give the system a moment to reclaim memory
        val after = SystemInfo.memory(context).avail
        KillResult(n, (after - before).coerceAtLeast(0))
    }

    /** Force stop via accessibility automation, or opens App info for the first package. */
    fun forceStop(context: Context, packages: List<String>): Boolean {
        val list = packages.filter { it != context.packageName }
        if (list.isEmpty()) return false
        if (Permissions.isAccessibilityEnabled(context) && ForceStopController.start(context, list)) return true
        Permissions.openAppDetails(context, list.first())
        return false
    }
}
