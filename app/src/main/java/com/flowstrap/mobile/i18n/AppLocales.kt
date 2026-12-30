package com.flowstrap.mobile.i18n

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ZH_CN("zh-CN"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.trim().orEmpty().lowercase(Locale.ROOT)
            return when {
                normalized.startsWith("en") -> EN
                normalized.startsWith("zh") -> ZH_CN
                else -> SYSTEM
            }
        }
    }
}

object AppLocales {
    private const val PREFS_NAME = "flowstrap-locale"
    private const val KEY_TAG = "tag"

    fun current(context: Context): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(LocaleManager::class.java)
            val tags = manager?.applicationLocales?.toLanguageTags().orEmpty()
            return AppLanguage.fromTag(tags)
        }
        val tag = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TAG, "")
        return AppLanguage.fromTag(tag)
    }

    fun resolveLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.ZH_CN -> Locale.SIMPLIFIED_CHINESE
        AppLanguage.EN -> Locale.ENGLISH
        AppLanguage.SYSTEM -> {
            val systemLocales = Resources.getSystem().configuration.locales
            if (!systemLocales.isEmpty) systemLocales[0] else Locale.getDefault()
        }
    }

    fun localizedContext(base: Context, language: AppLanguage = current(base)): Context {
        if (language == AppLanguage.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val locale = resolveLocale(language)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    fun wrapContext(base: Context): Context {
        val wrapped = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            base
        } else {
            val lang = current(base)
            if (lang == AppLanguage.SYSTEM) base else localizedContext(base, lang)
        }
        AppStrings.updateContext(wrapped)
        return wrapped
    }

    fun apply(context: Context, language: AppLanguage) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TAG, language.tag)
            .apply()

        val updatedApp = localizedContext(context.applicationContext, language)
        AppStrings.updateContext(updatedApp)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(LocaleManager::class.java)
            val locales = if (language == AppLanguage.SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.tag)
            }
            manager?.applicationLocales = locales
        } else {
            findActivity(context)?.recreate()
        }
    }

    private fun findActivity(context: Context): Activity? {
        var cur: Context? = context
        while (cur is ContextWrapper) {
            if (cur is Activity) return cur
            cur = cur.baseContext
        }
        return null
    }
}
