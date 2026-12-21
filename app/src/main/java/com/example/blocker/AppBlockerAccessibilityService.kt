package com.example.blocker

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import com.example.data.PreferencesStore
import com.example.data.SystemSafetyFilter
import com.example.service.PrayerMonitorService

/**
 * Watches foreground app changes ONLY via TYPE_WINDOW_STATE_CHANGED.
 * - Shows the blocking overlay ONLY when a selected blocked app is in the foreground.
 * - Immediately hides the overlay whenever the user switches to ANY non-blocked app,
 *   Home launcher, Phone/Dialer, Contacts, Settings, System UI, incoming call, or emergency app.
 * - Also hides on ACTION_SCREEN_OFF so the lock screen is never obstructed.
 */
class AppBlockerAccessibilityService : AccessibilityService() {

    private lateinit var prefs: PreferencesStore
    private lateinit var overlayController: OverlayController
    private var protectedPackages: Set<String> = emptySet()

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                if (::overlayController.isInitialized) {
                    overlayController.hide()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PreferencesStore(applicationContext)
        overlayController = OverlayController(applicationContext)
        protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
        runCatching {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
        PrayerMonitorService.startOrRefresh(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val evt = event ?: return
        if (evt.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = evt.packageName?.toString() ?: return
        val className = evt.className?.toString().orEmpty()

        // Ignore our own overlay window's own state event so it doesn't immediately hide itself.
        if (pkg == applicationContext.packageName &&
            overlayController.isShowing() &&
            !className.contains("MainActivity")
        ) {
            return
        }

        // Ignore transient system IME/toast windows so typing/toasts don't flicker
        if (className.contains("InputMethod", ignoreCase = true) ||
            className.contains("Toast", ignoreCase = true)
        ) {
            return
        }

        val pending = prefs.getPendingPrayerFast()
        if (pending == null) {
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
            return
        }

        // Refresh protected set safely when needed (e.g., if user changes default dialer/launcher)
        val isProtected = SystemSafetyFilter.isProtected(pkg, protectedPackages)
        val blocked = prefs.getBlockedPackagesFast()
        val isBlockedApp = !isProtected && (pkg in blocked)

        if (isBlockedApp) {
            val shownAsOverlay = overlayController.show(pending)
            if (!shownAsOverlay) {
                val fallback = Intent(applicationContext, BlockOverlayActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                }
                runCatching { startActivity(fallback) }
            }
        } else {
            // Foreground app is NOT a blocked app (Home, Phone, Contacts, Settings, System UI,
            // incoming call, emergency app, or any unblocked app) -> hide overlay IMMEDIATELY!
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
        }
    }

    override fun onInterrupt() {
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
        super.onDestroy()
    }
}
