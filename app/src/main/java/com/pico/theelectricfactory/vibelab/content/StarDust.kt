package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/*
 * Golden dust round each star, the way the reference has it: a few motes of light hang in the air
 * about the star, each one swelling into view, drifting out from the star and toward the user as it
 * twinkles, and fading out —
 * then turning up again somewhere else round the star, so the cloud never empties or repeats.
 *
 * Each mote is a tiny unlit sphere, added onto what is behind it so it reads as light; its brightness
 * is its size, so every mote round a star shares one material.
 */

/**
 * A cloud of dust [radius] meters round its centre — make it a child of the star's holder, so it
 * stays round the star wherever it is placed.
 */
@MainThread
internal fun newStarDust(radius: Float): Entity {
    val mesh = MeshResource.createSphere(DUST_MOTE_RADIUS)
    val material =
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(DUST_COLOR)
            setDepthWrite(false)
        }
    return Entity().apply {
        setName(STAR_DUST_NAME)
        val dust = StarDustComponent.of(radius)
        components.set(dust)
        dust.motes =
            List(DUST_MOTES) {
                ModelEntity(mesh, material).apply {
                    components[TransformComponent::class.java]?.setScaleVector(Vector3(0f))
                }
            }
        dust.motes.forEachIndexed { i, mote ->
            addChild(mote)
            // Spread over their lives from the start, so the cloud begins full rather than all at once.
            dust.age[i] = Random.nextFloat() * dust.life[i]
        }
    }
}

/**
 * A star's dust: how big the cloud is, and each mote's own life — where it started, how long it
 * lives, how far into that it is, and its twinkle phase. A mote that reaches the end of its life
 * starts a new one somewhere else in the cloud.
 */
internal class StarDustComponent : Component() {
    var radius: Float = 0.1f
    var start: Array<Vector3> = emptyArray()
    var life: FloatArray = FloatArray(0)
    var age: FloatArray = FloatArray(0)
    var phase: FloatArray = FloatArray(0)

    /** Each mote's way out from the star's middle, across its face: a unit step in X and Y. */
    var outward: Array<Vector3> = emptyArray()

    /** The motes, kept from when they were made so the system does not ask the scene every frame. */
    var motes: List<Entity> = emptyList()

    /** Gives mote [i] a new life: a fresh place in the cloud, a fresh length, and a fresh phase. */
    fun reborn(i: Int) {
        start[i] = randomPointIn(radius)
        outward[i] = awayFromMiddle(start[i])
        life[i] = DUST_LIFE_MIN_SECONDS + Random.nextFloat() * DUST_LIFE_SPREAD_SECONDS
        age[i] = 0f
        phase[i] = Random.nextFloat() * 2f * PI.toFloat()
    }

    override fun clone(): Component =
        StarDustComponent().also {
            it.radius = radius
            it.start = start.copyOf()
            it.life = life.copyOf()
            it.age = age.copyOf()
            it.phase = phase.copyOf()
            it.outward = outward.copyOf()
            it.motes = motes
        }

    companion object {
        fun of(radius: Float) =
            StarDustComponent().apply {
                this.radius = radius
                start = Array(DUST_MOTES) { Vector3(0f, 0f, 0f) }
                life = FloatArray(DUST_MOTES)
                age = FloatArray(DUST_MOTES)
                phase = FloatArray(DUST_MOTES)
                outward = Array(DUST_MOTES) { Vector3(0f, 0f, 0f) }
                for (i in 0 until DUST_MOTES) reborn(i)
            }
    }
}

/** Straight out from the star's middle through [point], across its face; any way if dead centre. */
private fun awayFromMiddle(point: Vector3): Vector3 {
    val length = sqrt(point.x * point.x + point.y * point.y)
    if (length < 1e-4f) {
        val angle = Random.nextFloat() * 2f * PI.toFloat()
        return Vector3(cos(angle), sin(angle), 0f)
    }
    return Vector3(point.x / length, point.y / length, 0f)
}

/**
 * A random point in a flattened ball [radius] across — wider than it is deep, like the reference's
 * dust, which spreads round the star's face more than in front of it and behind.
 */
private fun randomPointIn(radius: Float): Vector3 {
    while (true) {
        val x = Random.nextFloat() * 2f - 1f
        val y = Random.nextFloat() * 2f - 1f
        val z = Random.nextFloat() * 2f - 1f
        if (x * x + y * y + z * z <= 1f) {
            return Vector3(x * radius, y * radius, z * radius * DUST_DEPTH_FRACTION)
        }
    }
}

/**
 * Lives every mote: over its life it drifts [DUST_OUT_METERS] away from the star — straight out from
 * the middle, the way it lies round the star's face — and [DUST_FORWARD_METERS] toward the user;
 * it swells into view and fades out again
 * (largest halfway), and twinkles on top of that; then it is reborn elsewhere.
 *
 * Registered and unregistered by [HomeVolume], like [StarTwinkleSystem].
 */
internal class StarDustSystem : EcsSystem() {
    private var time = 0f

    override fun update(context: SceneUpdateContext) {
        time += context.deltaTime
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(StarDustComponent::class.java))
            .forEach { entity ->
                val dust = entity.components[StarDustComponent::class.java] ?: return@forEach
                dust.motes.forEachIndexed { i, mote ->
                    dust.age[i] += context.deltaTime
                    if (dust.age[i] >= dust.life[i]) dust.reborn(i)
                    val t = dust.age[i] / dust.life[i]
                    val from = dust.start[i]
                    val twinkle = 0.6f + 0.4f * sin(time * DUST_TWINKLE_SPEED + dust.phase[i])
                    val size = sin(PI.toFloat() * t) * twinkle
                    mote.components[TransformComponent::class.java]
                        ?.setPosition(
                            Vector3(
                                from.x + dust.outward[i].x * DUST_OUT_METERS * t,
                                from.y + dust.outward[i].y * DUST_OUT_METERS * t,
                                from.z + DUST_FORWARD_METERS * t,
                            )
                        )
                        ?.setScaleVector(Vector3(size))
                }
            }

        super.update(context)
    }
}

/** Named so nothing mistakes it for part of the scene. */
private const val STAR_DUST_NAME = "star_dust"

/**
 * How far the dust spreads round a star, per unit of the star's scale, in meters. A star at scale 1
 * is about 18cm tall, so this keeps the cloud a little wider than the star.
 */
internal const val STAR_DUST_RADIUS_PER_SCALE = 0.13f

/** How many motes hang round each star. */
private const val DUST_MOTES = 10

/** A mote at full size, in meters: 3mm across. */
private const val DUST_MOTE_RADIUS = 0.0015f

/** The motes' colour: a warm gold, a touch more orange than the stars. Darker is fainter. */
private val DUST_COLOR = Color4(1f, 0.72f, 0.32f, 1f)

/** How deep the cloud is, front to back, as a fraction of its width. */
private const val DUST_DEPTH_FRACTION = 0.4f

/** How far a mote drifts away from the star over its life, and toward the user, in meters. */
private const val DUST_OUT_METERS = 0.03f
private const val DUST_FORWARD_METERS = 0.04f

/** How long a mote lives: at least this, plus up to the spread, in seconds. */
private const val DUST_LIFE_MIN_SECONDS = 2.5f
private const val DUST_LIFE_SPREAD_SECONDS = 2.5f

/** How fast the motes twinkle. */
private const val DUST_TWINKLE_SPEED = 7f
