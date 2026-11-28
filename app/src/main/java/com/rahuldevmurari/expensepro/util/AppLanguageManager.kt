package com.rahuldevmurari.expensepro.util

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class AppLanguageOption(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String
)

/**
 * Strictly local-only app language manager backed solely by local SharedPreferences.
 * Zero network, Firebase, or Firestore dependencies so language switching is instant
 * and reliable even offline or on weak networks.
 */
object AppLanguageManager {

    private const val TAG = "AppLanguageManager"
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

    @Volatile
    private var cachedLanguage: String? = null

    private val _currentLanguage = MutableStateFlow(LANG_EN)
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    private fun normalize(code: String?): String = when (code?.trim()?.lowercase(Locale.US)) {
        LANG_HI -> LANG_HI
        LANG_GU -> LANG_GU
        else -> LANG_EN
    }

    fun getSavedLanguage(context: Context): String {
        cachedLanguage?.let { cached ->
            if (_currentLanguage.value != cached) {
                _currentLanguage.value = cached
            }
            return cached
        }
        return try {
            val prefsCtx = context.applicationContext ?: context
            val prefs = prefsCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val normalized = normalize(prefs.getString(KEY_APP_LANGUAGE, LANG_EN))
            cachedLanguage = normalized
            _currentLanguage.value = normalized
            normalized
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read saved language from SharedPreferences; defaulting to English", t)
            cachedLanguage = LANG_EN
            _currentLanguage.value = LANG_EN
            LANG_EN
        }
    }

    @SuppressLint("ApplySharedPref")
    fun setLanguage(context: Context, languageCode: String, activity: Activity? = null) {
        try {
            val normalized = normalize(languageCode)
            val previous = getSavedLanguage(context)
            cachedLanguage = normalized
            _currentLanguage.value = normalized

            val prefsCtx = context.applicationContext ?: context
            // Commit synchronously to local SharedPreferences before recreating Activity
            // so attachBaseContext() immediately reads the exact new language with zero race.
            prefsCtx
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_LANGUAGE, normalized)
                .commit()

            val locale = Locale(normalized)
            Locale.setDefault(locale)

            if (activity != null && previous != normalized) {
                applyResourcesLocale(activity, locale)
                activity.recreate()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to update local app language", t)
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
            Log.w(TAG, "Failed to wrap base context locale; using default context", t)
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
            Log.w(TAG, "Failed to apply resources locale", t)
        }
    }
}
