package com.example.blocker

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build

data class ForegroundApp(
    val packageName: String,
    val className: String,
)

/**
 * Detects the currently active foreground app using UsageStatsManager.
 * No Accessibility Service is used anywhere in the app.
 */
class ForegroundAppDetector(context: Context) {

    private val usageStatsManager =
        context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val ignoredPackageName: String = context.applicationContext.packageName

    private var lastEventTimeMs: Long = 0L
    private var lastForeground: ForegroundApp? = null

    fun clear() {
        lastForeground = null
        lastEventTimeMs = 0L
    }

    fun getForegroundApp(): ForegroundApp? {
        val usm = usageStatsManager ?: return lastForeground
        val now = System.currentTimeMillis()
        val start = if (lastEventTimeMs > 0L) {
            maxOf(now - MAX_INCREMENTAL_LOOKBACK_MS, lastEventTimeMs - OVERLAP_MS)
        } else {
            now - INITIAL_LOOKBACK_MS
        }

        val resumeEventType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }

        val events = runCatching { usm.queryEvents(start, now + EVENT_END_MARGIN_MS) }.getOrNull()
        if (events != null) {
            val event = UsageEvents.Event()
            var latestTime = lastEventTimeMs
            var latestApp: ForegroundApp? = null

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == resumeEventType) {
                    val pkg = event.packageName ?: continue
                    // Never treat Salah Lock's own package as the foreground app.
                    if (pkg == ignoredPackageName) {
                        continue
                    }
                    val cls = event.className.orEmpty()

                    // Ignore transient IME/toast windows so typing doesn't flicker the overlay.
                    if (cls.contains("InputMethod", ignoreCase = true) ||
                        cls.contains("Toast", ignoreCase = true)
                    ) {
                        continue
                    }

                    if (event.timeStamp >= latestTime) {
                        latestTime = event.timeStamp
                        latestApp = ForegroundApp(packageName = pkg, className = cls)
                    }
                }
            }

            if (latestApp != null) {
                lastEventTimeMs = minOf(latestTime, now)
                lastForeground = latestApp
                return latestApp
            }
        }

        // Cold-start fallback if no fresh resume event appeared (e.g., right after reboot or
        // when the user has been sitting inside the same app for a long time).
        if (lastForeground == null) {
            val stats = runCatching {
                usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    now - FALLBACK_STATS_WINDOW_MS,
                    now,
                )
            }.getOrNull()
            val topPkg = stats
                ?.filter {
                    !it.packageName.isNullOrBlank() &&
                        it.packageName != ignoredPackageName &&
                        it.lastTimeUsed > 0L
                }
                ?.maxByOrNull { it.lastTimeUsed }
                ?.packageName
            if (topPkg != null) {
                lastForeground = ForegroundApp(packageName = topPkg, className = "")
            }
        }

        return lastForeground
    }

    companion object {
        private const val INITIAL_LOOKBACK_MS = 10L * 60L * 1000L
        private const val MAX_INCREMENTAL_LOOKBACK_MS = 60L * 1000L
        private const val FALLBACK_STATS_WINDOW_MS = 60L * 60L * 1000L
        private const val OVERLAP_MS = 500L
        private const val EVENT_END_MARGIN_MS = 1_000L
    }
}
