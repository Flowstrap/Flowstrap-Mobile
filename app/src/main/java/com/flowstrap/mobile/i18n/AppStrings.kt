package com.flowstrap.mobile.i18n

import android.content.Context
import androidx.annotation.StringRes

/**
 * Provides locale-aware Android string resources for non-Composable code (ViewModel, repositories,
 * services, and helpers) while gracefully falling back to inline defaults in pure JVM unit tests.
 */
object AppStrings {
    @Volatile
    private var contextRef: Context? = null

    fun initialize(context: Context) {
        val app = context.applicationContext
        val lang = AppLocales.current(app)
        contextRef = AppLocales.localizedContext(app, lang)
    }

    fun updateContext(context: Context) {
        contextRef = context
    }

    fun get(@StringRes id: Int, fallback: String, vararg args: Any?): String {
        val ctx = contextRef ?: return fallback
        return runCatching {
            if (args.isEmpty()) ctx.getString(id) else ctx.getString(id, *args)
        }.getOrDefault(fallback)
    }
}
