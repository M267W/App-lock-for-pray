package com.example.blocker

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.data.PendingPrayerState
import com.example.data.SalahLockRepository
import com.example.data.SystemSafetyFilter
import com.example.service.PrayerMonitorService
import java.lang.ref.WeakReference

/**
 * Event-driven Accessibility Service for instant (0ms) foreground app detection and eviction.
 *
 * - Immediately covers a blocked app with the opaque [OverlayController] window and evicts the
 *   blocked app out of the foreground via GLOBAL_ACTION_HOME so it pauses/stops running behind
 *   the blocking screen. Keeps that single overlay window visible with zero second-screen transition.
 * - Falls back to [BlockOverlayActivity] ONLY when Display Over Other Apps permission is missing.
 * - Ignores Salah Lock's own package and transient IME/toast/System UI chrome windows.
 * - Never blocks Phone/Dialer, Contacts, Settings, System UI, Launcher, incoming calls, or emergency apps.
 */
class AppBlockerAccessibilityService : AccessibilityService() {

    private lateinit var repository: SalahLockRepository
    private lateinit var overlayController: OverlayController
    private var protectedPackages: Set<String> = emptySet()
    private var homePackages: Set<String> = emptySet()
    private var lastProtectedRefreshMs: Long = 0L
    @Volatile
    private var screenInteractive: Boolean = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    clearLastForeground()
                    clearEvictionGrace()
                    if (::overlayController.isInitialized) {
                        overlayController.hide()
                    }
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = true
                    refreshProtectedAndHomePackages()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = SalahLockRepository(applicationContext)
        overlayController = OverlayController.getInstance(applicationContext)
        refreshProtectedAndHomePackages()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        screenInteractive = pm?.isInteractive ?: true
        activeInstance = WeakReference(this)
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
        // so interacting with system chrome never hides/flickers the blocking screen.
        if (pkg == SYSTEM_UI_PACKAGE && isTransientSystemUiWindow(cls)) {
            return
        }

        if (!::repository.isInitialized) {
            repository = SalahLockRepository(applicationContext)
        }
        if (!::overlayController.isInitialized) {
            overlayController = OverlayController.getInstance(applicationContext)
        }

        val now = System.currentTimeMillis()
        if (now - lastProtectedRefreshMs > PROTECTED_REFRESH_MS || protectedPackages.isEmpty()) {
            refreshProtectedAndHomePackages()
        }

        lastForegroundPackage = pkg

        val pending = repository.prefs.getPendingPrayerFast()
        if (pending == null || !screenInteractive) {
            clearEvictionGrace()
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
            return
        }

        val isProtected = SystemSafetyFilter.isProtected(pkg, protectedPackages)
        val blocked = repository.prefs.getBlockedPackagesFast()
        val isBlockedApp = !isProtected && (pkg in blocked)

