package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.random.Random

/**
 * The fortune papers in `app/src/main/assets/models/`, loaded straight from the APK's assets, not a
 * bundle. Each spawn picks one at random. They must all share the rig, the [UNFOLD_ANIMATION] name
 * and roughly the same size, since one collider and one animation lookup serve them all.
 */
private val FORTUNE_MODELS = (1..4).map { "asset://models/fortune$it.glb" }

/** One of [FORTUNE_MODELS], at random — picked once per fortune, then saved with it. */
internal fun randomFortuneModelUri(): String = FORTUNE_MODELS.random()

/**
 * A random tilt about Z within ±[FORTUNE_MAX_TILT_DEGREES], so no two fortunes land quite alike —
 * picked once per fortune, then saved with it.
 */
internal fun randomFortuneTilt(): Float =
    Random.nextFloat() * 2f * FORTUNE_MAX_TILT_DEGREES - FORTUNE_MAX_TILT_DEGREES

/** The glTF animation authored into every one of [FORTUNE_MODELS]. */
private const val UNFOLD_ANIMATION = "Unfold"

/** Seconds the paper takes to float out of the cookie to its resting spot. */
private const val FLOAT_DURATION = 1.5f

/**
 * How high the paper rises above the straight line from the cookie to its resting spot, in meters,
 * at the top of its arc — halfway through the float.
 */
private const val FLOAT_ARC_HEIGHT = 0.12f


/** Each fortune is tilted about Z by a random angle within ± this many degrees when it spawns. */
private const val FORTUNE_MAX_TILT_DEGREES = 8f

/** Covers the paper unfolded (~15 × 4.5 × 1.2 cm, facing +Z), with some margin to grab it by. */
private val FORTUNE_COLLIDER_SIZE = Vector3(0.16f, 0.05f, 0.03f)

private const val TAG = "FortuneModel"

/**
 * Makes [this] tappable and hoverable. An entity is only hit by user input with both a
 * [CollisionComponent] and an [InteractableComponent]; [HoverEffectComponent] adds the highlight.
 * The box is in the entity's own space, so it follows the entity's rotation.
 */
@MainThread
internal fun Entity.makeInteractable(colliderSize: Vector3) {
    components.set(
        CollisionComponent(
            collisionShape = listOf(ShapeResource.createBox(colliderSize)),
            physicsMaterial = PhysicsMaterialResource(),
        )
    )
    components.set(InteractableComponent())
    components.set(HoverEffectComponent())
}

/**
 * Takes away what [makeInteractable] gave: the entity can no longer be hit, tapped or highlighted —
 * as if it had no collider at all.
 */
@MainThread
internal fun Entity.makeUninteractable() {
    components.remove(InteractableComponent::class.java)
    components.remove(CollisionComponent::class.java)
    components.remove(HoverEffectComponent::class.java)
}

/**
 * A collider size, for [makeInteractable], that contains everything visible under [this] — measured,
 * so it follows whatever model is authored into the scene.
 *
 * Measured in the entity's own space, like the box it feeds: the entity's scale then applies to both.
 * `createBox` centres its box on the entity's origin, while a model's geometry need not sit on it, so
 * each half-extent reaches from the origin past the far edge of the visual rather than moving the
 * box. Slightly generous, and it cannot miss. Every side must be greater than zero, hence the floor.
 */
@MainThread
internal fun Entity.visualColliderSize(): Vector3 {
    val bounds = getVisualBounds(relativeTo = this, recursive = true, enabledOnly = true)
    fun side(center: Float, size: Float) = ((kotlin.math.abs(center) + size / 2f) * 2f)
        .coerceAtLeast(MIN_COLLIDER_SIDE)
    return Vector3(
        side(bounds.center.x, bounds.size.x),
        side(bounds.center.y, bounds.size.y),
        side(bounds.center.z, bounds.size.z),
    )
}

/** The thinnest a measured collider may be, in the entity's own units. */
private const val MIN_COLLIDER_SIDE = 0.001f

