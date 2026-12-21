package com.example.data

import android.content.Context
import com.example.data.db.BlockedAppEntity
import com.example.data.db.PrayerLogEntity
import com.example.data.db.SalahLockDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SalahLockRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao = SalahLockDatabase.getInstance(appContext).dao()
    val prefs = PreferencesStore(appContext)

    val settingsFlow: Flow<UserSettings> = prefs.settingsFlow
    val blockedAppsFlow: Flow<List<BlockedAppEntity>> = dao.observeBlockedApps()
    val blockedPackagesFlow: Flow<Set<String>> = blockedAppsFlow.map { list ->
        list.map { it.packageName }.toSet()
    }
    val recentLogsFlow: Flow<List<PrayerLogEntity>> = dao.observeRecentLogs()

    fun observeLogsForDate(dateKey: String): Flow<List<PrayerLogEntity>> =
        dao.observeLogsForDate(dateKey)

    suspend fun toggleAppBlocked(packageName: String, appName: String, block: Boolean) {
        val protectedSet = SystemSafetyFilter.getProtectedPackages(appContext)
        if (SystemSafetyFilter.isProtected(packageName, protectedSet)) return
        if (block) {
            dao.insertBlockedApp(BlockedAppEntity(packageName = packageName, appName = appName))
        } else {
            dao.deleteBlockedApp(packageName)
        }
        syncBlockedPackagesCache()
    }

    suspend fun clearAllBlockedApps() {
        dao.clearBlockedApps()
        prefs.saveBlockedPackagesFast(emptySet())
    }

    suspend fun syncBlockedPackagesCache(): Set<String> {
        val protectedSet = SystemSafetyFilter.getProtectedPackages(appContext)
        val pkgs = dao.getBlockedPackageNames()
            .filterNot { SystemSafetyFilter.isProtected(it, protectedSet) }
            .toSet()
        prefs.saveBlockedPackagesFast(pkgs)
        return pkgs
    }

    suspend fun syncCompletedIdsCache(): Set<String> {
        val ids = dao.getAllCompletedIds().toSet()
        prefs.syncCompletedIdsFast(ids)
        return ids
    }

    suspend fun confirmPrayer(pending: PendingPrayerState): PendingPrayerState? {
        val now = System.currentTimeMillis()
        val id = pending.uniqueId
        dao.insertPrayerLog(
            PrayerLogEntity(
                id = id,
                dateKey = pending.dateKey,
                prayerKey = pending.prayer.key,
                scheduledTimeMillis = pending.scheduledTimeMillis,
                confirmedAtMillis = now,
            )
        )
        prefs.markCompletedIdFast(id)
        return evaluateAndPersistPendingState()
    }

    suspend fun evaluateAndPersistPendingState(): PendingPrayerState? {
        val settings = prefs.getSettingsFast()
        val lat = settings.latitude
        val lng = settings.longitude
        if (lat == null || lng == null) {
            prefs.savePendingPrayerFast(null)
            return null
        }
        val completedIds = syncCompletedIdsCache()
        val due = PrayerCalculator.findDueUnconfirmedPrayers(
            latitude = lat,
            longitude = lng,
            calcMethod = settings.calcMethod,
            asrMethod = settings.asrMethod,
            trackingStartMillis = settings.trackingStartMillis,
            doneIds = completedIds,
        )
        val nextPending = due.firstOrNull()
        prefs.savePendingPrayerFast(nextPending)
        return nextPending
    }
}
