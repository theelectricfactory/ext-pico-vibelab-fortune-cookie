package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.math.Vector3

private const val TAG = "AnimatedTitle"

/** The glTF animation authored into every title model: the letters bobbing, 3 seconds a loop. */
private const val IDLE_ANIMATION = "Idle"

/**
 * A 3D title model, loaded straight from the APK's assets like the trash can: where it lives, what
 * its holder is called, and its scale — uniform, 1 being the size it was modelled at.
 */
internal data class TitleModel(val uri: String, val name: String, val scale: Float)

/**
 * The "Reveal your fortune" title. At scale 1 it is about 66cm wide and 19cm tall — two lines, one
 * letter per node; 0.62 is about 41cm wide. Where it stands is [REVEAL_TITLE_PLACEMENT].
 */
internal val REVEAL_TITLE = TitleModel("asset://models/Reveal_title.glb", "reveal_title", 0.66f)

/**
 * The "Old messages" title, over the fortunes kept. At scale 1 it is about 66cm wide and 15cm tall —
 * one line, one letter per node; 0.42 is about 28cm wide. Where it stands is
 * [OLD_MESSAGES_TITLE_PLACEMENT].
 */
internal val OLD_MESSAGES_TITLE =
    TitleModel("asset://models/OldMessagesTitle.glb", "old_messages_title", 0.42f)

/**
 * A 3D title and its idle animation, playing on a loop until [close].
 *
 * Each model has its origin at its centre, facing +Z. Where each stands is in `Layout.kt`.
 *
 * **The model hangs inside a holder, and the holder is what gets placed** — [entity] — so placement
 * and scale never wipe the transform the model was exported with.
 *
 * The animation keys each letter's transform rather than a skeleton. Like [CookieCrack], skinned
 * meshes are tried first and then every entity in the model; if nothing is found that is logged
 * under [TAG] and the title simply stands still.
 */
internal class AnimatedTitle private constructor(
    val entity: Entity,
    private val playing: List<Pair<AnimationPlaybackController, AnimationResource>>,
) : AutoCloseable {

    /** Stops the idle animation and releases what it holds. The entity itself goes with the scene. */
    @MainThread
    override fun close() {
        playing.forEach { (controller, resource) ->
            controller.close()
            resource.close()
        }
    }

    companion object {
        /** Loads [title] at its scale and starts its idle animation. */
        @MainThread
        suspend fun load(title: TitleModel): AnimatedTitle {
            val model = Entity.loadSuspend(title.uri)
            val holder =
                Entity().apply {
                    // Named so nothing mistakes it for part of the scene or a fortune.
                    setName(title.name)
                    components[TransformComponent::class.java]?.setScaleVector(Vector3(title.scale))
                    addChild(model)
                }
            // Played as authored, which loops; the resource stays open while it plays, as the
            // skeletal-animation docs require, and is closed in [close].
            val playing = model.findIdle().map { (entity, animation) -> entity.playAnimation(animation) to animation }
            if (playing.isEmpty()) {
                Log.w(TAG, "No playable \"$IDLE_ANIMATION\" animation in ${title.uri}; the title stands still")
            }
            return AnimatedTitle(holder, playing)
        }

        private fun Entity.findIdle(): List<Pair<Entity, AnimationResource>> {
            val skinned = findSkinnedMeshEntity().flatMap { it.idle() }
            if (skinned.isNotEmpty()) return skinned
            return subtree().flatMap { it.idle() }
        }

        private fun Entity.idle(): List<Pair<Entity, AnimationResource>> =
            getAnimationResources().filter { it.getName() == IDLE_ANIMATION }.map { this to it }

        private fun Entity.subtree(): List<Entity> = listOf(this) + getChildren().flatMap { it.subtree() }
    }
}
