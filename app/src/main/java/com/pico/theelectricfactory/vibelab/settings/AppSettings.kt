package com.pico.theelectricfactory.vibelab.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** The languages the app's interface comes in. English is the default. */
enum class AppLanguage(internal val code: String, internal val locale: Locale) {
    English("en", Locale.US),
    Chinese("zh", Locale.SIMPLIFIED_CHINESE),
}

/**
 * The user's settings — the interface language, music on or off, sounds on or off — kept between
 * sessions in [SharedPreferences].
 *
 * **Why a process-wide object.** Every value is Compose state, read straight from here. The panels are
 * separate compositions (each `AttachmentPanel`, each fortune's `attachmentPanelComponent`), and
 * snapshot state reaches all of them without threading a CompositionLocal through each; any composable
 * that reads a value recomposes when it changes. That is what makes a language switch instant.
 *
 * **The language is the app's own, not Android's.** Text is looked up through [resources], a
 * [Resources] for the chosen language, rather than through the activity's context: switching it
 * re-reads strings in place without recreating the activity, and leaves the system locale alone.
 *
 * **First launch.** No language saved yet: Chinese if the device is set to Chinese, English otherwise.
 * That first guess is saved too, so changing the device's language later never overrides it — only the
 * Settings panel does.
 *
 * Initialised once, in `SpatialApplication.onCreate`, before anything composes.
 */
object AppSettings {
    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    // Concurrent: the fortune store reads English strings off the main thread while it loads.
    private val resourcesByLanguage = ConcurrentHashMap<AppLanguage, Resources>()

    var language by mutableStateOf(AppLanguage.English)
        private set

    var musicEnabled by mutableStateOf(true)
        private set

    var soundsEnabled by mutableStateOf(true)
        private set

    @MainThread
    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANGUAGE, null)?.let { code -> AppLanguage.entries.find { it.code == code } }
        language = saved ?: deviceLanguage().also { prefs.edit().putString(KEY_LANGUAGE, it.code).apply() }
        musicEnabled = prefs.getBoolean(KEY_MUSIC, true)
        soundsEnabled = prefs.getBoolean(KEY_SOUNDS, true)
    }

    @MainThread
    fun updateLanguage(value: AppLanguage) {
        language = value
        prefs.edit().putString(KEY_LANGUAGE, value.code).apply()
    }

    @MainThread
    fun updateMusic(enabled: Boolean) {
        musicEnabled = enabled
        prefs.edit().putBoolean(KEY_MUSIC, enabled).apply()
    }

    @MainThread
    fun updateSounds(enabled: Boolean) {
        soundsEnabled = enabled
        prefs.edit().putBoolean(KEY_SOUNDS, enabled).apply()
    }

    /** Strings in [language] — not necessarily the current one. Cached, one per language. */
    fun resources(language: AppLanguage): Resources =
        resourcesByLanguage.getOrPut(language) {
            val config = Configuration(appContext.resources.configuration).apply { setLocale(language.locale) }
            appContext.createConfigurationContext(config).resources
        }

    /** Strings in the current language. Reading it from a composable subscribes to language changes. */
    val resources: Resources
        get() = resources(language)

    /** The device's own language, ignoring the app's: any Chinese counts, simplified or not. */
    private fun deviceLanguage(): AppLanguage =
        if (Resources.getSystem().configuration.locales[0].language == "zh") AppLanguage.Chinese
        else AppLanguage.English
}

/** [id] in the app's current language; recomposes the caller when the language changes. */
@Composable
fun localizedString(@StringRes id: Int): String = AppSettings.resources.getString(id)

private const val PREFS_FILE = "settings"
private const val KEY_LANGUAGE = "language"
private const val KEY_MUSIC = "music"
private const val KEY_SOUNDS = "sounds"
