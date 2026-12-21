package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.PrayerCalculator
import com.example.data.SalahLockRepository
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
 * NEVER plays any sound, adhan, or vibration.
 */
class PrayerMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private lateinit var repository: SalahLockRepository

    override fun onCreate() {
        super.onCreate()
        repository = SalahLockRepository(applicationContext)
        ensureSilentChannel()
        startForegroundSafely(buildSilentNotification(null))
        startMonitoringLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        serviceScope.launch {
            repository.syncBlockedPackagesCache()
            val pending = repository.evaluateAndPersistPendingState()
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(applicationContext)
            updateNotification(pending)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                runCatching {
                    val pending = repository.evaluateAndPersistPendingState()
                    updateNotification(pending)
                    PrayerAlarmScheduler.scheduleNextPrayerAlarm(applicationContext)
                }
                delay(60_000L)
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

    private fun updateNotification(pending: PendingPrayerState?) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildSilentNotification(pending))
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