        if (isBlockedApp) {
            evictAndShowBlockingScreen(pending)
        } else {
            val isHomeLauncher = pkg in homePackages || pkg.contains("launcher", ignoreCase = true)
            // Keep the blocking overlay visible over the Home screen we triggered to evict the
            // blocked app, until the user taps "I swear I prayed", taps "Go to Home", or opens
            // a non-blocked app (such as Phone/Dialer or an incoming call).
            if (isHomeLauncher && isEvictionActive && overlayController.isShowing()) {
                return
            }
            clearEvictionGrace()
            // Non-blocked app, Phone/Dialer, Settings, incoming call, emergency app, or Home without active eviction.
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
        }
    }

    fun evictAndShowBlockingScreen(pending: PendingPrayerState) {
        if (!::overlayController.isInitialized) {
            overlayController = OverlayController.getInstance(applicationContext)
        }
        val now = System.currentTimeMillis()
        // If our blocking screen is already visible, never re-evict or rebuild it.
        if (BlockOverlayActivity.isForeground) return
        if (overlayController.isShowing() && isEvictionActive) {
            overlayController.show(pending)
            return
        }
        if (now - lastEvictLaunchMs < EVICT_THROTTLE_MS) {
            overlayController.show(pending)
            return
        }
        lastEvictLaunchMs = now

        // 1. Cover screen immediately with the single opaque overlay so the blocked app is never visible.
        val overlayShown = overlayController.show(pending)
        if (overlayShown) {
            isEvictionActive = true
        }
        // 2. Push the blocked app out of the foreground immediately (pauses/stops its Activity).
        val wentHome = runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)
        if (!wentHome) {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { startActivity(homeIntent) }
        }
        // 3. Only launch BlockOverlayActivity as a fallback when overlay permission is missing.
        // Never replace the OverlayController window with a second screen.
        if (!overlayShown) {
            evictionGraceUntilMs = now + EVICTION_GRACE_MS
            scheduleBlockActivityLaunch(applicationContext)
        }
    }

    private fun refreshProtectedAndHomePackages() {
        protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        homePackages = infos.mapNotNull { it.activityInfo?.packageName }.toSet()
        lastProtectedRefreshMs = System.currentTimeMillis()
    }

    override fun onInterrupt() {
        // Silent service — nothing to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isServiceConnected = false
        activeInstance = null
        clearLastForeground()
        clearEvictionGrace()
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isServiceConnected = false
        activeInstance = null
        clearLastForeground()
        clearEvictionGrace()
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
        private const val EVICT_THROTTLE_MS = 450L
        private const val EVICTION_GRACE_MS = 1_500L
        private const val LAUNCH_AFTER_HOME_DELAY_MS = 180L

        private val mainHandler = Handler(Looper.getMainLooper())
        @Volatile
        private var pendingLaunchRunnable: Runnable? = null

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
        private var activeInstance: WeakReference<AppBlockerAccessibilityService>? = null

        @Volatile
        var isServiceConnected: Boolean = false
            private set

        @Volatile
        var lastForegroundPackage: String? = null
            private set

        @Volatile
        var evictionGraceUntilMs: Long = 0L
            private set

        @Volatile
        var isEvictionActive: Boolean = false
            private set

        @Volatile
        private var lastEvictLaunchMs: Long = 0L

        fun clearLastForeground() {
            lastForegroundPackage = null
        }

        fun clearEvictionGrace() {
            isEvictionActive = false
            evictionGraceUntilMs = 0L
            cancelPendingLaunch()
        }

        private fun cancelPendingLaunch() {
            val r = pendingLaunchRunnable ?: return
            pendingLaunchRunnable = null
            mainHandler.removeCallbacks(r)
        }

        private fun scheduleBlockActivityLaunch(appCtx: Context) {
            cancelPendingLaunch()
            val runnable = Runnable {
                pendingLaunchRunnable = null
                if (BlockOverlayActivity.isForeground) return@Runnable
                val pending = SalahLockRepository(appCtx).prefs.getPendingPrayerFast() ?: return@Runnable
                if (System.currentTimeMillis() > evictionGraceUntilMs) return@Runnable
                // Ensure we still have the active pending prayer before presenting the blocking screen.
                if (pending.uniqueId.isNotBlank()) {
                    runCatching { appCtx.startActivity(BlockOverlayActivity.launchIntent(appCtx)) }
                }
            }
            pendingLaunchRunnable = runnable
            mainHandler.postDelayed(runnable, LAUNCH_AFTER_HOME_DELAY_MS)
        }

        /**
         * Called when a prayer time starts while the user may already be inside a blocked app.
         * Uses the connected Accessibility Service (with GLOBAL_ACTION_HOME eviction) or falls
         * back to UsageStats/HOME intent + BlockOverlayActivity.
         */
        fun evictForegroundIfBlocked(context: Context, pending: PendingPrayerState) {
            if (BlockOverlayActivity.isForeground) return
            val appCtx = context.applicationContext
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) return

            val prefs = SalahLockRepository(appCtx).prefs
            val blocked = prefs.getBlockedPackagesFast()
            if (blocked.isEmpty()) return

            val protectedSet = SystemSafetyFilter.getProtectedPackages(appCtx)
            val currentPkg: String = (if (isServiceConnected) {
                lastForegroundPackage
            } else if (PermissionChecker.isUsageAccessGranted(appCtx)) {
                runCatching { ForegroundAppDetector(appCtx).getForegroundApp()?.packageName }.getOrNull()
            } else {
                null
            }) ?: return

            if (currentPkg == appCtx.packageName) return
            if (SystemSafetyFilter.isProtected(currentPkg, protectedSet)) return
            if (currentPkg !in blocked) return

            val service = activeInstance?.get()
            if (service != null && isServiceConnected) {
                service.evictAndShowBlockingScreen(pending)
            } else {
                val overlay = OverlayController.getInstance(appCtx)
                if (overlay.isShowing() && isEvictionActive) {
                    overlay.show(pending)
                    return
                }
                val now = System.currentTimeMillis()
                if (now - lastEvictLaunchMs < EVICT_THROTTLE_MS) return
                lastEvictLaunchMs = now

                val overlayShown = overlay.show(pending)
                if (overlayShown) {
                    isEvictionActive = true
                }
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { appCtx.startActivity(homeIntent) }
                if (!overlayShown) {
                    evictionGraceUntilMs = now + EVICTION_GRACE_MS
                    scheduleBlockActivityLaunch(appCtx)
                }
            }
        }

        @Volatile
        private var cachedHomePackages: Set<String> = emptySet()

        fun isHomePackage(context: Context, pkg: String): Boolean {
            if (pkg.contains("launcher", ignoreCase = true)) return true
            if (cachedHomePackages.isEmpty()) {
                val pm = context.packageManager
                val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(
                        homeIntent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                }
                cachedHomePackages = infos.mapNotNull { it.activityInfo?.packageName }.toSet()
            }
            return pkg in cachedHomePackages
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
