package com.example.blocker

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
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
        val hasAccessibility = isAccessibilityServiceEnabled(context)
        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoresBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        return PermissionStatus(
            hasLocation = hasFine || hasCoarse,
            hasOverlay = hasOverlay,
            hasAccessibility = hasAccessibility,
            hasNotifications = hasNotifications,
            ignoresBatteryOptimizations = ignoresBattery,
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedPkg = context.packageName
        val expectedClass = AppBlockerAccessibilityService::class.java.name
        if (enabledServices.any {
                it.resolveInfo?.serviceInfo?.packageName == expectedPkg &&
                    it.resolveInfo?.serviceInfo?.name == expectedClass
            }
        ) {
            return true
        }
        val flatSetting = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val shortName = "$expectedPkg/.blocker.AppBlockerAccessibilityService"
        val fullName = "$expectedPkg/$expectedClass"
        return flatSetting.split(':').any {
            it.equals(fullName, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
        }
    }
}
