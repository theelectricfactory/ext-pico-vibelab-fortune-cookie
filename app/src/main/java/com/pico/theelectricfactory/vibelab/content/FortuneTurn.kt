package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.exp
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * What a fortune's turn is made of: its own tilt about Z, fixed when it spawns, and how far across the
 * volume it has to travel to reach the full turn about Y.
 */
internal class FortuneTurnComponent : Component() {
    /** The fortune's own tilt about Z, in degrees — see `spawnFortune`. */
    var tiltDegrees: Float = 0f

    /**
     * How far from the volume's centre, in meters, a fortune has to be to reach the full
     * [FORTUNE_MAX_YAW_DEGREES]. Between there and the centre the turn is proportional.
     */
    var yawRangeMeters: Float = 1f

    override fun clone(): Component =
        FortuneTurnComponent().also {
            it.tiltDegrees = tiltDegrees
            it.yawRangeMeters = yawRangeMeters
        }
}

/**
 * Turns every fortune about Y by where it is across the volume, a little each frame.
 *
 * At the centre a fortune faces straight out; moved right it turns one way and moved left the other,
 * in proportion, up to [FORTUNE_MAX_YAW_DEGREES] at [FortuneTurnComponent.yawRangeMeters] from the
 * centre and no further. Its own tilt about Z rides along unchanged.
 *
 * Read from the fortune's position every frame, so it follows anything that moves it — the float out
 * of the cookie as much as the drag — and the gesture never has to know about it. Per-frame work, so
 * it is an ECS system rather than recomposition.
 *
 * The fortune eases toward the turn rather than snapping to it — exponential smoothing,
 * `1 - exp(-rate * dt)`, so it is frame-rate independent and copes with a target that moves every
 * frame.
 *
 * Must be registered with `System.register(...)` — and unregistered again, since registration is
 * global to the process rather than owned by a scene. [HomeVolume] does both.
 */
internal class FortuneTurnSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val step = 1f - exp(-FORTUNE_TURN_RATE * context.deltaTime)

        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(FortuneTurnComponent::class.java))
            .forEach { entity ->
                val turn = entity.components[FortuneTurnComponent::class.java] ?: return@forEach
                val transform =
                    entity.components[TransformComponent::class.java] ?: return@forEach

                // Where the fortune is across the volume: its position in the topmost entity's
                // frame, which is the volume's own (centred) space.
                val volume = entity.topmost()
                val x = entity.convertPositionTo(Vector3(0f, 0f, 0f), volume).x
                val across = (x / turn.yawRangeMeters).coerceIn(-1f, 1f)
                val inVolume =
                    EulerAngles(
                            yaw = -FORTUNE_MAX_YAW_DEGREES * across,
                            roll = turn.tiltDegrees,
                        )
                        .toQuat()
                // The turn is meant in the volume's frame; the transform is local to the parent,
                // which may itself be turned (the scene is), so it is converted across.
                val target =
                    entity.getParent()?.let { volume.convertRotationTo(inVolume, it) } ?: inVolume

                val here = transform.quaternion
                // `dot` is ±1 for identical rotations; the sign only says which of the two
                // quaternions naming that rotation we hold, so compare its magnitude.
                if (abs(Quat.dot(here, target)) >= FORTUNE_TURN_SETTLED_DOT) {
                    // Settled: land exactly on the target once, then leave it alone.
                    if (here != target) transform.setQuaternion(target)
                } else {
                    transform.setQuaternion(Quat.slerp(here, target, step))
                }
            }

        super.update(context)
    }
}

/** The root of the tree [this] hangs in — its frame is the volume's own, centred space. */
internal fun Entity.topmost(): Entity {
    var node = this
    while (true) node = node.getParent() ?: return node
}

/**
 * The most a fortune turns about Y, in degrees, either way. The sign of the turn is chosen so a
 * fortune on the right turns its face toward the left — toward the middle — and one on the left
 * toward the right; negate [FortuneTurnSystem]'s `yaw` if it should open outward instead.
 */
internal const val FORTUNE_MAX_YAW_DEGREES = 40f

/**
 * How briskly a fortune turns, as the fraction of the remaining angle it closes per second. At 12 it
 * is about 99.5% of the way there after half a second.
 */
private const val FORTUNE_TURN_RATE = 12f

/** Near enough to the target to stop easing and sit exactly on it. ~1.5° of remaining angle. */
private const val FORTUNE_TURN_SETTLED_DOT = 0.99992f
