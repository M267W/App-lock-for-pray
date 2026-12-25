package com.example.ui

import android.app.Application
import android.graphics.drawable.Drawable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.blocker.PermissionChecker
import com.example.data.AppLanguage
import com.example.data.AppThemeOption
import com.example.data.AsrMethodOption
import com.example.data.CalcMethodOption
import com.example.data.DaySchedule
import com.example.data.InstalledAppItem
import com.example.data.LocationHelper
import com.example.data.PendingPrayerState
import com.example.data.PermissionStatus
import com.example.data.PrayerCalculator
import com.example.data.PrayerScheduleItem
import com.example.data.SalahLockRepository
import com.example.data.SystemSafetyFilter
import com.example.data.UserSettings
import com.example.data.db.PrayerLogEntity
import com.example.service.PrayerAlarmScheduler
import com.example.service.PrayerMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

data class MainUiState(
    val loaded: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val permissions: PermissionStatus = PermissionStatus(),
    val daySchedule: DaySchedule? = null,
    val pendingPrayer: PendingPrayerState? = null,
    val nextPrayerStart: PendingPrayerState? = null,
    val installedApps: List<InstalledAppItem> = emptyList(),
    val blockedCount: Int = 0,
    val recentLogs: List<PrayerLogEntity> = emptyList(),
    val searchQuery: String = "",
    val isRefreshingLocation: Boolean = false,
    val isLoadingApps: Boolean = false,
    val showLanguagePicker: Boolean = false,
    val showSetupGuide: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
    val timeZoneId: String = TimeZone.getDefault().id,
    val locationError: Boolean = false,
)

class SalahLockViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = SalahLockRepository(appContext)
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val iconCache = mutableMapOf<String, Drawable?>()

    init {
        observeState()
        startClockTicker()
        refreshPermissions()
        loadInstalledApps()
    }

    private fun observeState() {
        viewModelScope.launch {
            val todayKey = PrayerCalculator.todayDateKey()
            combine(
                repository.settingsFlow,
                repository.blockedPackagesFlow,
                repository.recentLogsFlow,
                repository.observeLogsForDate(todayKey),
            ) { settings, blockedPkgs, recentLogs, todayLogs ->
                Quad(settings, blockedPkgs, recentLogs, todayLogs)
            }.collect { (settings, blockedPkgs, recentLogs, todayLogs) ->
                withContext(Dispatchers.IO) {
                    repository.prefs.saveBlockedPackagesFast(blockedPkgs)
                    if (settings.languageSelected && !repository.prefs.getLanguageSelectedFast()) {
                        repository.prefs.syncLanguageSelectedFast(true)
                    }
                }
                val now = System.currentTimeMillis()
                val (schedule, pending, nextStart) = computeScheduleBundle(
                    settings = settings,
                    allRecentLogs = recentLogs,
                    todayLogs = todayLogs,
                    nowMillis = now,
                )

                val currentApps = _uiState.value.installedApps.map {
                    it.copy(isBlocked = it.packageName in blockedPkgs)
                }

                _uiState.update { prev ->
                    prev.copy(
                        loaded = true,
                        settings = settings,
                        daySchedule = schedule,
                        pendingPrayer = pending,
                        nextPrayerStart = nextStart,
                        installedApps = currentApps,
                        blockedCount = blockedPkgs.size,
                        recentLogs = recentLogs,
                        showLanguagePicker = if (!prev.loaded) !settings.languageSelected else prev.showLanguagePicker,
                        showSetupGuide = if (!prev.loaded) !settings.onboardingCompleted else prev.showSetupGuide,
                        nowMillis = now,
                        timeZoneId = TimeZone.getDefault().id,
                    )
                }
            }
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val now = System.currentTimeMillis()
                val state = _uiState.value
                val (schedule, pending, nextStart) = computeScheduleBundle(
                    settings = state.settings,
                    allRecentLogs = state.recentLogs,
                    todayLogs = state.recentLogs.filter { it.dateKey == PrayerCalculator.todayDateKey(now) },
                    nowMillis = now,
                )
                _uiState.update {
                    it.copy(
                        nowMillis = now,
                        timeZoneId = TimeZone.getDefault().id,
                        daySchedule = schedule,
                        pendingPrayer = pending,
                        nextPrayerStart = nextStart,
                    )
                }
            }
        }
    }

    private suspend fun computeScheduleBundle(
        settings: UserSettings,
        allRecentLogs: List<PrayerLogEntity>,
        todayLogs: List<PrayerLogEntity>,
        nowMillis: Long,
    ): Triple<DaySchedule?, PendingPrayerState?, PendingPrayerState?> {
        val lat = settings.latitude
        val lng = settings.longitude
        if (lat == null || lng == null) {
            repository.prefs.savePendingPrayerFast(null)
            return Triple(null, null, null)
        }

        val tz = TimeZone.getDefault()
        val doneMap = todayLogs.associateBy { it.id }
        val completedIds = withContext(Dispatchers.IO) {
            val allIds = repository.syncCompletedIdsCache()
            allIds + allRecentLogs.map { it.id }
        }

        val dueList = PrayerCalculator.findDueUnconfirmedPrayers(
            latitude = lat,
            longitude = lng,
            calcMethod = settings.calcMethod,
            asrMethod = settings.asrMethod,
            trackingStartMillis = settings.trackingStartMillis,
            doneIds = completedIds,
            nowMillis = nowMillis,
            timeZone = tz,
        )
        val pending = dueList.firstOrNull()
        repository.prefs.savePendingPrayerFast(pending)

        val nextStart = PrayerCalculator.findNextPrayerStart(
            latitude = lat,
            longitude = lng,
            calcMethod = settings.calcMethod,
            asrMethod = settings.asrMethod,
            nowMillis = nowMillis,
            timeZone = tz,
        )

        val today = PrayerCalculator.computeToday(
            latitude = lat,
            longitude = lng,
            calcMethod = settings.calcMethod,
            asrMethod = settings.asrMethod,
            nowMillis = nowMillis,
            timeZone = tz,
        )

        val items = today.obligatoryEntries().map { (prayer, timeMillis) ->
            val id = "${today.dateKey}_${prayer.key}"
            val log = doneMap[id]
            val isPending = pending?.uniqueId == id || dueList.any { it.uniqueId == id }
            val isNext = nextStart.dateKey == today.dateKey && nextStart.prayer == prayer
            PrayerScheduleItem(
                prayer = prayer,
                dateKey = today.dateKey,
                timeMillis = timeMillis,
                isDone = log != null,
                isPending = isPending,
                isNext = isNext,
                confirmedAtMillis = log?.confirmedAtMillis,
            )
        }

        val schedule = DaySchedule(
            dateKey = today.dateKey,
            sunriseMillis = today.sunrise,
            items = items,
            nextPrayer = items.firstOrNull { it.isNext },
        )

        return Triple(schedule, pending, nextStart)
    }

    fun refreshPermissions() {
        val status = PermissionChecker.checkAll(appContext)
        _uiState.update { it.copy(permissions = status) }
        if (status.hasLocation && !_uiState.value.settings.hasLocation) {
            fetchGpsLocation()
        }
    }

    fun fetchGpsLocation() {
        if (_uiState.value.isRefreshingLocation) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingLocation = true, locationError = false) }
            val coords = withContext(Dispatchers.IO) {
                LocationHelper.fetchCurrentLocation(appContext)
            }
            if (coords != null) {
                repository.prefs.saveLocation(coords.first, coords.second)
                repository.prefs.ensureTrackingStarted()
                PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
                PrayerMonitorService.startOrRefresh(appContext)
                _uiState.update { it.copy(isRefreshingLocation = false, locationError = false) }
            } else {
                _uiState.update { it.copy(isRefreshingLocation = false, locationError = true) }
            }
        }
    }

    fun saveManualLocation(latitude: Double, longitude: Double) {
        viewModelScope.launch {
            repository.prefs.saveLocation(latitude, longitude)
            repository.prefs.ensureTrackingStarted()
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
            PrayerMonitorService.startOrRefresh(appContext)
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val blocked = withContext(Dispatchers.IO) {
                repository.syncBlockedPackagesCache()
            }
            val apps = withContext(Dispatchers.IO) {
                SystemSafetyFilter.loadBlockableApps(appContext, blocked)
            }
            _uiState.update {
                it.copy(
                    installedApps = apps,
                    blockedCount = apps.count { app -> app.isBlocked },
                    isLoadingApps = false,
                )
            }
        }
    }

    fun getAppIcon(packageName: String): Drawable? {
        if (iconCache.containsKey(packageName)) return iconCache[packageName]
        val icon = runCatching { appContext.packageManager.getApplicationIcon(packageName) }.getOrNull()
        iconCache[packageName] = icon
        return icon
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleAppBlocked(app: InstalledAppItem, block: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.toggleAppBlocked(app.packageName, app.appName, block)
            }
            PrayerMonitorService.startOrRefresh(appContext)
        }
    }

    fun clearAllBlockedApps() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.clearAllBlockedApps()
            }
            PrayerMonitorService.startOrRefresh(appContext)
        }
    }

    fun confirmPendingPrayer(pending: PendingPrayerState) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.confirmPrayer(pending)
            }
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
            PrayerMonitorService.startOrRefresh(appContext)
        }
    }

    fun setCalcMethod(method: CalcMethodOption) {
        viewModelScope.launch {
            repository.prefs.setCalcMethod(method)
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
            PrayerMonitorService.startOrRefresh(appContext)
        }
    }

    fun setAsrMethod(method: AsrMethodOption) {
        viewModelScope.launch {
            repository.prefs.setAsrMethod(method)
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
            PrayerMonitorService.startOrRefresh(appContext)
        }
    }

    fun setLanguage(language: AppLanguage, onReadyToRecreate: () -> Unit) {
        viewModelScope.launch {
            repository.prefs.setLanguage(language, markSelected = true)
            _uiState.update { prev ->
                prev.copy(
                    settings = prev.settings.copy(language = language, languageSelected = true),
                    showLanguagePicker = false,
                )
            }
            PrayerMonitorService.startOrRefresh(appContext)
            onReadyToRecreate()
        }
    }

    fun setTheme(theme: AppThemeOption) {
        viewModelScope.launch {
            repository.prefs.setTheme(theme)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.prefs.setOnboardingCompleted(true)
            PrayerAlarmScheduler.scheduleNextPrayerAlarm(appContext)
            PrayerMonitorService.startOrRefresh(appContext)
            _uiState.update { it.copy(showSetupGuide = false) }
        }
    }

    fun openSetupGuide() {
        refreshPermissions()
        _uiState.update { it.copy(showSetupGuide = true) }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
