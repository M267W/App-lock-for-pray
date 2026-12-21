package com.example.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.data.PreferencesStore
import com.example.data.SystemSafetyFilter
import com.example.service.PrayerMonitorService

/**
 * Watches foreground window changes. When a prayer is waiting for confirmation
 * and the user opens a blocked app, immediately shows the full-screen confirmation overlay.
 *
 * Phone, Settings, Emergency apps, Launchers, and Salah Lock itself are ALWAYS excluded.
 */
class AppBlockerAccessibilityService : AccessibilityService() {

    private lateinit var prefs: PreferencesStore
    private lateinit var overlayController: OverlayController
    private var protectedPackages: Set<String> = emptySet()

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PreferencesStore(applicationContext)
        overlayController = OverlayController(applicationContext)
        protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
        PrayerMonitorService.startOrRefresh(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val evt = event ?: return
        if (evt.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            evt.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return

        val pkg = evt.packageName?.toString() ?: return

        // Safety gate: never interfere with Phone, Settings, Emergency, Launcher, or Salah Lock
        if (SystemSafetyFilter.isProtected(pkg, protectedPackages)) {
            return
        }

        val pending = prefs.getPendingPrayerFast()
        if (pending == null) {
            if (overlayController.isShowing()) {
                overlayController.hide()
            }
            return
        }

        val blocked = prefs.getBlockedPackagesFast()
        if (pkg in blocked) {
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
        }
    }

    override fun onInterrupt() {
        // Keep calm and avoid sound/alerts
    }

    override fun onDestroy() {
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
        super.onDestroy()
    }
}
