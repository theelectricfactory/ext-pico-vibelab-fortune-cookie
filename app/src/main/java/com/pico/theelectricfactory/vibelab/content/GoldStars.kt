package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/** The gold star model, loaded straight from the APK's assets like the trash can. */
private const val GOLD_STAR_MODEL = "asset://models/gold_star.glb"

/**
 * Loads one gold star per entry of [scales], each at its scale, uniform — 1 is the size it was
 * modelled at, about 18cm tall. Where each star stands, and how big it is, is [GOLD_STARS], in
 * `Layout.kt`.
 *
 * The model is modelled **facing +X** (it is thin along X). Each transform has its own entity,
 * outermost first, so no two writers share one:
 * - the **holder** — what is returned: placement writes its position and turn;
 * - the **drift** — glides forward and back along the holder's Z ([StarDriftComponent]), and carries
 *   [scale], grown from 0 when the star appears ([EaseScaleComponent]). The drift moves the entity
 *   that is scaled, not one under it, so it is the same distance whatever size the star is;
 * - the **twinkle** — pops and spins now and then ([StarTwinkleComponent]), as a factor of the
 *   drift's scale, so a twinkle looks the same on a big star and a small one;
 * - the **facing** — turns the model by [GOLD_STAR_MODEL_YAW_DEGREES] to face the user, so the
 *   twinkle's roll above it spins the star about its own face.
 */
internal suspend fun loadGoldStars(scales: List<Float>): List<Entity> {
    if (scales.isEmpty()) return emptyList()
    // Loaded once; every other star is a clone sharing its meshes, textures and materials, rather
    // than a fresh copy of the 11MB model each.
    suspend fun load() =
        Entity.loadSuspend(GOLD_STAR_MODEL).apply { brightenEmissive(GOLD_STAR_EMISSIVE) }
    val model = load()
    val models =
        listOf(model) +
            List(scales.size - 1) {
                // Should a clone fail, that star is loaded on its own instead.
                model.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true))
                    ?: load()
            }
    return scales.zip(models) { scale, star -> newGoldStar(star, scale) }
}

private fun newGoldStar(model: Entity, scale: Float): Entity {
    val facing =
        Entity().apply {
            components[TransformComponent::class.java]
                ?.setEulerAngles(EulerAngles(yaw = GOLD_STAR_MODEL_YAW_DEGREES))
            addChild(model)
        }
    val twinkle =
        Entity().apply {
            components.set(StarTwinkleComponent.random())
            addChild(facing)
        }
    val drift =
        Entity().apply {
            // Appears from nothing: starts at 0 and [EaseScaleSystem] grows it to [scale].
            components[TransformComponent::class.java]?.setScaleVector(Vector3(0f))
            components.set(
                EaseScaleComponent().apply {
                    unit = scale
                    target = 1f
                }
            )
            components.set(StarDriftComponent.random())
            addChild(twinkle)
        }
    return Entity().apply {
        setName(GOLD_STAR_NAME)
        addChild(drift)
    }
}

/**
 * A star's idle drift, over and over: it glides forward (+Z, toward where it faces), slows to a stop,
 * rests there a moment, glides back to where it stands, slows to a stop, rests, and again. Every leg
 * takes a fresh random time — gliding between [STAR_DRIFT_SECONDS_MIN] and [STAR_DRIFT_SECONDS_MAX],
 * resting between [STAR_DRIFT_REST_SECONDS_MIN] and [STAR_DRIFT_REST_SECONDS_MAX] — and each star
 * glides its own distance, so they never move in step.
 *
 * Advanced by [StarDriftSystem]; nothing else writes the drift entity's position.
 */
internal class StarDriftComponent : Component() {
    /** How far forward the star glides, in meters. */
    var distance: Float = 0f
    var phase: StarDriftPhase = StarDriftPhase.REST_BACK
    var phaseSeconds: Float = 1f
    var elapsed: Float = 0f

    /** How far forward the star is right now, in meters. */
    fun offset(): Float {
        val t = (elapsed / phaseSeconds).coerceIn(0f, 1f)
        // Sine ease in and out: sets off slowly, fastest halfway, slows to a stop.
        val eased = (1f - cos(PI.toFloat() * t)) / 2f
        return when (phase) {
            StarDriftPhase.FORWARD -> distance * eased
            StarDriftPhase.REST_FRONT -> distance
            StarDriftPhase.BACK -> distance * (1f - eased)
            StarDriftPhase.REST_BACK -> 0f
        }
    }

