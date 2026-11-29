package com.jarvis.assistant

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Gives new installations a Russian interface by default.
 *
 * The locale is stored by AppCompat and can later be changed by the user through
 * Android's per-app language settings. Existing explicit language choices are preserved.
 */
object AppLanguage {
    fun ensureDefaultRussian(context: android.content.Context) {
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ru"))
        }
    }
}
