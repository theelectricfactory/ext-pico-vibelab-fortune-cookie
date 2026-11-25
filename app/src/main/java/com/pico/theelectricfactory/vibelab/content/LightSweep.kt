package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.SpotLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/*
 * Every so often a spotlight sweeps across the scene, left to right, quickly — a glint that runs over
 * the gold titles and stars, like a light passing across a shop window.
 *
 * A real light, so it only shows on what is lit — the titles and stars are; the unlit flames, glitter
 * and lanterns are not. It sits in front of the scene, at the titles' height, shining back into it,
 * and fades in and out at either end of its run rather than appearing at full strength.
 */

/** The sweeping light, in the volume's space: add it to the volume as it is. */
@MainThread
internal fun newLightSweep(): Entity =
    Entity().apply {
        setName(LIGHT_SWEEP_NAME)
        // The light hangs from this entity rather than sitting on it, so it can be switched off
        // between runs without the entity that carries the sweep dropping out of the system's query.
        val light =
            Entity().apply {
                components.set(
                    SpotLightComponent(
                            color = SWEEP_COLOR,
                            intensity = 0f,
                            attenuationRadius = SWEEP_REACH_METERS,
                            innerAngle = SWEEP_INNER_DEGREES,
                            outerAngle = SWEEP_OUTER_DEGREES,
                        )
                        .apply { castsShadowEnabled = false }
                )
                enabled = false
            }
        addChild(light)
        // A spotlight shines down its -Z: from in front of the scene, back into it. Its place and
        // aim are set each run by [LightSweepSystem].
        components[TransformComponent::class.java]
            ?.setPosition(Vector3(SWEEP_FROM_X, SWEEP_HEIGHT, SWEEP_DEPTH))
        components.set(LightSweepComponent().apply { this.light = light })
    }

/**
 * Where the sweep is: how long since the current run began, how long until the next one, and the
 * current run's own path — the height it starts and ends at, and how it is aimed — picked afresh for
 * every run so no two look the same.
 */
internal class LightSweepComponent : Component() {
    var elapsedSeconds: Float = 0f
    var nextRunSeconds: Float = randomGap()
    var fromHeight: Float = SWEEP_HEIGHT
    var toHeight: Float = SWEEP_HEIGHT
    var tiltDownDegrees: Float = SWEEP_TILT_DOWN_DEGREES
    var aimDegrees: Float = 0f

    /** The entity holding the spotlight: enabled only during a run, so it costs nothing between. */
    var light: Entity? = null

    /** Starts a new run, on a new path, and picks how long after it the next one comes. */
    fun startRun() {
        elapsedSeconds = 0f
        nextRunSeconds = SWEEP_SECONDS + randomGap()
        fromHeight = SWEEP_HEIGHT + spread(SWEEP_HEIGHT_VARIES)
        toHeight = SWEEP_HEIGHT + spread(SWEEP_HEIGHT_VARIES)
        tiltDownDegrees = SWEEP_TILT_DOWN_DEGREES + spread(SWEEP_TILT_VARIES_DEGREES)
        aimDegrees = spread(SWEEP_AIM_VARIES_DEGREES)
    }

    override fun clone(): Component =
        LightSweepComponent().also {
            it.elapsedSeconds = elapsedSeconds
            it.nextRunSeconds = nextRunSeconds
            it.fromHeight = fromHeight
            it.toHeight = toHeight
            it.tiltDownDegrees = tiltDownDegrees
            it.aimDegrees = aimDegrees
            it.light = light
        }
}

/** A dark pause between runs, at random within [SWEEP_GAP_MIN_SECONDS]–[SWEEP_GAP_MAX_SECONDS]. */
private fun randomGap() =
    SWEEP_GAP_MIN_SECONDS + Random.nextFloat() * (SWEEP_GAP_MAX_SECONDS - SWEEP_GAP_MIN_SECONDS)

