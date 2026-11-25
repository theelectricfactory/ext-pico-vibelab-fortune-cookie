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
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/*
 * Rings of glitter, the way the reference has them: each ring is a comet — a bright head with a tail
 * of sparks that thins out behind it — sweeping round an ellipse that passes in front of what it
 * circles and behind it. Every spark twinkles on its own.
 *
 * Two sets: gold round the cookie while a fortune waits in it ([COOKIE_SPARKLE_RINGS], shown and
 * hidden by [CookieGate]), and paler round a fortune just out of it ([FORTUNE_SPARKLE_RINGS]), gone
 * the moment the user takes hold of it. Rings fade in and out ([showSparkles], [dismissSparkles]).
 *
 * Made in code rather than as Editor particles: a particle vortex scatters, and the reference wants a
 * clean ring. Each spark is a tiny unlit sphere, added onto what is behind it so it reads as light; a
 * spark's brightness is its size, so every spark in a ring shares one material.
 */

/** One ring: its shape, its tilt, and how it moves. Sizes in meters, angles in degrees. */
internal data class SparkleRing(
    /** Half-width of the ellipse, side to side. */
    val radiusX: Float,
    /** Half-depth of the ellipse, front to back. */
    val radiusZ: Float,
    /** How far the ring is tipped toward the user — 0 lies flat, 90 stands up facing them. */
    val tiltDegrees: Float,
    /** How far it leans to one side, so the two rings cross rather than stack. */
    val leanDegrees: Float,
    /** Turns per second; negative goes the other way round. */
    val turnsPerSecond: Float,
    /** How many sparks make up the comet. */
    val sparks: Int,
    /** How much of the ring the comet covers, head to tail, 0 to 1. */
    val tailFraction: Float,
    /** How far a spark may stray off the ring's line, in meters, at the tail's end. */
    val scatter: Float = 0.012f,
    /**
     * How quickly the sparks shrink toward the tail: 2 thins out fast behind the head, 1 evenly, so
     * the tail lingers.
     */
    val tailFade: Float = 2f,
    /** How long the ring takes to go when hidden, in seconds. */
    val fadeOutSeconds: Float = 0.33f,
    /**
     * How far the sparks fly apart as the ring goes, in meters — out from the ring and up and down
     * off it — so it dissolves into the air rather than shrinking away. 0 just shrinks.
     */
    val disperse: Float = 0f,
)

/** How far the cookie's sparks stray off their rings' lines, in meters — looser than the default. */
private const val COOKIE_SPARK_SCATTER = 0.022f

/** The cookie's tails thin out evenly, so they linger longer behind the head. */
private const val COOKIE_SPARK_TAIL_FADE = 1f

/** How long the cookie's glitter takes to drift away when it cracks, in seconds. */
private const val COOKIE_SPARKS_FADE_OUT_SECONDS = 2.2f

/** How far the cookie's sparks fly apart as they go, in meters. */
private const val COOKIE_SPARKS_DISPERSE = 0.12f

/**
 * Round the cookie, while a fortune waits in it: three rings at different tilts — a low one, one
 * tipped the other way, and one nearly upright — so the glitter fills the height round the cookie as
 * well as its width. Dense and loose, with long tails, and when the cookie cracks it drifts apart over
 * a couple of seconds.
 */
internal val COOKIE_SPARKLE_RINGS =
    listOf(
        SparkleRing(
            radiusX = 0.17f,
            radiusZ = 0.07f,
            tiltDegrees = 25f,
            leanDegrees = -10f,
            turnsPerSecond = 0.2f,
            sparks = 55,
            tailFraction = 0.8f,
            scatter = COOKIE_SPARK_SCATTER,
            tailFade = COOKIE_SPARK_TAIL_FADE,
            fadeOutSeconds = COOKIE_SPARKS_FADE_OUT_SECONDS,
            disperse = COOKIE_SPARKS_DISPERSE,
        ),
        SparkleRing(
            radiusX = 0.14f,
            radiusZ = 0.06f,
            tiltDegrees = -32f,
            leanDegrees = 14f,
            turnsPerSecond = 0.16f,
            sparks = 45,
            tailFraction = 0.75f,
            scatter = COOKIE_SPARK_SCATTER,
            tailFade = COOKIE_SPARK_TAIL_FADE,
            fadeOutSeconds = COOKIE_SPARKS_FADE_OUT_SECONDS,
            disperse = COOKIE_SPARKS_DISPERSE,
        ),
        SparkleRing(
            radiusX = 0.12f,
            radiusZ = 0.05f,
            tiltDegrees = 72f,
            leanDegrees = -20f,
            turnsPerSecond = 0.13f,
            sparks = 40,
            tailFraction = 0.7f,
            scatter = COOKIE_SPARK_SCATTER,
            tailFade = COOKIE_SPARK_TAIL_FADE,
            fadeOutSeconds = COOKIE_SPARKS_FADE_OUT_SECONDS,
            disperse = COOKIE_SPARKS_DISPERSE,
        ),
    )

