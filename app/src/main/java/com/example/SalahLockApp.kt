package com.example

import android.app.Application
import com.example.service.PrayerAlarmScheduler
import com.example.service.PrayerMonitorService

class SalahLockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PrayerAlarmScheduler.scheduleNextPrayerAlarm(this)
        PrayerMonitorService.startOrRefresh(this)
    }
}
