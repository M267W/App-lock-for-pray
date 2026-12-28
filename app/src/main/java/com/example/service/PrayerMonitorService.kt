package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.blocker.AppBlockerAccessibilityService
import com.example.blocker.BlockOverlayActivity
import com.example.blocker.ForegroundAppDetector
import com.example.blocker.OverlayController
import com.example.blocker.PermissionChecker
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.PrayerCalculator
import com.example.data.SalahLockRepository
import com.example.data.SystemSafetyFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Silent persistent foreground service.
 * Tracks prayer start times and cooperates with [AppBlockerAccessibilityService] (instant
 * primary detector) with [ForegroundAppDetector] (UsageStatsManager) as fallback if
 * Accessibility is not yet enabled/connected.
 *
 * - Shares a single [OverlayController] instance with [AppBlockerAccessibilityService].
 * - NEVER requests SMS or POST_NOTIFICATIONS permissions.
 * - NEVER plays any sound, adhan, or vibration.
 * - Survives app restarts and phone reboots via BootReceiver.
 */
class PrayerMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var appMonitorJob: Job? = null
    private lateinit var repository: SalahLockRepository
    private lateinit var overlayController: OverlayController
    private lateinit var foregroundDetector: ForegroundAppDetector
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
                    if (::foregroundDetector.isInitialized) {
                        foregroundDetector.clear()
                    }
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

    override fun onCreate() {
        super.onCreate()
        repository = SalahLockRepository(applicationContext)
        overlayController = OverlayController.getInstance(applicationContext)
        foregroundDetector = ForegroundAppDetector(applicationContext)
        protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
        lastProtectedRefreshMs = System.currentTimeMillis()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        screenInteractive = pm?.isInteractive ?: true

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

        ensureSilentChannel()
        startForegroundSafely(buildSilentNotification(null))
        startMonitoringLoop()
        startForegroundAppMonitorLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        serviceScope.launch {
            repository.syncBlockedPackagesCache()
            val pending = repository.evaluateAndPersistPendingState()
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(applicationContext)
            updateNotification(pending)
            if (pending == null) {
                AppBlockerAccessibilityService.clearEvictionGrace()
                if (overlayController.isShowing()) {
                    overlayController.hide()
                }
            } else if (screenInteractive) {
                AppBlockerAccessibilityService.evictForegroundIfBlocked(applicationContext, pending)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        appMonitorJob?.cancel()
        monitorJob?.cancel()
        if (::overlayController.isInitialized) {
            overlayController.hide()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                val waitMs = runCatching {
                    val pending = repository.evaluateAndPersistPendingState()
                    updateNotification(pending)
                    PrayerAlarmScheduler.scheduleNextPrayerAlarm(applicationContext)
                    if (pending == null) {
                        AppBlockerAccessibilityService.clearEvictionGrace()
                        if (overlayController.isShowing()) {
                            overlayController.hide()
                        }
                        val settings = repository.prefs.getSettingsFast()
                        val lat = settings.latitude
                        val lng = settings.longitude
                        if (lat != null && lng != null) {
                            val next = PrayerCalculator.findNextPrayerStart(
                                lat, lng, settings.calcMethod, settings.asrMethod
                            )
                            (next.scheduledTimeMillis - System.currentTimeMillis()).coerceIn(250L, 10_000L)
                        } else {
                            10_000L
                        }
                    } else {
                        if (screenInteractive) {
                            AppBlockerAccessibilityService.evictForegroundIfBlocked(applicationContext, pending)
                        }
                        10_000L
                    }
                }.getOrDefault(10_000L)
                delay(waitMs)
            }
        }
    }

    private fun startForegroundAppMonitorLoop() {
        appMonitorJob?.cancel()
        appMonitorJob = serviceScope.launch {
            while (isActive) {
                val pending = repository.prefs.getPendingPrayerFast()
                if (pending == null || !screenInteractive) {
                    if (overlayController.isShowing()) {
                        overlayController.hide()
                    }
                    delay(IDLE_POLL_MS)
                    continue
                }

                val now = System.currentTimeMillis()
                if (now - lastProtectedRefreshMs > PROTECTED_REFRESH_MS) {
                    protectedPackages = SystemSafetyFilter.getProtectedPackages(applicationContext)
                    lastProtectedRefreshMs = now
                }

                // When Accessibility Service is connected, it is the single authoritative 0ms detector.
                // Never poll UsageStatsManager concurrently to avoid stale-event flicker races.
                val fgPkg: String? = if (AppBlockerAccessibilityService.isServiceConnected) {
                    AppBlockerAccessibilityService.lastForegroundPackage
                } else if (PermissionChecker.isUsageAccessGranted(applicationContext)) {
                    runCatching { foregroundDetector.getForegroundApp()?.packageName }.getOrNull()
                } else {
                    if (overlayController.isShowing()) {
                        overlayController.hide()
                    }
                    delay(NO_PERMISSION_POLL_MS)
                    continue
                }

                if (fgPkg != null) {
                    if (BlockOverlayActivity.isForeground) {
                        delay(ACTIVE_POLL_MS)
                        continue
                    }

                    val isProtected = SystemSafetyFilter.isProtected(fgPkg, protectedPackages)
                    val blocked = repository.prefs.getBlockedPackagesFast()
                    val isBlockedApp = !isProtected && (fgPkg in blocked)

                    val isCallOrEmergency = SystemSafetyFilter.isCallOrEmergency(fgPkg, applicationContext)
                    val isHome = AppBlockerAccessibilityService.isHomePackage(applicationContext, fgPkg)
                    if (isBlockedApp) {
                        AppBlockerAccessibilityService.evictForegroundIfBlocked(applicationContext, pending)
                    } else if (isCallOrEmergency) {
                        AppBlockerAccessibilityService.clearEvictionGrace()
                        if (overlayController.isShowing()) {
                            overlayController.hide()
                        }
                    } else if (AppBlockerAccessibilityService.isEvictionActive && overlayController.isShowing()) {
                        // Hold the overlay even if the user swiped Home or opened Recents;
                        // only tapping "Go to Home" or "I swear I prayed" inside the overlay exits.
                    } else if (!isHome || now >= AppBlockerAccessibilityService.evictionGraceUntilMs) {
                        AppBlockerAccessibilityService.clearEvictionGrace()
                        if (overlayController.isShowing()) {
                            overlayController.hide()
                        }
                    }
                }

                delay(ACTIVE_POLL_MS)
            }
        }
    }

    private fun startForegroundSafely(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Avoid crashing if OEM denies immediate foreground promotion on boot
        }
    }

    private fun ensureSilentChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val lang = repository.prefs.getLanguageFast()
                val localized = LocaleHelper.wrapContext(applicationContext, lang)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    localized.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = localized.getString(R.string.notif_channel_desc)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    setShowBadge(false)
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun updateNotification(pending: PendingPrayerState?) {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildSilentNotification(pending))
        }
    }

    private fun buildSilentNotification(pending: PendingPrayerState?): Notification {
        val lang = repository.prefs.getLanguageFast()
        val localized = LocaleHelper.wrapContext(applicationContext, lang)
        val locale = LocaleHelper.resolveLocale(lang, applicationContext)

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title: String
        val body: String

        if (pending != null) {
            val prayerName = localized.getString(pending.prayer.labelRes)
            title = localized.getString(R.string.notif_title_blocking, prayerName)
            body = localized.getString(R.string.notif_text_blocking)
        } else {
            val settings = repository.prefs.getSettingsFast()
            val lat = settings.latitude
            val lng = settings.longitude
            title = localized.getString(R.string.notif_title_monitoring)
            body = if (lat != null && lng != null) {
                val next = PrayerCalculator.findNextPrayerStart(
                    lat, lng, settings.calcMethod, settings.asrMethod
                )
                val nextName = localized.getString(next.prayer.labelRes)
                val clock = PrayerCalculator.formatClock(next.scheduledTimeMillis, locale)
                localized.getString(R.string.notif_text_next, nextName, clock)
            } else {
                localized.getString(R.string.notif_text_no_location)
            }
        }

        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "salah_lock_silent_monitor"
        private const val NOTIFICATION_ID = 7001
        private const val ACTIVE_POLL_MS = 150L
        private const val IDLE_POLL_MS = 1_500L
        private const val NO_PERMISSION_POLL_MS = 2_000L
        private const val PROTECTED_REFRESH_MS = 30_000L
        private const val FALLBACK_THROTTLE_MS = 1_500L

        fun startOrRefresh(context: Context) {
            val intent = Intent(context, PrayerMonitorService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Gracefully ignore background start restrictions
            }
        }
    }
}