/** A random amount within ±[amount]. */
private fun spread(amount: Float) = (Random.nextFloat() * 2f - 1f) * amount

/**
 * Runs the sweep: for [SWEEP_SECONDS] the light travels from [SWEEP_FROM_X] to [SWEEP_TO_X], easing
 * in and out, its strength rising from nothing and falling back as it goes; then it rests dark for a
 * random while before the next run, which takes a path of its own ([LightSweepComponent.startRun]):
 * a little higher or lower at either end, so it may cross on a slant, and aimed a little differently.
 *
 * Registered and unregistered by [HomeVolume], like [LanternSwaySystem].
 */
internal class LightSweepSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(LightSweepComponent::class.java))
            .forEach { entity ->
                val sweep = entity.components[LightSweepComponent::class.java] ?: return@forEach
                val holder = sweep.light ?: return@forEach
                val light = holder.components[SpotLightComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                sweep.elapsedSeconds += context.deltaTime
                if (sweep.elapsedSeconds >= sweep.nextRunSeconds) sweep.startRun()
                val t = sweep.elapsedSeconds / SWEEP_SECONDS
                if (t >= 1f) {
                    if (holder.enabled) {
                        light.intensity = 0f
                        holder.enabled = false
                    }
                    return@forEach
                }
                if (!holder.enabled) holder.enabled = true
                // Eased: quick through the middle, gentler at the ends.
                val eased = 0.5f - 0.5f * cos(PI.toFloat() * t)
                val x = SWEEP_FROM_X + (SWEEP_TO_X - SWEEP_FROM_X) * eased
                val y = sweep.fromHeight + (sweep.toHeight - sweep.fromHeight) * eased
                transform
                    .setPosition(Vector3(x, y, SWEEP_DEPTH))
                    .setEulerAngles(
                        EulerAngles(pitch = -sweep.tiltDownDegrees, yaw = sweep.aimDegrees)
                    )
                light.intensity = SWEEP_INTENSITY * sin(PI.toFloat() * t)
            }

        super.update(context)
    }
}

/** Named so nothing mistakes it for part of the scene. */
private const val LIGHT_SWEEP_NAME = "light_sweep"

/** The light's colour: a soft warm gold, so it reads as a glint on gold. */
private val SWEEP_COLOR = Color4(1f, 0.82f, 0.6f, 1f)

/** How bright it is at its strongest, in lumens. The scene's own spotlights are 2000, 3m away. */
private const val SWEEP_INTENSITY = 1000f

/** How far the light reaches, in meters. */
private const val SWEEP_REACH_METERS = 2f

/** The cone: full strength within the inner angle, fading to nothing at the outer, in degrees. */
private const val SWEEP_INNER_DEGREES = 8f
private const val SWEEP_OUTER_DEGREES = 18f

/**
 * Where it runs, in meters, in the volume's space (its centre is 0; 1dp is 0.8mm): from well left of
 * the "Reveal your fortune" title to past "Old messages", at their height, in front of the scene.
 */
private const val SWEEP_FROM_X = -0.7f
private const val SWEEP_TO_X = 0.6f
private const val SWEEP_HEIGHT = 0.3f
private const val SWEEP_DEPTH = 0.3f

/** How far it is tipped down, toward the titles and stars a little below it, in degrees. */
private const val SWEEP_TILT_DOWN_DEGREES = 8f

/**
 * How much each run differs from the last, at most either way: the height at each end (meters), the
 * tilt down, and the aim left or right (degrees).
 */
private const val SWEEP_HEIGHT_VARIES = 0.8f
private const val SWEEP_TILT_VARIES_DEGREES = 15f
private const val SWEEP_AIM_VARIES_DEGREES = 18f

/** How long one run across takes, in seconds. */
private const val SWEEP_SECONDS = 0.9f

/** The dark pause between runs, picked at random within this range, in seconds. */
private const val SWEEP_GAP_MIN_SECONDS = 5f
private const val SWEEP_GAP_MAX_SECONDS = 20f
