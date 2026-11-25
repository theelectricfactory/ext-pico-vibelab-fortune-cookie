package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.SpotLightComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/*
 * The scene's lights look lit: the lanterns glow from inside, and the candles that came without a
 * flame get one ([lightCandles]).
 *
 * Done on the authored materials at load, in code, rather than in the Editor: each model is one mesh
 * with one texture, and its own texture used as emissive glows where it is light — the paper — and
 * hardly at all where it is dark — the wooden caps.
 */

/**
 * Makes every lantern in [scene] glow from inside — see [LANTERN_GLOW_COLOR]. A lantern is any node
 * named [LANTERN_PREFIX]…, however deep, so one added in the Editor lights up too.
 */
@MainThread
internal fun lightLanterns(scene: Entity) {
    val lanterns = mutableListOf<Entity>().also { scene.collectNamed(LANTERN_PREFIX, it) }
    if (lanterns.isEmpty()) Log.w(TAG, "No \"$LANTERN_PREFIX…\" in the scene; nothing to light")
    lanterns.forEach { lantern ->
        val materials = mutableListOf<UnlitMaterial>()
        lantern.glowWithOwnTexture(LANTERN_GLOW_COLOR, materials)
        // The light inside wavers, like a candle's — see [LanternFlickerSystem].
        lantern.components.set(LanternFlickerComponent.random(materials))
    }
}

/** Every entity under this one whose name starts with [prefix] — not looking inside a match. */
@MainThread
internal fun Entity.collectNamed(prefix: String, into: MutableList<Entity>) {
    getChildren().forEach { child ->
        if (child.getName().startsWith(prefix)) into += child else child.collectNamed(prefix, into)
    }
}

/**
 * Makes every material under this entity glow in its own colours: each is swapped for an unlit one
 * with the same texture, tinted by [tint], so lighting no longer darkens it — it reads as lit from
 * inside. Emissive would be the obvious route, but the authored lantern materials have no emissive
 * input, and setting one at runtime shows nothing. A material that is not a [PhysicallyBasedMaterial]
 * is left alone.
 *
 * Each entity gets its own new material, so two lanterns sharing a model can be lit separately. The
 * new materials are added to [made], for whatever animates them.
 */
@MainThread
private fun Entity.glowWithOwnTexture(tint: Color4, made: MutableList<UnlitMaterial>) {
    components[ModelComponent::class.java]?.let { model ->
        for (i in 0 until model.materials.size) {
            val material = model.materials[i] as? PhysicallyBasedMaterial
            if (material == null) {
                Log.w(TAG, "${getName()}: material $i is ${model.materials[i]::class.java.simpleName}")
                continue
            }
            val glowing =
                UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColorTexture(material.getBaseColorTexture())
                    setBaseColor(tint)
                }
            model.materials[i] = glowing
            made += glowing
        }
    }
    getChildren().forEach { it.glowWithOwnTexture(tint, made) }
}

/** A lantern's glowing materials, and its own flicker phases so no two lanterns waver in step. */
internal class LanternFlickerComponent : Component() {
    var materials: List<UnlitMaterial> = emptyList()
    var phases: FloatArray = FloatArray(3)

    override fun clone(): Component =
        LanternFlickerComponent().also {
            it.materials = materials
            it.phases = phases.copyOf()
        }

    companion object {
        fun random(materials: List<UnlitMaterial>) =
            LanternFlickerComponent().apply {
                this.materials = materials
                phases = FloatArray(3) { Random.nextFloat() * 2f * PI.toFloat() }
            }
    }
}

/**
 * Makes every lantern's light waver, like a candle burning inside it: its brightness rides a few
 * unrelated waves, mostly a gentle breathing with a quicker shimmer on top, so it never visibly
 * repeats. Dims only — the glow never rises above [LANTERN_GLOW_COLOR].
 *
 * Registered and unregistered by [HomeVolume], like [FlameFlickerSystem].
 */
internal class LanternFlickerSystem : EcsSystem() {
    private var time = 0f

    override fun update(context: SceneUpdateContext) {
        time += context.deltaTime
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(LanternFlickerComponent::class.java))
            .forEach { entity ->
                val flicker =
                    entity.components[LanternFlickerComponent::class.java] ?: return@forEach
                val p = flicker.phases
                // 0 to 1: how far below full the light dips right now.
                val dip =
                    0.5f +
                        0.25f * sin(time * 2.3f + p[0]) +
                        0.15f * sin(time * 7.1f + p[1]) +
                        0.10f * sin(time * 15.7f + p[2])
                val k = 1f - LANTERN_FLICKER_DEPTH * dip
                val c = LANTERN_GLOW_COLOR
                val color = Color4(c.red * k, c.green * k, c.blue * k, c.alpha)
                flicker.materials.forEach { it.setBaseColor(color) }
            }

        super.update(context)
    }
}

/** How far the lantern light dips at its dimmest, as a fraction of full. */
private const val LANTERN_FLICKER_DEPTH = 0.18f

/** How the scene's lantern nodes are named. Renaming them otherwise in the Editor leaves them dark. */
internal const val LANTERN_PREFIX = "Lantern"

/**
 * The warm light inside the lanterns, multiplied into their texture. 1 is the texture as painted;
 * above it is brighter, if the runtime allows it. Less blue is warmer — the candlelight of the
 * reference.
 */
private val LANTERN_GLOW_COLOR = Color4(1.4f, 1.05f, 0.7f, 1f)

private const val TAG = "SceneGlow"

