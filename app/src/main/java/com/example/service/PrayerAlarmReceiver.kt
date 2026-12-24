package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.blocker.AppBlockerAccessibilityService
import com.example.data.SalahLockRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val repo = SalahLockRepository(appContext)
                val pending = repo.evaluateAndPersistPendingState()
                if (pending != null) {
                    AppBlockerAccessibilityService.evictForegroundIfBlocked(appContext, pending)
                }
                PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
                PrayerMonitorService.startOrRefresh(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
