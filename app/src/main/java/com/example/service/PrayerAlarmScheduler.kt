package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.PrayerCalculator
import com.example.data.PreferencesStore

object PrayerAlarmScheduler {

    private const val REQUEST_CODE_NEXT_PRAYER = 4401

    fun scheduleNextPrayerAlarm(context: Context) {
        val prefs = PreferencesStore(context)
        val settings = prefs.getSettingsFast()
        val lat = settings.latitude ?: return
        val lng = settings.longitude ?: return

        val next = PrayerCalculator.findNextPrayerStart(
            latitude = lat,
            longitude = lng,
            calcMethod = settings.calcMethod,
            asrMethod = settings.asrMethod,
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_PRAYER_STARTED
            putExtra(EXTRA_PRAYER_KEY, next.prayer.key)
            putExtra(EXTRA_DATE_KEY, next.dateKey)
            putExtra(EXTRA_SCHEDULED_TIME, next.scheduledTimeMillis)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_PRAYER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val triggerAt = next.scheduledTimeMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    const val ACTION_PRAYER_STARTED = "com.example.ACTION_PRAYER_STARTED"
    const val EXTRA_PRAYER_KEY = "extra_prayer_key"
    const val EXTRA_DATE_KEY = "extra_date_key"
    const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"
}