/**
 * Lights every candle in [scene] — any node named [CANDLE_PREFIX]…, however deep, so one added in
 * the Editor gets a flame too: a flame on the tip of its wick, flickering
 * ([FlameFlickerSystem]). The candle's top is measured, so the flame follows the model and where it
 * stands in the scene.
 *
 * The flame is made here, not authored: two stretched spheres, an orange body and a pale core, both
 * unlit and added onto what is behind them so they read as light. It hangs from [scene], so it moves
 * with it; it has no collider, so it never catches a tap or a drag.
 */
@MainThread
internal fun lightCandles(scene: Entity) {
    val candles = mutableListOf<Entity>().also { scene.collectNamed(CANDLE_PREFIX, it) }
    if (candles.isEmpty()) Log.w(TAG, "No \"$CANDLE_PREFIX…\" in the scene; nothing to light")
    for (candle in candles) {
        // The wick is the topmost point, in the middle of the candle.
        val bounds = candle.getVisualBounds(relativeTo = scene, recursive = true)
        val tip = Vector3(bounds.center.x, bounds.max.y - FLAME_WICK_DEPTH, bounds.center.z)
        scene.addChild(newFlame().apply {
            components[TransformComponent::class.java]?.setPosition(tip)
        })
    }
}

/**
 * Turns off shadows on every spotlight in [scene]. The Editor only writes `castsShadowEnabled` when
 * it is off, so a light left at its default casts them — and each shadow-casting light renders the
 * scene once more, every frame, into its shadow map. Done here so a light added in the Editor is
 * caught too.
 */
@MainThread
internal fun noShadows(scene: Entity) {
    scene.components[SpotLightComponent::class.java]?.castsShadowEnabled = false
    scene.getChildren().forEach { noShadows(it) }
}

/** A flame, its base at its origin and rising up +Y, flickering. */
@MainThread
private fun newFlame(): Entity {
    fun layer(color: Color4, width: Float, height: Float, lift: Float) =
        ModelEntity(
                MeshResource.createSphere(0.5f),
                UnlitMaterial.create(BlendingMode.ADD).apply {
                    setBaseColor(color)
                    // Added light hides nothing, so it writes no depth: otherwise the body, drawn
                    // first from some angles, would hide the core inside it.
                    setDepthWrite(false)
                },
            )
            .apply {
                components[TransformComponent::class.java]
                    ?.setPosition(Vector3(0f, lift, 0f))
                    ?.setScaleVector(Vector3(width, height, width))
            }
    return Entity().apply {
        setName(FLAME_NAME)
        addChild(layer(FLAME_BODY_COLOR, FLAME_WIDTH, FLAME_HEIGHT, FLAME_HEIGHT * 0.5f))
        addChild(
            layer(FLAME_CORE_COLOR, FLAME_WIDTH * 0.5f, FLAME_HEIGHT * 0.45f, FLAME_HEIGHT * 0.3f)
        )
        components.set(FlameFlickerComponent.random())
    }
}

/** A flame's own flicker: random phases, so no two flames dance in step. */
internal class FlameFlickerComponent : Component() {
    var phases: FloatArray = FloatArray(4)

    override fun clone(): Component = FlameFlickerComponent().also { it.phases = phases.copyOf() }

    companion object {
        fun random() =
            FlameFlickerComponent().apply {
                phases = FloatArray(4) { Random.nextFloat() * 2f * PI.toFloat() }
            }
    }
}

/**
 * Makes every flame flicker: it stretches and shrinks, swells a little, and leans side to side, each
 * by a sum of unrelated waves so the motion never visibly repeats. Writes only the flame's own
 * transform, which nothing else touches.
 *
 * Registered and unregistered by [HomeVolume], like [EaseScaleSystem].
 */
internal class FlameFlickerSystem : EcsSystem() {
    private var time = 0f

    override fun update(context: SceneUpdateContext) {
        time += context.deltaTime
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(FlameFlickerComponent::class.java))
            .forEach { entity ->
                val flicker = entity.components[FlameFlickerComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                val p = flicker.phases
                fun wave(phase: Float, a: Float, b: Float) =
                    0.6f * sin(time * a + phase) + 0.4f * sin(time * b + 2f * phase)
                val stretch = 1f + FLAME_STRETCH * wave(p[0], 9f, 23f)
                val swell = 1f + FLAME_SWELL * wave(p[1], 7f, 17f)
                transform
                    .setScaleVector(Vector3(swell, stretch, swell))
                    .setEulerAngles(
                        EulerAngles(
                            pitch = FLAME_LEAN_DEGREES * wave(p[2], 3f, 11f),
                            roll = FLAME_LEAN_DEGREES * wave(p[3], 4f, 13f),
                        )
                    )
            }

        super.update(context)
    }
}

/**
 * How the scene's candle nodes are named. None comes with a flame modelled; each flame goes on the
 * top of its candle's middle — for the thick ones, just above the wick, under the rim of melted wax.
 * Renaming them otherwise in the Editor leaves them unlit.
 */
private const val CANDLE_PREFIX = "Candle"

/** Named so nothing mistakes it for part of the scene. */
private const val FLAME_NAME = "candle_flame"

/** The flame's size, in meters. */
private const val FLAME_HEIGHT = 0.025f
private const val FLAME_WIDTH = 0.01f

/** How far the flame's base sits below the wick's tip, so the wick is inside the flame. */
private const val FLAME_WICK_DEPTH = 0.004f

/** The flame's body, and its pale core. Added onto what is behind, so darker is fainter. */
private val FLAME_BODY_COLOR = Color4(1.25f, 0.98f, 0.56f, 1f)
private val FLAME_CORE_COLOR = Color4(1f, 0.97f, 0.88f, 1f)

/** How much the flame stretches up and down, swells, and leans, at most. */
private const val FLAME_STRETCH = 0.15f
private const val FLAME_SWELL = 0.08f
private const val FLAME_LEAN_DEGREES = 5f