    /** Moves on to the next leg, with a new random length. */
    fun advance() {
        phase = phase.next()
        phaseSeconds = phase.randomSeconds()
        elapsed = 0f
    }

    override fun clone(): Component =
        StarDriftComponent().also {
            it.distance = distance
            it.phase = phase
            it.phaseSeconds = phaseSeconds
            it.elapsed = elapsed
        }

    companion object {
        /** Starts at a random point of a random leg, so stars loaded together are out of step. */
        fun random(): StarDriftComponent =
            StarDriftComponent().apply {
                distance = randomBetween(STAR_DRIFT_DISTANCE_MIN, STAR_DRIFT_DISTANCE_MAX)
                phase = StarDriftPhase.entries.random()
                phaseSeconds = phase.randomSeconds()
                elapsed = Random.nextFloat() * phaseSeconds
            }
    }
}

internal enum class StarDriftPhase {
    FORWARD,
    REST_FRONT,
    BACK,
    REST_BACK;

    fun next(): StarDriftPhase = entries[(ordinal + 1) % entries.size]

    fun randomSeconds(): Float =
        when (this) {
            FORWARD,
            BACK -> randomBetween(STAR_DRIFT_SECONDS_MIN, STAR_DRIFT_SECONDS_MAX)
            REST_FRONT,
            REST_BACK -> randomBetween(STAR_DRIFT_REST_SECONDS_MIN, STAR_DRIFT_REST_SECONDS_MAX)
        }
}

/**
 * Advances every [StarDriftComponent] and writes the offset. Registered and unregistered by
 * [HomeVolume], like [StarTwinkleSystem].
 */
internal class StarDriftSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(StarDriftComponent::class.java))
            .forEach { entity ->
                val drift = entity.components[StarDriftComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                drift.elapsed += context.deltaTime
                // A loop, not an `if`: a long frame (the app paused, say) may skip whole legs.
                while (drift.elapsed >= drift.phaseSeconds) {
                    val overshoot = drift.elapsed - drift.phaseSeconds
                    drift.advance()
                    drift.elapsed = overshoot
                }
                transform.setPosition(Vector3(0f, 0f, drift.offset()))
            }

        super.update(context)
    }
}

/**
 * A star's twinkle: it rests for a random while, between [STAR_TWINKLE_WAIT_SECONDS_MIN] and
 * [STAR_TWINKLE_WAIT_SECONDS_MAX], then pops up to [STAR_TWINKLE_PEAK_SCALE] and back down over
 * [STAR_TWINKLE_SECONDS], turning about its face and back. How far it turns is picked anew for every
 * twinkle, between [STAR_TWINKLE_SPIN_DEGREES_MIN] and [STAR_TWINKLE_SPIN_DEGREES_MAX], either way
 * round. Each star waits its own random time before every twinkle, so they never twinkle together.
 *
 * Advanced by [StarTwinkleSystem]; nothing else writes the twinkle entity's transform.
 */
internal class StarTwinkleComponent : Component() {
    /** Seconds left to rest before the next twinkle; at or below 0 the star is twinkling. */
    var waitSeconds: Float = 0f

    /** Seconds into the current twinkle. */
    var elapsed: Float = 0f

    /** How far the current — or next — twinkle turns, in degrees; negative turns the other way. */
    var spinDegrees: Float = 0f

    override fun clone(): Component =
        StarTwinkleComponent().also {
            it.waitSeconds = waitSeconds
            it.elapsed = elapsed
            it.spinDegrees = spinDegrees
        }

    companion object {
        /** The first wait is random too, so stars loaded together start out of step. */
        fun random(): StarTwinkleComponent =
            StarTwinkleComponent().apply {
                waitSeconds = randomTwinkleWait()
                spinDegrees = randomTwinkleSpin()
            }
    }
}

/**
 * Advances every [StarTwinkleComponent]. Writes the transform only while a star is twinkling, and puts
 * it back exactly at rest when the twinkle ends. Registered and unregistered by [HomeVolume], like
 * [EaseScaleSystem].
 */
