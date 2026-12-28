package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager

/**
 * Guarantees Phone/Dialer, Contacts, Settings, Emergency apps, Incoming Call UI,
 * System UI, default launchers, package installers, and Salah Lock itself can NEVER
 * be selected or blocked.
 */
object SystemSafetyFilter {

    private val protectedKeywords = listOf(
        "dialer",
        "incallui",
        "incall",
        "telecom",
        "telephony",
        "phone",
        "contacts",
        "emergency",
        "sos",
        "settings",
        "systemui",
        "permissioncontroller",
        "packageinstaller",
        "launcher",
        "inputmethod",
        "safety",
        "cellbroadcast",
    )

    private val exactProtectedPackages = setOf(
        "android",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.settings",
        "com.android.systemui",
        "com.android.dialer",
        "com.android.emergency",
        "com.android.contacts",
        "com.android.incallui",
        "com.google.android.dialer",
        "com.google.android.contacts",
        "com.google.android.apps.safetyhub",
        "com.google.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.app.contacts",
        "com.samsung.android.app.telephonyui",
        "com.samsung.android.emergency",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.huawei.android.launcher",
        "com.oppo.launcher",
    )

    fun getProtectedPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val result = mutableSetOf<String>()
        result.add(context.packageName)
        result.addAll(exactProtectedPackages)

        // Default dialer package from TelecomManager
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        runCatching { telecom?.defaultDialerPackage }.getOrNull()?.let { result.add(it) }

        // All dialer & call handlers
        resolvePackages(pm, Intent(Intent.ACTION_DIAL)).let(result::addAll)
        resolvePackages(pm, Intent(Intent.ACTION_DIAL, Uri.parse("tel:911"))).let(result::addAll)
        resolvePackages(pm, Intent(Intent.ACTION_CALL_BUTTON)).let(result::addAll)

        // Contacts handlers
        val contactsIntent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
        resolvePackages(pm, contactsIntent).let(result::addAll)

        // All home launchers
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        resolvePackages(pm, homeIntent).let(result::addAll)

        // Settings handlers
        resolvePackages(pm, Intent(android.provider.Settings.ACTION_SETTINGS)).let(result::addAll)

        return result
    }

    fun isProtected(packageName: String, protectedSet: Set<String>): Boolean {
        if (packageName.isBlank()) return true
        if (packageName in protectedSet) return true
        val lower = packageName.lowercase()
        return protectedKeywords.any { lower.contains(it) }
    }

    fun isCallOrEmergency(packageName: String, context: Context): Boolean {
        if (packageName.isBlank()) return false
        val lower = packageName.lowercase()
        if (lower.contains("dialer") ||
            lower.contains("incall") ||
            lower.contains("telecom") ||
            lower.contains("telephony") ||
            lower.contains("emergency") ||
            lower.contains("sos") ||
            lower.contains("cellbroadcast") ||
            lower.contains("safetyhub")
        ) {
            return true
        }
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val defaultDialer = runCatching { telecom?.defaultDialerPackage }.getOrNull()
        return defaultDialer != null && packageName == defaultDialer
    }

    fun loadBlockableApps(context: Context, currentlyBlocked: Set<String>): List<InstalledAppItem> {
        val pm = context.packageManager
        val protectedSet = getProtectedPackages(context)
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launchIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launchIntent, 0)
        }

        val seen = mutableSetOf<String>()
        val apps = mutableListOf<InstalledAppItem>()
        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (!seen.add(pkg)) continue
            if (isProtected(pkg, protectedSet)) continue
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            apps.add(
                InstalledAppItem(
                    packageName = pkg,
                    appName = label,
                    isBlocked = pkg in currentlyBlocked,
                )
            )
        }
        return apps.sortedBy { it.appName.lowercase() }
    }

    private fun resolvePackages(pm: PackageManager, intent: Intent): Set<String> {
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return infos.mapNotNull { it.activityInfo?.packageName }.toSet()
    }
}
