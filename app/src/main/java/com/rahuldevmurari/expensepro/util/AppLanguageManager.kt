package com.rahuldevmurari.expensepro.util

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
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

    private fun localeForCode(code: String): Locale = when (normalize(code)) {
        LANG_HI -> Locale("hi")
        LANG_GU -> Locale("gu")
        else -> Locale("en")
    }

    fun findActivity(context: Context?): Activity? {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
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

            val locale = localeForCode(normalized)
            applyDefaultLocale(locale)
            applyResourcesLocale(prefsCtx, locale)

            val hostActivity = activity ?: findActivity(context)
            if (hostActivity != null) {
                val activeConfigLang = getConfigLanguage(hostActivity)
                applyResourcesLocale(hostActivity, locale)
                if (previous != normalized || activeConfigLang != normalized) {
                    hostActivity.recreate()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to update local app language", t)
        }
    }

    fun wrapContext(base: Context): Context {
        return try {
            val langCode = getSavedLanguage(base)
            val locale = localeForCode(langCode)
            applyDefaultLocale(locale)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                config.setLocales(LocaleList(locale))
            }
            config.setLayoutDirection(locale)
            base.createConfigurationContext(config)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to wrap base context locale; using default context", t)
            base
        }
    }

    fun ensureActivityLocale(activity: Activity) {
        try {
            val langCode = getSavedLanguage(activity)
            val locale = localeForCode(langCode)
            applyDefaultLocale(locale)
            if (getConfigLanguage(activity) != langCode) {
                applyResourcesLocale(activity, locale)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to ensure activity locale", t)
        }
    }

    private fun applyDefaultLocale(locale: Locale) {
        Locale.setDefault(locale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                LocaleList.setDefault(LocaleList(locale))
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to set default LocaleList", t)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getConfigLanguage(context: Context): String {
        return try {
            val config = context.resources.configuration
            val locale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (!config.locales.isEmpty) config.locales[0] else config.locale
            } else {
                config.locale
            }
            normalize(locale?.language)
        } catch (_: Throwable) {
            LANG_EN
        }
    }

    @Suppress("DEPRECATION")
    private fun applyResourcesLocale(context: Context, locale: Locale) {
        try {
            val res = context.resources
            val config = Configuration(res.configuration)
            config.setLocale(locale)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                config.setLocales(LocaleList(locale))
            }
            config.setLayoutDirection(locale)
            res.updateConfiguration(config, res.displayMetrics)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to apply resources locale", t)
        }
    }
}