/**
 * A fortune that has come out of a cookie.
 *
 * [holder] is the parent of everything the fortune is — the paper model and its message — and the
 * one thing that moves: the float-out tweens animate it, and later the user's drag does. The two
 * would write the same transform, so the holder only becomes grabbable in [makeGrabbable], once the
 * float is over.
 *
 * A fortune is created still, folded inside the cookie (see [spawnFortune]); [release] is what sends
 * it on its way. Counted from [release], [openAfterSeconds] is the moment its message is revealed and
 * [landsAfterSeconds] the moment it can be picked up.
 */
internal class Fortune(
    val holder: Entity,
    private val paper: Entity,
    private val start: Vector3,
    private val restPosition: Vector3,
) {
    val openAfterSeconds: Float = 1f

    /** When the float is over, so the drag no longer competes with the tween for the transform. */
    val landsAfterSeconds: Float = FLOAT_DURATION

    private var unfold: PlayingAnimation? = null

    /**
     * Floats the fortune out of the cookie to its resting spot, unfolding on the way. The holder
     * carries the whole fortune — paper and message — so everything under it travels together; the
     * paper itself stays at the holder's origin and only unfolds.
     *
     * The flight is two position tweens played together. One carries the holder from the cookie to
     * the resting spot, easing in and out: slow off the mark, fast in the middle, slow on arrival.
     * The other is **additive** — added on top of the first rather than replacing it — and lifts the
     * holder by [FLOAT_ARC_HEIGHT] and back over the same time, which bends the line into an arc. It
     * plays its half-way up, then `REVERSE`s down: easing out on the way up and, played backwards,
     * in on the way down, so the paper slows at the top of the arc the way a thrown thing does.
     */
    @MainThread
    fun release() {
        holder.playTween(
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindPosition(),
                from = start,
                to = restPosition,
                duration = FLOAT_DURATION,
                easeType = EaseType.EASE_INOUT,
            )
        )
        holder.playTween(
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindPosition(),
                from = Vector3(0f, 0f, 0f),
                to = Vector3(0f, FLOAT_ARC_HEIGHT, 0f),
                duration = FLOAT_DURATION / 2f,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = 1,
                easeType = EaseType.EASE_OUT,
                additive = true,
            )
        )
        unfold = paper.playAnimationOnce(UNFOLD_ANIMATION)
    }

    /**
     * Opens the paper on the spot, with no float and no unfold to watch — for a fortune restored from
     * a previous session, which was already open when it was left. The unfold is played and jumped to
     * its last frame, which is the open pose.
     */
    @MainThread
    fun openAtOnce() {
        unfold = paper.playAnimationOnce(UNFOLD_ANIMATION)?.apply { skipToEnd() }
    }

    /** Burns the paper away in [material] — see [Entity.burnPaper]. False if it could not. */
    @MainThread
    fun burnPaper(material: ShaderGraphMaterial): Boolean = paper.burnPaper(material)

    /** Lets the user grab the fortune. Call once the float-out is over — see [landsAfterSeconds]. */
    @MainThread
    fun makeGrabbable() = holder.makeInteractable(FORTUNE_COLLIDER_SIZE)

    /** Releases the unfold playback and removes the fortune — label included — from the scene. */
    @MainThread
    fun destroy() {
        unfold?.close()
        holder.destroy(true)
    }
}

/** Every fortune's holder is named with this prefix, so a gesture can tell one from the scene. */
internal const val FORTUNE_HOLDER_PREFIX = "fortune_holder_"

/**
 * Where the message sits in the holder's space, in meters — the same for every model. The paper is
 * loaded at the holder's origin, so this is also where the message sits on the open paper: centred,
 * with z the distance in front of it (+Z faces the user). The models are authored so their open face
 * lies behind this plane.
 */
internal val FORTUNE_LABEL_POSITION = Vector3(0f, 0f, 0.007f)

/**
 * Walks up from whatever a ray hit — the paper's mesh, the message panel, or the holder itself — to
 * the fortune's holder, or `null` if the hit was not part of a fortune.
 */
