package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/*
 * The hanging lanterns sway: each rocks a little from where it hangs, side to side and front to
 * back, and turns a touch about its cord — slow, small and out of step, like lanterns in still air.
 *
 * A lantern keeps the transform it was authored with — the models come Z-up, so it carries a turn —
 * and the sway rides on top of it: every frame the authored rotation is turned by the sway, and the
 * lantern is swung round its hanging point rather than its middle.
 */

/**
 * Sets every lantern under [scene] swaying — the same lanterns [lightLanterns] lights. Its hanging
 * point is the top of the lantern, cord and all, measured where it stands now.
 */
@MainThread
internal fun swayLanterns(scene: Entity) {
    val lanterns = mutableListOf<Entity>().also { scene.collectNamed(LANTERN_PREFIX, it) }
    lanterns.forEach { lantern ->
        val parent = lantern.getParent() ?: return@forEach
        val transform = lantern.components[TransformComponent::class.java] ?: return@forEach
        val bounds = lantern.getVisualBounds(relativeTo = parent, recursive = true)
        lantern.components.set(
            LanternSwayComponent().apply {
                basePosition = transform.position
                baseRotation = transform.quaternion
                hangingPoint = Vector3(bounds.center.x, bounds.max.y, bounds.center.z)
                phases = FloatArray(3) { Random.nextFloat() * 2f * PI.toFloat() }
            }
        )
    }
}

/** Where a lantern was authored to hang, the point it swings round, and its own sway phases. */
internal class LanternSwayComponent : Component() {
    var basePosition: Vector3 = Vector3(0f, 0f, 0f)
    var baseRotation: Quat = Quat()
    var hangingPoint: Vector3 = Vector3(0f, 0f, 0f)
    var phases: FloatArray = FloatArray(3)

    override fun clone(): Component =
        LanternSwayComponent().also {
            it.basePosition = basePosition
            it.baseRotation = baseRotation
            it.hangingPoint = hangingPoint
            it.phases = phases.copyOf()
        }
}

/**
 * Sways every lantern: a slow rock about X and about Z, at periods that do not line up so the path
 * never repeats, and a slower turn about Y. All three are applied round the hanging point, on top of
 * the authored rotation — everything is in the lantern's parent's space, where its transform lives.
 *
 * Registered and unregistered by [HomeVolume], like [LanternFlickerSystem].
 */
internal class LanternSwaySystem : EcsSystem() {
    private var time = 0f

    override fun update(context: SceneUpdateContext) {
        time += context.deltaTime
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(LanternSwayComponent::class.java))
            .forEach { entity ->
                val sway = entity.components[LanternSwayComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                val p = sway.phases
                fun wave(seconds: Float, phase: Float) =
                    sin(2f * PI.toFloat() * time / seconds + phase)
                val turn =
                    EulerAngles(
                            pitch = LANTERN_ROCK_DEGREES * wave(LANTERN_ROCK_X_SECONDS, p[0]),
                            yaw = LANTERN_TWIST_DEGREES * wave(LANTERN_TWIST_SECONDS, p[2]),
                            roll = LANTERN_ROCK_DEGREES * wave(LANTERN_ROCK_Z_SECONDS, p[1]),
                        )
                        .toQuat()
                val fromHangingPoint = sway.basePosition - sway.hangingPoint
                transform
                    .setPosition(sway.hangingPoint + turn.rotateVector(fromHangingPoint))
                    .setQuaternion(turn * sway.baseRotation)
            }

        super.update(context)
    }
}

/** How far a lantern rocks either way, front to back and side to side, in degrees. */
private const val LANTERN_ROCK_DEGREES = 1.5f

/** How far it turns either way about its cord, in degrees. */
private const val LANTERN_TWIST_DEGREES = 4f

/** One full rock, front to back and side to side, in seconds — unequal so the path wanders. */
private const val LANTERN_ROCK_X_SECONDS = 3.4f
private const val LANTERN_ROCK_Z_SECONDS = 4.3f

/** One full turn back and forth about the cord, in seconds. */
private const val LANTERN_TWIST_SECONDS = 7.5f
