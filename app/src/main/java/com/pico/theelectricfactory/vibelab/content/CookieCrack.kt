package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.resource.AnimationResource

private const val TAG = "CookieCrack"

/**
 * How fast the crack plays: 1 is as authored, below 1 slower (0.5 takes twice as long), above 1
 * faster. Only the animated crack on a tap is affected — [CookieCrack.showOpen] and
 * [CookieCrack.showClosed] jump straight to a frame.
 */
private const val CRACK_SPEED = 0.6f

/**
 * The cookie breaking open: plays the animation authored into the cookie model, once.
 *
 * Where a loaded model exposes its animation depends on how it was authored. The SDK documents
 * skeletal animation, reached through the model's skinned meshes, so those are tried first. The
 * cookie as first authored instead keys each piece's transform (USD `timeSamples`), which the SDK
 * does not document at all — so if no skinned mesh carries an animation, every entity in the model is
 * asked for its own. What was found is logged under [TAG]: if nothing is, the model needs its
 * animation re-authored in a form the SDK plays (skeletal, or a Spatial Editor Timeline).
 */
internal class CookieCrack(private val cookie: Entity) : AutoCloseable {
    private var playing: List<Pair<AnimationPlaybackController, AnimationResource>> = emptyList()

    /**
     * Plays the crack from its first frame, stopping any earlier one. Returns how long it lasts in
     * seconds — 0 if the model has no animation the SDK can play, so a caller waiting on it goes on
     * straight away.
     */
    @MainThread
    fun play(): Float {
        close()
        val found = findAnimations()
        if (found.isEmpty()) {
            Log.w(TAG, "No playable animation on \"${cookie.getName()}\"; the fortune comes out at once")
            return 0f
        }
        // Skeletal animations loop forever by default, hence `repeat(0)`. The once-only copy is kept
        // open while it plays, as the skeletal-animation docs require, and closed in [close].
        playing =
            found.map { (entity, animation) ->
                val once = animation.repeat(0)
                entity.playAnimation(once).apply { setSpeed(CRACK_SPEED) } to once
            }
        // The authored length, stretched by the speed.
        return playing.maxOf { (controller, _) -> controller.getDuration() } / CRACK_SPEED
    }

    /**
     * Shows the cookie already broken, with nothing to watch: the crack is played and jumped to its
     * last frame. For an app opened while the next fortune is still a while off.
     */
    @MainThread
    fun showOpen() {
        play()
        playing.forEach { (controller, _) -> controller.setTime(controller.getDuration()) }
    }

    /**
     * Shows the cookie whole again, ready for the next fortune: the crack is played, sent back to its
     * first frame and held there.
     */
    @MainThread
    fun showClosed() {
        play()
        playing.forEach { (controller, _) ->
            controller.setTime(0f)
            controller.pause()
        }
    }

    /** Stops the crack and releases what it holds. */
    @MainThread
    override fun close() {
        playing.forEach { (controller, resource) ->
            controller.close()
            resource.close()
        }
        playing = emptyList()
    }

    private fun findAnimations(): List<Pair<Entity, AnimationResource>> {
        val skinned = cookie.findSkinnedMeshEntity().flatMap { it.animations() }
        if (skinned.isNotEmpty()) return skinned
        return cookie.subtree().flatMap { it.animations() }
    }

    private fun Entity.animations(): List<Pair<Entity, AnimationResource>> =
        getAnimationResources().map { this to it }

    private fun Entity.subtree(): List<Entity> = listOf(this) + getChildren().flatMap { it.subtree() }
}