@MainThread
internal fun Entity.fortuneHolder(): Entity? {
    var entity: Entity? = this
    while (entity != null) {
        if (entity.getName().startsWith(FORTUNE_HOLDER_PREFIX)) return entity
        entity = entity.getParent()
    }
    return null
}

/** The id a fortune's holder was created with — it is in the name, see [FORTUNE_HOLDER_PREFIX]. */
internal fun Entity.fortuneId(): Int? = getName().removePrefix(FORTUNE_HOLDER_PREFIX).toIntOrNull()

/**
 * Creates a fortune at [start] (in [parent]'s space): the paper appears there, folded and still — the
 * loader poses it on the first frame of its unfold. A fresh fortune starts inside the cookie and
 * [Fortune.release] floats it out to [restPosition]; one restored from a previous session starts
 * where it was left and is opened with [Fortune.openAtOnce].
 *
 * [modelUri] and [tiltDegrees] are picked once per fortune ([randomFortuneModelUri],
 * [randomFortuneTilt]) and saved with it, so a restored fortune comes back looking the same.
 * [yawRangeMeters] is how far from the volume's centre it reaches its full turn about Y — see
 * [FortuneTurnComponent.yawRangeMeters].
 */
internal suspend fun spawnFortune(
    id: Int,
    modelUri: String,
    tiltDegrees: Float,
    start: Vector3,
    parent: Entity,
    restPosition: Vector3,
    yawRangeMeters: Float,
): Fortune {
    val paper = Entity.loadSuspend(modelUri)

    val holder = Entity()
    holder.setName("$FORTUNE_HOLDER_PREFIX$id")
    // The tilt goes on the holder, so paper and message tilt together.
    holder.components[TransformComponent::class.java]?.apply {
        setPosition(start)
        setEulerAngles(EulerAngles(roll = tiltDegrees))
    }
    // The tilt, and the turn about Y that follows where the fortune is across the volume, are kept up
    // by [FortuneTurnSystem] from here on; the float tweens and the drag only ever write position.
    holder.components.set(
        FortuneTurnComponent().apply {
            this.tiltDegrees = tiltDegrees
            this.yawRangeMeters = yawRangeMeters
        }
    )
    holder.addChild(paper)
    parent.addChild(holder)

    return Fortune(holder, paper, start, restPosition)
}

@MainThread
private fun Entity.playTween(tween: TweenAnimation) {
    AnimationResource.generateWithTweenAnimation(tween).use { playAnimation(it) }
}

/**
 * Plays [animationName] on this model's skinned mesh once, stopping on its last frame.
 *
 * The animation lives on the skinned mesh, not on the root the loader returns, so it is looked up
 * there. Skeletal animations loop forever by default, hence `repeat(0)`. The result must be closed
 * when the model goes away; `null` if the model has no animation by that name.
 */
@MainThread
private fun Entity.playAnimationOnce(animationName: String): PlayingAnimation? {
    val mesh = findSkinnedMeshEntity().firstOrNull()
    val animation = mesh?.getAnimationResources()?.firstOrNull { it.getName() == animationName }
    if (animation == null) {
        val available = mesh?.getAnimationResources()?.map { it.getName() }
        Log.w(TAG, "No animation \"$animationName\" on the skinned mesh; found $available")
        return null
    }
    // The skeletal-animation docs warn against closing a resource that is still playing, so the
    // once-only copy is handed back along with its controller and closed with it.
    val once = animation.repeat(0)
    return PlayingAnimation(mesh.playAnimation(once), once)
}

/** A skeletal animation in progress, and the resource it plays — both released by [close]. */
internal class PlayingAnimation(
    private val controller: AnimationPlaybackController,
    private val resource: AnimationResource,
) : AutoCloseable {
    /** Seconds one play-through lasts. */
    val duration: Float
        @MainThread get() = controller.getDuration()

    /** Jumps to the last frame, where a play-once animation comes to rest. */
    @MainThread
    fun skipToEnd() = controller.setTime(controller.getDuration())

    override fun close() {
        controller.close()
        resource.close()
    }
}
