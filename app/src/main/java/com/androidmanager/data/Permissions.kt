package com.androidmanager.data

import android.Manifest
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.androidmanager.service.ForceStopService

object Permissions {

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasStorage(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED

    /** Runtime permissions to request on Android 6–10 (on 11+ "All files access" is used). */
    val legacyStoragePermissions = arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
    )

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (ForceStopService.instance != null) return true
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val cn = ComponentName(context, ForceStopService::class.java)
        return enabled.split(':').any {
            it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true)
        }
    }

    fun appDetailsIntent(pkg: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Starts [intent]; on failure tries [fallbacks] one by one. Returns true if something opened. */
    fun safeStart(context: Context, intent: Intent, vararg fallbacks: Intent): Boolean {
        for (i in listOf(intent) + fallbacks) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    fun openUsageAccess(context: Context): Boolean {
        val withPkg = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
        return safeStart(
            context, withPkg, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            appDetailsIntent(context.packageName)
        )
    }

    fun openAllFilesAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 30) return safeStart(context, appDetailsIntent(context.packageName))
        return safeStart(
            context,
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            appDetailsIntent(context.packageName)
        )
    }

    fun openAccessibility(context: Context): Boolean =
        safeStart(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    fun openAppDetails(context: Context, pkg: String): Boolean =
        safeStart(context, appDetailsIntent(pkg), Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))

    fun openStorageSettings(context: Context): Boolean =
        safeStart(context, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    fun uninstall(context: Context, pkg: String): Boolean {
        @Suppress("DEPRECATION")
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
        return safeStart(context, i, appDetailsIntent(pkg))
    }
}
