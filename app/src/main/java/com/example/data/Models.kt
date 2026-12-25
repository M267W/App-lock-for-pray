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

    val displayBadge: String
        get() = if (code == "in") "ID" else code.uppercase()

    companion object {
        val selectableLanguages: List<AppLanguage>
            get() = entries.filter { it != SYSTEM }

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
    val hasUsageAccess: Boolean = false,
    val ignoresBatteryOptimizations: Boolean = false,
) {
    val coreGranted: Boolean
        get() = hasLocation && hasOverlay && hasAccessibility
}

enum class AppThemeOption(
    val key: String,
    @StringRes val labelRes: Int,
    val primaryHex: Long,
    val primaryMidHex: Long,
    val deepHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val surfaceVariantHex: Long,
    val containerHex: Long,
    val outlineHex: Long,
    val inkHex: Long,
    val inkSecondaryHex: Long,
) {
    GREEN(
        key = "green",
        labelRes = R.string.theme_green,
        primaryHex = 0xFF1B4332,
        primaryMidHex = 0xFF2D6A4F,
        deepHex = 0xFF0F291E,
        backgroundHex = 0xFFF1F6F2,
        surfaceHex = 0xFFFAFDFB,
        surfaceVariantHex = 0xFFE3EFE7,
        containerHex = 0xFFD4E8DA,
        outlineHex = 0xFFC2D9C9,
        inkHex = 0xFF11241B,
        inkSecondaryHex = 0xFF425E50,
    ),
    PURPLE(
        key = "purple",
        labelRes = R.string.theme_purple,
        primaryHex = 0xFF5E3A96,
        primaryMidHex = 0xFF7B54B8,
        deepHex = 0xFF331B59,
        backgroundHex = 0xFFF5F1FA,
        surfaceHex = 0xFFFCFAFF,
        surfaceVariantHex = 0xFFECE4F6,
        containerHex = 0xFFE1D4F2,
        outlineHex = 0xFFD0BFE8,
        inkHex = 0xFF211438,
        inkSecondaryHex = 0xFF584873,
    ),
    BLUE(
        key = "blue",
        labelRes = R.string.theme_blue,
        primaryHex = 0xFF1B4F8A,
        primaryMidHex = 0xFF2E6DB3,
        deepHex = 0xFF0D2A4D,
        backgroundHex = 0xFFF0F5FB,
        surfaceHex = 0xFFFAFCFF,
        surfaceVariantHex = 0xFFE1ECF7,
        containerHex = 0xFFD1E2F4,
        outlineHex = 0xFFBDCEE6,
        inkHex = 0xFF0E233D,
        inkSecondaryHex = 0xFF425975,
    ),
    TEAL(
        key = "teal",
        labelRes = R.string.theme_teal,
        primaryHex = 0xFF0E6B6C,
        primaryMidHex = 0xFF1B8A8B,
        deepHex = 0xFF073B3C,
        backgroundHex = 0xFFEFF7F7,
        surfaceHex = 0xFFFAFEFE,
        surfaceVariantHex = 0xFFDFEFEF,
        containerHex = 0xFFCEE6E6,
        outlineHex = 0xFFB8D6D6,
        inkHex = 0xFF0D2B2C,
        inkSecondaryHex = 0xFF3F6162,
    ),
    ORANGE(
        key = "orange",
        labelRes = R.string.theme_orange,
        primaryHex = 0xFFC2571A,
        primaryMidHex = 0xFFDF7330,
        deepHex = 0xFF6B2A06,
        backgroundHex = 0xFFFCF4EE,
        surfaceHex = 0xFFFFFCF9,
        surfaceVariantHex = 0xFFF8E8DC,
        containerHex = 0xFFF5D8C3,
        outlineHex = 0xFFE7C5AA,
        inkHex = 0xFF381A09,
        inkSecondaryHex = 0xFF754E36,
    ),
    DARK_GRAY(
        key = "dark_gray",
        labelRes = R.string.theme_dark_gray,
        primaryHex = 0xFF373C42,
        primaryMidHex = 0xFF50565E,
        deepHex = 0xFF1D2024,
        backgroundHex = 0xFFF1F2F4,
        surfaceHex = 0xFFFCFCFD,
        surfaceVariantHex = 0xFFE4E6EA,
        containerHex = 0xFFD8DCE1,
        outlineHex = 0xFFC5CBD2,
        inkHex = 0xFF1B1E22,
        inkSecondaryHex = 0xFF525861,
    );

    companion object {
        fun fromKey(key: String): AppThemeOption =
            entries.firstOrNull { it.key == key } ?: GREEN
    }
}

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val calcMethod: CalcMethodOption = CalcMethodOption.MWL,
    val asrMethod: AsrMethodOption = AsrMethodOption.SHAFI,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val languageSelected: Boolean = false,
    val theme: AppThemeOption = AppThemeOption.GREEN,
    val trackingStartMillis: Long = 0L,
) {
    val hasLocation: Boolean
        get() = latitude != null && longitude != null
}
