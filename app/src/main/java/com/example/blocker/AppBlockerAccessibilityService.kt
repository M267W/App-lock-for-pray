package com.example.blocker

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.data.SalahLockRepository
import com.example.data.SystemSafetyFilter
import com.example.service.PrayerMonitorService

/**
 * Event-driven Accessibility Service for instant (0ms) foreground app detection.
 *
 * - Ignores Salah Lock's own package so internal transitions never hide the blocking screen.
 * - Ignores transient IME, toast, and System UI chrome overlays so the blocking screen never flickers.
 * - Never blocks Phone/Dialer, Contacts, Settings, System UI, Launcher, incoming calls, or emergency apps.
 * - Shares a single [OverlayController] instance with [PrayerMonitorService] to eliminate double overlays.
 */
class AppBlockerAccessibilityService : AccessibilityService() {

    private lateinit var repository: SalahLockRepository
    private lateinit var overlayController: OverlayController
    private var protectedPackages: Set<String> = emptySet()
    private var lastProtectedRefreshMs: Long = 0L
    private var lastFallbackLaunchMs: Long = 0L
    @Volatile
    private var screenInteractive: Boolean = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    clearLastForeground()
                    if (::overlayController.isInitialized) {
                        overlayController.hide()
                    }
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = true
                    protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
                    lastProtectedRefreshMs = System.currentTimeMillis()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = SalahLockRepository(applicationContext)
        overlayController = OverlayController.getInstance(applicationContext)
        protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
        lastProtectedRefreshMs = System.currentTimeMillis()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        screenInteractive = pm?.isInteractive ?: true
        isServiceConnected = true

        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }
        }

        // Ensure silent prayer monitor service is running alongside Accessibility.
        PrayerMonitorService.startOrRefresh(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        // Ignore Salah Lock's own package completely in foreground detection.
        if (pkg == applicationContext.packageName) return

        val cls = event.className?.toString().orEmpty()

        // Ignore transient IME and toast windows so typing or toasts never flicker the overlay.
        if (cls.contains("InputMethod", ignoreCase = true) ||
            cls.contains("Toast", ignoreCase = true)
        ) {
            return
        }

        // Ignore transient System UI chrome (volume slider, status bar, nav bar, edge hint)
        // so interacting with system chrome never hides/flickers the blocking screen over a blocked app.
        if (pkg == SYSTEM_UI_PACKAGE && isTransientSystemUiWindow(cls)) {
            return
        }

        if (!::repository.isInitialized) {
            repository = SalahLockRepository(applicationContext)
        }
        if (!::overlayController.isInitialized) {
            overlayController = OverlayController.getInstance(applicationContext)
        }

        lastForegroundPackage = pkg

        val now = System.currentTimeMillis()
        if (now - lastProtectedRefreshMs > PROTECTED_REFRESH_MS || protectedPackages.isEmpty()) {
            protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
            lastProtectedRefreshMs = now
        }

        val pending = repository.prefs.getPendingPrayerFast()
        if (pending == null || !screenInteractive) {
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
            return
        }

        val isProtected = SystemSafetyFilter.isProtected(pkg, protectedPackages)
        val blocked = repository.prefs.getBlockedPackagesFast()
        val isBlockedApp = !isProtected && (pkg in blocked)

        if (isBlockedApp) {
            val shownAsOverlay = overlayController.show(pending)
            if (!shownAsOverlay && now - lastFallbackLaunchMs > FALLBACK_THROTTLE_MS) {
                lastFallbackLaunchMs = now
                val fallback = Intent(applicationContext, BlockOverlayActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                }
                runCatching { startActivity(fallback) }
            }
        } else {
            // Remove the blocking screen ONLY after the home screen or a non-blocked app is in foreground.
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
        }
    }

    override fun onInterrupt() {
        // Silent service — nothing to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isServiceConnected = false
        clearLastForeground()
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isServiceConnected = false
        clearLastForeground()
        runCatching { unregisterReceiver(screenReceiver) }
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
        super.onDestroy()
    }

    private fun isTransientSystemUiWindow(className: String): Boolean {
        if (className.isBlank()) return false
        return TRANSIENT_SYSTEM_UI_TOKENS.any { token ->
            className.contains(token, ignoreCase = true)
        }
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val PROTECTED_REFRESH_MS = 30_000L
        private const val FALLBACK_THROTTLE_MS = 1_500L

        private val TRANSIENT_SYSTEM_UI_TOKENS = listOf(
            "VolumeDialog",
            "StatusBar",
            "NavigationBar",
            "ScreenDecor",
            "HeadsUp",
            "PointerLocation",
            "EdgeBackGesture",
            "NotificationShade",
            "PipMenu",
            "Magnification",
            "Assist",
        )

        @Volatile
        var isServiceConnected: Boolean = false
            private set

        @Volatile
        var lastForegroundPackage: String? = null
            private set

        fun clearLastForeground() {
            lastForegroundPackage = null
        }

        fun isEnabled(context: Context): Boolean {
            if (isServiceConnected) return true
            val enabledServices = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                )
            }.getOrNull().orEmpty()
            if (enabledServices.isBlank()) return false
            val serviceName = AppBlockerAccessibilityService::class.java.name
            val expectedFull = "${context.packageName}/$serviceName"
            val expectedShort = "${context.packageName}/.blocker.AppBlockerAccessibilityService"
            return enabledServices.split(':').any { entry ->
                val trimmed = entry.trim()
                trimmed.equals(expectedFull, ignoreCase = true) ||
                    trimmed.equals(expectedShort, ignoreCase = true) ||
                    runCatching {
                        val cn = ComponentName.unflattenFromString(trimmed)
                        cn?.packageName == context.packageName && cn.className == serviceName
                    }.getOrDefault(false)
            }
        }
    }
}
