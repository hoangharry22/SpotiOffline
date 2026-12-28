package com.spotioffline.core.common.locale

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * The app's own language, apart from the device's.
 *
 * On Android 13 and later it is the system's per-app language, so it is the same choice the system
 * settings offer under the app (declared in `locales_config.xml`) and the system applies it everywhere -
 * screens, notifications, the widget. Before that the choice is stored here and applied to each activity
 * through [wrap].
 */
object AppLanguage {
    /** The languages offered, by tag; an empty tag follows the device. */
    const val SYSTEM = ""
    val SUPPORTED = listOf(SYSTEM, "vi", "en")

    private const val PREFS = "app_language"
    private const val KEY = "tag"

    /** The chosen tag, or [SYSTEM]. */
    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales
                .takeUnless { it.isEmpty }?.get(0)?.language ?: SYSTEM
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM) ?: SYSTEM
        }

    /**
     * Switches to [tag]. On Android 13+ the system recreates the app's activities itself; before that
     * the caller recreates its activity.
     */
    fun set(context: Context, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
        }
    }

    /** Whether [set] needs the caller to recreate its activity. */
    val needsRecreate: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

    /** [base] in the stored language before Android 13; unchanged from then on, where the system applies it. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = current(base).takeIf { it != SYSTEM } ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config)
    }
}
