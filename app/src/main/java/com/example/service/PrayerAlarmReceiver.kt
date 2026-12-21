package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.SalahLockRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SalahLockRepository(context.applicationContext)
                repo.evaluateAndPersistPendingState()
                PrayerAlarmScheduler.scheduleNextPrayerAlarm(context.applicationContext)
                PrayerMonitorService.startOrRefresh(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
