package com.example.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {

    fun resolveLocale(language: AppLanguage, context: Context? = null): Locale {
        if (language == AppLanguage.SYSTEM) {
            val sysLocale = context?.resources?.configuration?.locales?.get(0) ?: Locale.getDefault()
            return sysLocale
        }
        return when (language) {
            AppLanguage.INDONESIAN -> Locale("in", "ID")
            AppLanguage.ARABIC -> Locale("ar")
            AppLanguage.FRENCH -> Locale("fr")
            AppLanguage.TURKISH -> Locale("tr")
            AppLanguage.URDU -> Locale("ur")
            AppLanguage.SPANISH -> Locale("es")
            AppLanguage.ENGLISH -> Locale("en")
            AppLanguage.SYSTEM -> Locale.getDefault()
        }
    }

    fun isRtl(language: AppLanguage, context: Context? = null): Boolean {
        if (language != AppLanguage.SYSTEM) return language.isRtl
        val code = resolveLocale(language, context).language
        return code == "ar" || code == "ur" || code == "fa" || code == "he"
    }

    fun isArabicScript(language: AppLanguage, context: Context? = null): Boolean {
        if (language != AppLanguage.SYSTEM) return language.isArabicScript
        val code = resolveLocale(language, context).language
        return code == "ar" || code == "ur" || code == "fa"
    }

    fun wrapContext(base: Context, language: AppLanguage): Context {
        val locale = resolveLocale(language, base)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
