package com.rahuldevmurari.expensepro.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class AppLanguageOption(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String
)

object AppLanguageManager {

    private const val PREFS_NAME = "expensepro_ui_prefs"
    private const val KEY_APP_LANGUAGE = "app_language_code"

    const val LANG_EN = "en"
    const val LANG_HI = "hi"
    const val LANG_GU = "gu"

    val supportedLanguages = listOf(
        AppLanguageOption(LANG_EN, "English", "English"),
        AppLanguageOption(LANG_HI, "हिंदी", "Hindi"),
        AppLanguageOption(LANG_GU, "ગુજરાતી", "Gujarati")
    )

    private val _currentLanguage = MutableStateFlow(LANG_EN)
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    fun getSavedLanguage(context: Context): String {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getString(KEY_APP_LANGUAGE, LANG_EN) ?: LANG_EN
            when (saved) {
                LANG_HI, LANG_GU -> saved
                else -> LANG_EN
            }.also {
                _currentLanguage.value = it
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("AppLanguageManager", "Failed to read saved language; defaulting to English", t)
            _currentLanguage.value = LANG_EN
            LANG_EN
        }
    }

    fun setLanguage(context: Context, languageCode: String, activity: Activity? = null) {
        try {
            val normalized = when (languageCode) {
                LANG_HI, LANG_GU -> languageCode
                else -> LANG_EN
            }
            val previous = getSavedLanguage(context)
            val prefsCtx = context.applicationContext ?: context
            prefsCtx
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_LANGUAGE, normalized)
                .apply()
            _currentLanguage.value = normalized

            val locale = Locale(normalized)
            Locale.setDefault(locale)

            if (activity != null && previous != normalized) {
                applyResourcesLocale(activity, locale)
                activity.recreate()
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("AppLanguageManager", "Failed to update app language", t)
        }
    }

    fun wrapContext(base: Context): Context {
        return try {
            val langCode = getSavedLanguage(base)
            val locale = Locale(langCode)
            Locale.setDefault(locale)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            base.createConfigurationContext(config)
        } catch (t: Throwable) {
            StartupSafety.recordException("AppLanguageManager", "Failed to wrap base context locale; using default context", t)
            base
        }
    }

    @Suppress("DEPRECATION")
    private fun applyResourcesLocale(context: Context, locale: Locale) {
        try {
            val res = context.resources
            val config = Configuration(res.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            res.updateConfiguration(config, res.displayMetrics)
        } catch (t: Throwable) {
            StartupSafety.recordException("AppLanguageManager", "Failed to apply resources locale", t)
        }
    }
}
