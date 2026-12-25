package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.salahDataStore by preferencesDataStore(name = "salah_lock_prefs")

class PreferencesStore(private val context: Context) {

    // Fast synchronous mirror used by PrayerMonitorService (UsageStatsManager) on app checks
    private val fastPrefs = context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)

    val settingsFlow: Flow<UserSettings> = context.salahDataStore.data.map { prefs ->
        val onboardingDone = prefs[KEY_ONBOARDING] ?: false
        val languageSelected = prefs[KEY_LANGUAGE_SELECTED] ?: onboardingDone
        UserSettings(
            onboardingCompleted = onboardingDone,
            latitude = prefs[KEY_LAT],
            longitude = prefs[KEY_LNG],
            calcMethod = CalcMethodOption.fromKey(prefs[KEY_CALC_METHOD] ?: CalcMethodOption.MWL.key),
            asrMethod = AsrMethodOption.fromKey(prefs[KEY_ASR_METHOD] ?: AsrMethodOption.SHAFI.key),
            language = AppLanguage.fromCode(prefs[KEY_LANGUAGE] ?: AppLanguage.SYSTEM.code),
            languageSelected = languageSelected,
            theme = AppThemeOption.fromKey(prefs[KEY_THEME] ?: AppThemeOption.GREEN.key),
            trackingStartMillis = prefs[KEY_TRACKING_START] ?: 0L,
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        val now = System.currentTimeMillis()
        context.salahDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING] = completed
            if (completed) {
                prefs[KEY_LANGUAGE_SELECTED] = true
                if ((prefs[KEY_TRACKING_START] ?: 0L) == 0L) {
                    prefs[KEY_TRACKING_START] = now
                }
            }
        }
        if (completed) {
            fastPrefs.edit().apply {
                putBoolean(KEY_LANGUAGE_SELECTED.name, true)
                if (fastPrefs.getLong(KEY_TRACKING_START.name, 0L) == 0L) {
                    putLong(KEY_TRACKING_START.name, now)
                }
            }.apply()
        }
    }

    suspend fun ensureTrackingStarted() {
        val now = System.currentTimeMillis()
        context.salahDataStore.edit { prefs ->
            if ((prefs[KEY_TRACKING_START] ?: 0L) == 0L) {
                prefs[KEY_TRACKING_START] = now
            }
        }
        if (fastPrefs.getLong(KEY_TRACKING_START.name, 0L) == 0L) {
            fastPrefs.edit().putLong(KEY_TRACKING_START.name, now).apply()
        }
    }

    suspend fun saveLocation(latitude: Double, longitude: Double) {
        context.salahDataStore.edit { prefs ->
            prefs[KEY_LAT] = latitude
            prefs[KEY_LNG] = longitude
        }
        fastPrefs.edit()
            .putString(KEY_LAT.name, latitude.toString())
            .putString(KEY_LNG.name, longitude.toString())
            .apply()
    }

    suspend fun setCalcMethod(method: CalcMethodOption) {
        context.salahDataStore.edit { it[KEY_CALC_METHOD] = method.key }
        fastPrefs.edit().putString(KEY_CALC_METHOD.name, method.key).apply()
    }

    suspend fun setAsrMethod(method: AsrMethodOption) {
        context.salahDataStore.edit { it[KEY_ASR_METHOD] = method.key }
        fastPrefs.edit().putString(KEY_ASR_METHOD.name, method.key).apply()
    }

    suspend fun setLanguage(language: AppLanguage, markSelected: Boolean = true) {
        context.salahDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.code
            if (markSelected) {
                prefs[KEY_LANGUAGE_SELECTED] = true
            }
        }
        fastPrefs.edit().apply {
            putString(KEY_LANGUAGE.name, language.code)
            if (markSelected) {
                putBoolean(KEY_LANGUAGE_SELECTED.name, true)
            }
        }.commit()
    }

    suspend fun setTheme(theme: AppThemeOption) {
        context.salahDataStore.edit { it[KEY_THEME] = theme.key }
        fastPrefs.edit().putString(KEY_THEME.name, theme.key).commit()
    }

    // Fast synchronous accessors for PrayerMonitorService & BroadcastReceivers
    fun getLanguageFast(): AppLanguage =
        AppLanguage.fromCode(fastPrefs.getString(KEY_LANGUAGE.name, AppLanguage.SYSTEM.code) ?: AppLanguage.SYSTEM.code)

    fun getLanguageSelectedFast(): Boolean {
        if (fastPrefs.contains(KEY_LANGUAGE_SELECTED.name)) {
            return fastPrefs.getBoolean(KEY_LANGUAGE_SELECTED.name, false)
        }
        // Existing users who already completed onboarding / started tracking skip the first-run picker.
        return fastPrefs.getLong(KEY_TRACKING_START.name, 0L) > 0L
    }

    fun syncLanguageSelectedFast(selected: Boolean) {
        fastPrefs.edit().putBoolean(KEY_LANGUAGE_SELECTED.name, selected).apply()
    }

    fun getThemeFast(): AppThemeOption =
        AppThemeOption.fromKey(fastPrefs.getString(KEY_THEME.name, AppThemeOption.GREEN.key) ?: AppThemeOption.GREEN.key)

    fun saveBlockedPackagesFast(packages: Set<String>) {
        fastPrefs.edit().putStringSet(FAST_BLOCKED_PACKAGES, packages.toSet()).apply()
    }

    fun getBlockedPackagesFast(): Set<String> =
        fastPrefs.getStringSet(FAST_BLOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun savePendingPrayerFast(pending: PendingPrayerState?) {
        fastPrefs.edit().apply {
            if (pending == null) {
                remove(FAST_PENDING_PRAYER)
                remove(FAST_PENDING_DATE)
                remove(FAST_PENDING_TIME)
            } else {
                putString(FAST_PENDING_PRAYER, pending.prayer.key)
                putString(FAST_PENDING_DATE, pending.dateKey)
                putLong(FAST_PENDING_TIME, pending.scheduledTimeMillis)
            }
        }.apply()
    }

    fun getPendingPrayerFast(): PendingPrayerState? {
        val prayerKey = fastPrefs.getString(FAST_PENDING_PRAYER, null) ?: return null
        val dateKey = fastPrefs.getString(FAST_PENDING_DATE, null) ?: return null
        val time = fastPrefs.getLong(FAST_PENDING_TIME, 0L)
        val prayer = DailyPrayer.fromKey(prayerKey) ?: return null
        return PendingPrayerState(prayer, dateKey, time)
    }

    fun markCompletedIdFast(id: String) {
        val current = fastPrefs.getStringSet(FAST_COMPLETED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.add(id)
        // Keep last 40 entries to stay tiny
        val trimmed = if (current.size > 40) current.sorted().takeLast(40).toSet() else current
        fastPrefs.edit().putStringSet(FAST_COMPLETED_IDS, trimmed).apply()
    }

    fun getCompletedIdsFast(): Set<String> =
        fastPrefs.getStringSet(FAST_COMPLETED_IDS, emptySet())?.toSet() ?: emptySet()

    fun syncCompletedIdsFast(ids: Set<String>) {
        val trimmed = if (ids.size > 40) ids.sorted().takeLast(40).toSet() else ids
        fastPrefs.edit().putStringSet(FAST_COMPLETED_IDS, trimmed).apply()
    }

    fun getSettingsFast(): UserSettings {
        val lat = fastPrefs.getString(KEY_LAT.name, null)?.toDoubleOrNull()
        val lng = fastPrefs.getString(KEY_LNG.name, null)?.toDoubleOrNull()
        return UserSettings(
            onboardingCompleted = true,
            latitude = lat,
            longitude = lng,
            calcMethod = CalcMethodOption.fromKey(fastPrefs.getString(KEY_CALC_METHOD.name, CalcMethodOption.MWL.key) ?: CalcMethodOption.MWL.key),
            asrMethod = AsrMethodOption.fromKey(fastPrefs.getString(KEY_ASR_METHOD.name, AsrMethodOption.SHAFI.key) ?: AsrMethodOption.SHAFI.key),
            language = getLanguageFast(),
            languageSelected = getLanguageSelectedFast(),
            theme = getThemeFast(),
            trackingStartMillis = fastPrefs.getLong(KEY_TRACKING_START.name, 0L),
        )
    }

    companion object {
        private const val FAST_PREFS_NAME = "salah_lock_fast_state"
        private const val FAST_BLOCKED_PACKAGES = "blocked_packages"
        private const val FAST_PENDING_PRAYER = "pending_prayer"
        private const val FAST_PENDING_DATE = "pending_date"
        private const val FAST_PENDING_TIME = "pending_time"
        private const val FAST_COMPLETED_IDS = "completed_ids"

        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        private val KEY_LAT = doublePreferencesKey("latitude")
        private val KEY_LNG = doublePreferencesKey("longitude")
        private val KEY_CALC_METHOD = stringPreferencesKey("calc_method")
        private val KEY_ASR_METHOD = stringPreferencesKey("asr_method")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_LANGUAGE_SELECTED = booleanPreferencesKey("language_selected")
        private val KEY_THEME = stringPreferencesKey("theme")
        private val KEY_TRACKING_START = longPreferencesKey("tracking_start_millis")
    }
}