internal class StarTwinkleSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(StarTwinkleComponent::class.java))
            .forEach { entity ->
                val twinkle = entity.components[StarTwinkleComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                if (twinkle.waitSeconds > 0f) {
                    twinkle.waitSeconds -= context.deltaTime
                    return@forEach
                }
                twinkle.elapsed += context.deltaTime
                if (twinkle.elapsed >= STAR_TWINKLE_SECONDS) {
                    // Back exactly at rest; the curve has already brought both to it.
                    transform.setScaleVector(Vector3(1f)).setEulerAngles(EulerAngles())
                    twinkle.elapsed = 0f
                    twinkle.waitSeconds = randomTwinkleWait()
                    twinkle.spinDegrees = randomTwinkleSpin()
                    return@forEach
                }
                val t = twinkle.elapsed / STAR_TWINKLE_SECONDS
                // sin² of a half turn: 0 → 1 → 0, flat at both ends, so the pop and the turn both
                // ease in and out — out to their peak and back to rest, together.
                val bump = sin(PI.toFloat() * t).let { it * it }
                transform
                    .setScaleVector(Vector3(1f + (STAR_TWINKLE_PEAK_SCALE - 1f) * bump))
                    .setEulerAngles(EulerAngles(roll = twinkle.spinDegrees * bump))
            }

        super.update(context)
    }
}

private fun randomTwinkleWait(): Float =
    randomBetween(STAR_TWINKLE_WAIT_SECONDS_MIN, STAR_TWINKLE_WAIT_SECONDS_MAX)

private fun randomBetween(min: Float, max: Float): Float = min + Random.nextFloat() * (max - min)

/** Between the spin limits, and either way round at even odds. */
private fun randomTwinkleSpin(): Float {
    val degrees = randomBetween(STAR_TWINKLE_SPIN_DEGREES_MIN, STAR_TWINKLE_SPIN_DEGREES_MAX)
    return if (Random.nextBoolean()) degrees else -degrees
}

/** Named so nothing mistakes it for part of the scene or a fortune. */
private const val GOLD_STAR_NAME = "gold_star"

/** Turns the model, which faces +X, to face the user (+Z). Flip the sign if it shows its back. */
private const val GOLD_STAR_MODEL_YAW_DEGREES = -90f

/**
 * How strongly the star glows. The model is authored with an emissive texture at 0.7; this replaces
 * that strength, so it glows in its own colours, only brighter. 1 is the usual maximum for glTF.
 */
private const val GOLD_STAR_EMISSIVE = 0.55f

/**
 * Sets the emissive strength of every material under this entity to [strength], keeping each one's
 * emissive texture. Only a material authored with emissive shows a change — see `SceneGlow.kt`.
 */
private fun Entity.brightenEmissive(strength: Float) {
    components[ModelComponent::class.java]?.let { model ->
        for (i in 0 until model.materials.size) {
            val material = model.materials[i] as? PhysicallyBasedMaterial ?: continue
            material.setEmissiveColor(Color4(strength, strength, strength, 1f))
            model.materials[i] = material
        }
    }
    getChildren().forEach { it.brightenEmissive(strength) }
}

/** Seconds a star rests between twinkles, picked anew each time. */
private const val STAR_TWINKLE_WAIT_SECONDS_MIN = 3f
private const val STAR_TWINKLE_WAIT_SECONDS_MAX = 9f

/** Seconds one twinkle lasts, up and back down. */
private const val STAR_TWINKLE_SECONDS = 0.6f

/** How big a star gets at the top of a twinkle, as a factor of its own scale. */
private const val STAR_TWINKLE_PEAK_SCALE = 1.4f

/**
 * How far a star turns about its face at the top of a twinkle, before turning back to where it was —
 * picked anew each twinkle between these, and either way round. Both 0 for a pop with no turn.
 */
private const val STAR_TWINKLE_SPIN_DEGREES_MIN = 30f
private const val STAR_TWINKLE_SPIN_DEGREES_MAX = 80f

/** How far forward a star glides, in meters, picked once per star. */
private const val STAR_DRIFT_DISTANCE_MIN = 0.02f
private const val STAR_DRIFT_DISTANCE_MAX = 0.06f

/** Seconds one glide forward, or back, takes — picked anew each time. */
private const val STAR_DRIFT_SECONDS_MIN = 2.5f
private const val STAR_DRIFT_SECONDS_MAX = 4f

/** Seconds a star rests at either end of its glide, picked anew each time. */
private const val STAR_DRIFT_REST_SECONDS_MIN = 0f
private const val STAR_DRIFT_REST_SECONDS_MAX = 0.2f
