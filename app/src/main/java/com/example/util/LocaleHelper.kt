package com.example.util

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import com.example.R
import java.util.Locale

enum class AppLanguage(
    val code: String,
    @StringRes val labelRes: Int,
    @StringRes val subtitleRes: Int
) {
    SYSTEM(
        code = "system",
        labelRes = R.string.lang_system,
        subtitleRes = R.string.lang_system_desc
    ),
    ENGLISH(
        code = "en",
        labelRes = R.string.lang_english,
        subtitleRes = R.string.lang_english_desc
    ),
    TRADITIONAL_CHINESE(
        code = "zh-TW",
        labelRes = R.string.lang_zh_tw,
        subtitleRes = R.string.lang_zh_tw_desc
    );

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

object LocaleHelper {
    private const val PREFS_NAME = "obsidian_journal_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun getSavedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.code))
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .commit()
    }

    fun resolveLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.SYSTEM -> {
            val sysLocales = Resources.getSystem().configuration.locales
            if (sysLocales.isEmpty) Locale.getDefault() else sysLocales[0]
        }
        AppLanguage.ENGLISH -> Locale.ENGLISH
        AppLanguage.TRADITIONAL_CHINESE -> Locale.TRADITIONAL_CHINESE
    }

    fun wrapContext(base: Context): Context {
        val language = getSavedLanguage(base)
        val targetLocale = resolveLocale(language)
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        return base.createConfigurationContext(config)
    }
}
