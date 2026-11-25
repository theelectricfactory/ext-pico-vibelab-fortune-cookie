package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity

/**
 * The cookie's two states, and nothing else: **closed and tappable** while a fortune is waiting in
 * it, **open and untouchable** while the next one is still on its way.
 *
 * Open means broken — the crack's last frame — and with no collider, so the controller's ray passes
 * straight through and a tap cannot even reach it. Closed means whole again — the crack's first frame
 * — with its collider back. [HomeVolume] decides which one, from [FortuneStore]'s wait.
 *
 * The collider's size is measured once, here, while the cookie is still whole: measured open, the
 * broken pieces would give a different box.
 *
 * [sparkles] — the glitter that says a fortune is waiting — follows the same two states: shown
 * while closed, fading the moment the cookie opens.
 */
internal class CookieGate(
    private val cookie: Entity,
    private val crack: CookieCrack,
    /** The glitter circling the cookie while a fortune waits — see `SparkleRings.kt`. */
    private val sparkles: Entity? = null,
) {
    private val colliderSize = cookie.visualColliderSize()

    /** What is on screen now: null until the first [sync], so that one always applies. */
    private var shownOpen: Boolean? = null

    /** The cookie has just been tapped: it breaks open, animated, and stops being tappable. */
    @MainThread
    fun openNow() {
        crack.play()
        cookie.makeUninteractable()
        sparkles?.showSparkles(false)
        shownOpen = true
    }

    /**
     * Puts the cookie in the state [open] asks for, if it is not there already — with no animation:
     * broken on the spot, or whole again on the spot. Cheap to call every tick.
     */
    @MainThread
    fun sync(open: Boolean) {
        if (open == shownOpen) return
        if (open) {
            crack.showOpen()
            cookie.makeUninteractable()
        } else {
            crack.showClosed()
            cookie.makeInteractable(colliderSize)
        }
        sparkles?.showSparkles(!open)
        shownOpen = open
    }
}
