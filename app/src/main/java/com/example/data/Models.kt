package com.example.data

import androidx.annotation.StringRes
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Madhab
import com.example.R

enum class DailyPrayer(
    val key: String,
    @StringRes val labelRes: Int,
) {
    FAJR("fajr", R.string.prayer_fajr),
    DHUHR("dhuhr", R.string.prayer_dhuhr),
    ASR("asr", R.string.prayer_asr),
    MAGHRIB("maghrib", R.string.prayer_maghrib),
    ISHA("isha", R.string.prayer_isha);

    companion object {
        fun fromKey(key: String): DailyPrayer? = entries.firstOrNull { it.key == key }
    }
}

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val isRtl: Boolean = false,
    val isArabicScript: Boolean = false,
) {
    SYSTEM("system", "System"),
    ARABIC("ar", "العربية", isRtl = true, isArabicScript = true),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français"),
    TURKISH("tr", "Türkçe"),
    URDU("ur", "اردو", isRtl = true, isArabicScript = true),
    INDONESIAN("in", "Bahasa Indonesia"),
    SPANISH("es", "Español");

    companion object {
        fun fromCode(code: String): AppLanguage {
            val normalized = if (code == "id") "in" else code
            return entries.firstOrNull { it.code == normalized } ?: SYSTEM
        }
    }
}

enum class CalcMethodOption(
    val key: String,
    @StringRes val labelRes: Int,
    val adhanMethod: CalculationMethod,
    val customFajrAngle: Double? = null,
    val customIshaAngle: Double? = null,
) {
    MWL("mwl", R.string.method_mwl, CalculationMethod.MUSLIM_WORLD_LEAGUE),
    ISNA("isna", R.string.method_isna, CalculationMethod.NORTH_AMERICA),
    EGYPT("egypt", R.string.method_egypt, CalculationMethod.EGYPTIAN),
    UMM_AL_QURA("umm_al_qura", R.string.method_umm_al_qura, CalculationMethod.UMM_AL_QURA),
    KARACHI("karachi", R.string.method_karachi, CalculationMethod.KARACHI),
    DUBAI("dubai", R.string.method_dubai, CalculationMethod.DUBAI),
    MOONSIGHTING("moonsighting", R.string.method_moonsighting, CalculationMethod.MOON_SIGHTING_COMMITTEE),
    SINGAPORE("singapore", R.string.method_singapore, CalculationMethod.SINGAPORE),
    TURKEY("turkey", R.string.method_turkey, CalculationMethod.OTHER, customFajrAngle = 18.0, customIshaAngle = 17.0),
    KUWAIT("kuwait", R.string.method_kuwait, CalculationMethod.KUWAIT),
    QATAR("qatar", R.string.method_qatar, CalculationMethod.QATAR);

    companion object {
        fun fromKey(key: String): CalcMethodOption =
            entries.firstOrNull { it.key == key } ?: MWL
    }
}

enum class AsrMethodOption(
    val key: String,
    @StringRes val labelRes: Int,
    val madhab: Madhab,
) {
    SHAFI("shafi", R.string.asr_shafi, Madhab.SHAFI),
    HANAFI("hanafi", R.string.asr_hanafi, Madhab.HANAFI);

    companion object {
        fun fromKey(key: String): AsrMethodOption =
            entries.firstOrNull { it.key == key } ?: SHAFI
    }
}

data class PendingPrayerState(
    val prayer: DailyPrayer,
    val dateKey: String,
    val scheduledTimeMillis: Long,
) {
    val uniqueId: String get() = "${dateKey}_${prayer.key}"
}

data class PrayerScheduleItem(
    val prayer: DailyPrayer,
    val dateKey: String,
    val timeMillis: Long,
    val isDone: Boolean,
    val isPending: Boolean,
    val isNext: Boolean,
    val confirmedAtMillis: Long? = null,
)

data class DaySchedule(
    val dateKey: String,
    val sunriseMillis: Long,
    val items: List<PrayerScheduleItem>,
    val nextPrayer: PrayerScheduleItem?,
)

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val isBlocked: Boolean,
)

data class PermissionStatus(
    val hasLocation: Boolean = false,
    val hasOverlay: Boolean = false,
    val hasAccessibility: Boolean = false,
    val hasNotifications: Boolean = true,
    val ignoresBatteryOptimizations: Boolean = false,
) {
    val coreGranted: Boolean
        get() = hasLocation && hasOverlay && hasAccessibility
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val calcMethod: CalcMethodOption = CalcMethodOption.MWL,
    val asrMethod: AsrMethodOption = AsrMethodOption.SHAFI,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val trackingStartMillis: Long = 0L,
) {
    val hasLocation: Boolean
        get() = latitude != null && longitude != null
}