/** Round a fortune just out of the cookie: smaller, to fit the 15cm paper. */
internal val FORTUNE_SPARKLE_RINGS =
    listOf(
        SparkleRing(
            radiusX = 0.11f,
            radiusZ = 0.045f,
            tiltDegrees = 14f,
            leanDegrees = -6f,
            turnsPerSecond = 0.3f,
            sparks = 28,
            tailFraction = 0.6f,
        ),
        SparkleRing(
            radiusX = 0.09f,
            radiusZ = 0.04f,
            tiltDegrees = -16f,
            leanDegrees = 8f,
            turnsPerSecond = 0.24f,
            sparks = 22,
            tailFraction = 0.5f,
        ),
    )

/*
 * The glitter's colours: each spark takes one of its set's at random, so a list mixes them — repeat
 * an entry to make it commoner. Added onto what is behind it, so darker is fainter.
 */

/** The cookie's glitter: gold. */
internal val COOKIE_SPARK_COLORS = listOf(Color4(1f, 0.8f, 0.4f, 1f))

/** A fresh fortune's glitter: half nearly white, half violet, so it reads as the message's own. */
internal val FORTUNE_SPARK_COLORS =
    listOf(Color4(1f, 0.95f, 0.88f, 1f), Color4(0.72f, 0.45f, 1f, 1f))

/**
 * Builds the rings round one centre, each spark in one of [colors], picked at random. The returned
 * entity is that centre: place it, then add it to the scene. Every ring hangs from it, tipped as
 * [SparkleRing] says. Starts hidden unless [shown]; either way it fades rather than pops.
 */
@MainThread
internal fun newSparkleRings(
    rings: List<SparkleRing>,
    colors: List<Color4>,
    shown: Boolean,
): Entity {
    val mesh = MeshResource.createSphere(SPARK_RADIUS)
    // One material per colour, shared by every spark of that colour.
    val materials =
        colors.map { color ->
            UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(color)
                setDepthWrite(false)
            }
        }
    return Entity().apply {
        setName(SPARKLE_RINGS_NAME)
        rings.forEach { ring ->
            addChild(
                Entity().apply {
                    components[TransformComponent::class.java]
                        ?.setEulerAngles(
                            EulerAngles(pitch = ring.tiltDegrees, roll = ring.leanDegrees)
                        )
                    val sparks = List(ring.sparks) { ModelEntity(mesh, materials.random()) }
                    sparks.forEach { addChild(it) }
                    components.set(
                        SparkleRingComponent.of(ring).apply {
                            target = if (shown) 1f else 0f
                            this.sparks = sparks
                        }
                    )
                }
            )
        }
    }
}

/** Fades these rings in, or out — see [SparkleRingComponent.target]. Cheap to call every tick. */
@MainThread
internal fun Entity.showSparkles(shown: Boolean) {
    getChildren().forEach { ring ->
        ring.components[SparkleRingComponent::class.java]?.target = if (shown) 1f else 0f
    }
}

/** Fades these rings out for good: once gone, they are removed from the scene. */
@MainThread
internal fun Entity.dismissSparkles() {
    getChildren().forEach { ring ->
        ring.components[SparkleRingComponent::class.java]?.apply {
            target = 0f
            removeWhenGone = true
        }
    }
}

/**
 * A ring's motion: the ring itself, how far round its comet's head has come, and each spark's own
 * scatter off the line and twinkle phase, fixed once so the glitter keeps its shape. [presence] is
 * how much of it shows, 0 to 1, easing toward [target].
 */
internal class SparkleRingComponent : Component() {
    var ring: SparkleRing? = null
    var headAngle: Float = 0f
    var scatter: FloatArray = FloatArray(0)
    var phases: FloatArray = FloatArray(0)
    var presence: Float = 0f
    var target: Float = 0f
    var removeWhenGone: Boolean = false

    /**
     * The ring's sparks, in order head to tail, kept from when they were made so the system does
     * not ask the scene for them — a fresh list over JNI — every frame.
     */
    var sparks: List<Entity> = emptyList()

    override fun clone(): Component =
        SparkleRingComponent().also {
            it.ring = ring
            it.headAngle = headAngle
            it.scatter = scatter.copyOf()
            it.phases = phases.copyOf()
            it.presence = presence
            it.target = target
            it.removeWhenGone = removeWhenGone
            it.sparks = sparks
        }

