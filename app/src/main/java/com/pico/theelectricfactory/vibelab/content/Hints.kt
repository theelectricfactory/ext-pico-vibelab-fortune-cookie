package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateMapOf
import com.pico.theelectricfactory.vibelab.R

/**
 * The how-to hints, one per thing the user can do. Each stands by what it explains — see `Layout.kt`.
 *
 * The app cannot tell where the user is looking: in shared space PICO OS reports no head pose
 * (`NOT_IN_FULL_SPACE`) and no eye gaze (`WITHOUT_PERMISSION`), and hover highlights are drawn by the
 * system without telling the app. So each hint comes up when what it explains first becomes possible
 * instead — see [HomeVolume].
 */
internal enum class Hint(internal val key: String, @StringRes internal val text: Int) {
    /** Over the cookie, once it can be opened. Done by opening it. */
    OpenCookie("open_cookie", R.string.hint_open_cookie),

    /** By the bowl, once a fortune is out. Done by throwing one away. */
    Discard("discard", R.string.hint_discard),

    /** Under "Old messages", once a fortune is out. Done by leaving one there. */
    Keep("keep", R.string.hint_keep),
}

/**
 * Which hints are done — their action taken, or closed with their ×. A done hint never shows again,
 * across sessions; one still open when the app closes comes back next time.
 *
 * The first-run introduction is kept here too ([isIntroDone]): it opens by itself until it is closed
 * once, after which only Settings brings it back.
 *
 * Everything here is Compose state: anything reading it follows a hint being done. Main thread only.
 */
internal class HintStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
    private val done = mutableStateMapOf<String, Boolean>().apply {
        (Hint.entries.map { it.key } + INTRO_KEY).forEach { put(it, prefs.getBoolean(it, false)) }
    }

    fun isDone(hint: Hint): Boolean = done[hint.key] == true

    @MainThread
    fun complete(hint: Hint) = complete(hint.key)

    /** Whether the introduction has been closed once, so it no longer opens by itself. */
    val isIntroDone: Boolean
        get() = done[INTRO_KEY] == true

    @MainThread
    fun completeIntro() = complete(INTRO_KEY)

    private fun complete(key: String) {
        if (done[key] == true) return
        done[key] = true
        prefs.edit().putBoolean(key, true).apply()
    }
}

private const val INTRO_KEY = "intro"

private const val PREFS_FILE = "hints"
