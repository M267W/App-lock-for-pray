package com.example.blocker

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.PermissionStatus

object PermissionChecker {

    fun checkAll(context: Context): PermissionStatus {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val hasOverlay = Settings.canDrawOverlays(context)
        val hasAccessibility = AppBlockerAccessibilityService.isEnabled(context)
        val hasUsageAccess = isUsageAccessGranted(context)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoresBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        return PermissionStatus(
            hasLocation = hasFine || hasCoarse,
            hasOverlay = hasOverlay,
            hasAccessibility = hasAccessibility,
            hasUsageAccess = hasUsageAccess,
            ignoresBatteryOptimizations = ignoresBattery,
        )
    }

    fun isUsageAccessGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }
}