    companion object {
        fun of(ring: SparkleRing) =
            SparkleRingComponent().apply {
                this.ring = ring
                headAngle = Random.nextFloat() * 2f * PI.toFloat()
                // Three numbers a spark: out from the line, up off it, and a nudge along it.
                scatter = FloatArray(ring.sparks * 3) { Random.nextFloat() * 2f - 1f }
                phases = FloatArray(ring.sparks) { Random.nextFloat() * 2f * PI.toFloat() }
            }
    }
}

/**
 * Moves every ring's comet round, and every spark with it. Spark `i` trails the head by `i` steps
 * along the tail; the further back, the smaller it is — that is the comet's fade — and each also
 * twinkles. The sparks scatter a little off the line, more toward the tail, so it reads as glitter
 * rather than beads on a wire. A ring fading in grows every spark by its presence; one going shrinks
 * them more gently while they fly apart ([SparkleRing.disperse]). One fully gone is left alone, or
 * removed if it was dismissed.
 *
 * Registered and unregistered by [HomeVolume], like [FlameFlickerSystem].
 */
internal class SparkleRingSystem : EcsSystem() {
    private var time = 0f

    override fun update(context: SceneUpdateContext) {
        time += context.deltaTime
        val gone = mutableListOf<Entity>()
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(SparkleRingComponent::class.java))
            .forEach { entity ->
                val motion = entity.components[SparkleRingComponent::class.java] ?: return@forEach
                val ring = motion.ring ?: return@forEach
                val wasShowing = motion.presence > 0f
                val goingOut = motion.target < motion.presence
                val step =
                    if (goingOut) context.deltaTime / ring.fadeOutSeconds
                    else SPARKLE_FADE_IN_PER_SECOND * context.deltaTime
                motion.presence =
                    if (goingOut) maxOf(motion.target, motion.presence - step)
                    else minOf(motion.target, motion.presence + step)
                if (motion.presence <= 0f) {
                    if (motion.removeWhenGone) gone += entity
                    // Once more as it reaches nothing, to shrink every spark away; then nothing.
                    if (!wasShowing) return@forEach
                }
                motion.headAngle += 2f * PI.toFloat() * ring.turnsPerSecond * context.deltaTime
                val tail = 2f * PI.toFloat() * ring.tailFraction
                val back = if (ring.turnsPerSecond >= 0f) -1f else 1f
                // How far the sparks have flown apart: only while going, growing as they fade.
                val apart = if (goingOut) ring.disperse * (1f - motion.presence) else 0f
                // Going, a spark stays visible a little longer than it would just shrinking.
                val shown = if (goingOut) sqrt(motion.presence) else motion.presence
                motion.sparks.forEachIndexed { i, spark ->
                    val along = i.toFloat() / ring.sparks
                    val s = motion.scatter
                    val angle = motion.headAngle + back * (along * tail + s[i * 3 + 2] * 0.03f)
                    val spread = ring.scatter * (0.3f + along)
                    // Flying apart, every spark heads outward, some further than others.
                    val out = spread * s[i * 3] + apart * (0.6f + 0.4f * s[i * 3])
                    val x = (ring.radiusX + out) * cos(angle)
                    val z = (ring.radiusZ + out) * sin(angle)
                    val y = spread * s[i * 3 + 1] + apart * 1.5f * s[i * 3 + 1]
                    val fade = (1f - along).pow(ring.tailFade)
                    val twinkle =
                        0.55f + 0.45f * sin(time * SPARK_TWINKLE_SPEED + motion.phases[i])
                    val size = (0.3f + 0.7f * fade * twinkle) * shown
                    spark.components[TransformComponent::class.java]
                        ?.setPosition(Vector3(x, y, z))
                        ?.setScaleVector(Vector3(size))
                }
            }
        // Outside the query's loop, so the scene is not changed under it.
        gone.forEach { it.destroy(true) }

        super.update(context)
    }
}

/** How fast rings fade in: the whole way in a third of a second. Going is per ring. */
private const val SPARKLE_FADE_IN_PER_SECOND = 3f

/** Named so nothing mistakes them for part of the scene. */
internal const val SPARKLE_RINGS_NAME = "sparkle_rings"

/**
 * A spark at full size, in meters: 4.8mm across. A little bigger than it might be, to make up for
 * how few there are — every spark is an entity of its own, moved every frame, so they are kept few.
 */
private const val SPARK_RADIUS = 0.0024f

/** How fast the sparks twinkle. */
private const val SPARK_TWINKLE_SPEED = 6f
