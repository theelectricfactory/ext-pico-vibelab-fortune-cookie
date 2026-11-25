package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/*
 * A fortune thrown in the trash burns: paper and message burn away together from one end. The fortune
 * is removed from the scene once that is over — [FORTUNE_BURN_TOTAL_MILLIS].
 *
 * - The **paper** is a 3D model, so it burns in a shader: it is given its own copy of the Editor's
 *   burn material ([BurnMaterials]), and [PaperBurnSystem] sweeps the material's `Burn` from one end
 *   of the paper to the other.
 * - The **message** is a Compose panel the shader cannot reach, so it burns in Compose
 *   ([FortuneLabel]'s `burn`), left to right over the same time, so the two fronts travel together.
 *
 * If the burn material cannot be had, the paper shrinks away instead, a little into the burn.
 *
 * Meanwhile the heat lifts it ([HeatLiftSystem]): it rises, slowly and then faster, swaying from side
 * to side like a leaf on warm air.
 */

/** How long the paper and message take to burn away, end to end. */
internal const val FORTUNE_BURN_MILLIS = 1100

/**
 * Only when the burn material is missing: how long into the burn the paper starts to shrink away
 * instead — once the message's fire has got going.
 */
internal const val FORTUNE_BURN_PAPER_DELAY_MILLIS = 700L

/** When the burn is over and the fortune can be removed: the text gone and the paper shrunk away. */
internal val FORTUNE_BURN_TOTAL_MILLIS: Long =
    maxOf(FORTUNE_BURN_MILLIS.toLong(), FORTUNE_BURN_PAPER_DELAY_MILLIS + EASE_SCALE_SETTLE_MILLIS)

/**
 * Hands out copies of the Editor's burn material, one per burning fortune — a `ShaderGraphMaterial`
 * cannot be copied in code, and fortunes sharing one would all burn at once. The material is authored
 * on [BURN_MATERIAL_HOLDER_NODE] in the scene, only so it is packed into the bundle; that node is
 * hidden at load ([hideHolder]).
 *
 * Keeps the bundle open for as long as it lives, to load each copy from; [close] it with the volume.
 */
internal class BurnMaterials private constructor(private val bundle: AssetBundle) : AutoCloseable {

    /** A fresh copy of the burn material, unburnt; null if the bundle has none. */
    @MainThread
    fun newMaterial(): ShaderGraphMaterial? =
        try {
            ShaderGraphMaterial.loadFromAssetBundle(bundle, BURN_MATERIAL_PATH).apply {
                setParameter(BURN_PARAMETER, PAPER_BURN_FROM)
            }
        } catch (e: Exception) {
            Log.w(TAG, "No burn material at $BURN_MATERIAL_PATH", e)
            null
        }

    override fun close() = bundle.close()

    companion object {
        /**
         * Opens the bundle and loads one copy straight away, so the shader is compiled before the
         * first fortune burns rather than in the middle of it. Null if the bundle has no burn
         * material, or it has no [BURN_PARAMETER] to drive.
         */
        suspend fun load(): BurnMaterials? {
            val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
            val materials = BurnMaterials(bundle)
            val names = materials.newMaterial()?.getParameterNames()?.toList()
            if (names == null || BURN_PARAMETER !in names) {
                Log.w(TAG, "Burn material unusable; parameters: $names")
                materials.close()
                return null
            }
            return materials
        }

        /** Hides the node the material is authored on, so it never shows in the volume. */
        fun hideHolder(scene: Entity) {
            scene.findEntity(BURN_MATERIAL_HOLDER_NODE)?.enabled = false
        }
    }
}

/**
 * Gives the paper [material] in place of its own, and starts it burning. False if the paper has no
 * mesh to give it to, and the caller should fall back to shrinking it.
 *
 * Every material slot on the paper's mesh gets the one copy, and the burn runs on the mesh entity,
 * where [PaperBurnSystem] finds it.
 */
@MainThread
internal fun Entity.burnPaper(material: ShaderGraphMaterial): Boolean {
    val mesh = findSkinnedMeshEntity().firstOrNull() ?: return false
    val model = mesh.components[ModelComponent::class.java] ?: return false
    for (i in 0 until model.materials.size) model.materials[i] = material
    mesh.components.set(PaperBurnComponent().apply { this.material = material })
    return true
}

/** A paper burning away: its own copy of the burn material, and how far into the burn it is. */
internal class PaperBurnComponent : Component() {
    var material: ShaderGraphMaterial? = null
    var elapsedSeconds: Float = 0f

    override fun clone(): Component =
        PaperBurnComponent().also {
            it.material = material
            it.elapsedSeconds = elapsedSeconds
        }
}

/**
 * Sweeps every burning paper's `Burn` from [PAPER_BURN_FROM] to [PAPER_BURN_TO] over
 * [FORTUNE_BURN_MILLIS], linearly — the same time and pace as the message's burn in Compose.
 *
 * Registered and unregistered by [HomeVolume], like [EaseScaleSystem].
 */
internal class PaperBurnSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val duration = FORTUNE_BURN_MILLIS / 1000f
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(PaperBurnComponent::class.java))
            .forEach { entity ->
                val burn = entity.components[PaperBurnComponent::class.java] ?: return@forEach
                if (burn.elapsedSeconds >= duration) return@forEach
                burn.elapsedSeconds = (burn.elapsedSeconds + context.deltaTime).coerceAtMost(duration)
                val t = burn.elapsedSeconds / duration
                burn.material?.setParameter(
                    BURN_PARAMETER,
                    PAPER_BURN_FROM + (PAPER_BURN_TO - PAPER_BURN_FROM) * t,
                )
            }

        super.update(context)
    }
}

/**
 * The burn material, by its path in the bundle: scene, then the node it is authored on. Renaming the
 * node in the Editor breaks this lookup.
 */
private const val BURN_MATERIAL_HOLDER_NODE = "BurnPaperMaterialHolder"
private const val BURN_MATERIAL_PATH = "$SCENE_NAME/Root/$BURN_MATERIAL_HOLDER_NODE/DefaultMaterial"

/** The material's input that places the burn front along the paper, in its UV's X (0 left, 1 right). */
private const val BURN_PARAMETER = "Burn"

/**
 * Where the front starts and ends. The edge wanders and the char runs ahead of it, so both reach past
 * the paper's ends: untouched at the start, nothing left at the end.
 */
private const val PAPER_BURN_FROM = -0.25f
private const val PAPER_BURN_TO = 1.2f

private const val TAG = "FortuneBurn"

/**
 * A burning fortune carried up by the heat: where it was when it caught, its own tilt then, and how
 * long it has been rising. Set on the fortune's holder with [liftWithHeat].
 */
internal class HeatLiftComponent : Component() {
    var start: Vector3 = Vector3(0f, 0f, 0f)
    var tiltDegrees: Float = 0f
    var elapsedSeconds: Float = 0f
    var direction: Float = 1f

    override fun clone(): Component =
        HeatLiftComponent().also {
            it.start = start
            it.tiltDegrees = tiltDegrees
            it.elapsedSeconds = elapsedSeconds
            it.direction = direction
        }
}

/**
 * Sets this fortune's holder rising on the heat — see [HeatLiftSystem]. Call once it can no longer be
 * dragged, since the lift writes its position from then on.
 */
@MainThread
internal fun Entity.liftWithHeat() {
    val position = components[TransformComponent::class.java]?.position ?: return
    val tilt = components[FortuneTurnComponent::class.java]?.tiltDegrees ?: 0f
    components.set(
        HeatLiftComponent().apply {
            start = position
            tiltDegrees = tilt
            direction = if (Math.random() < 0.5) 1f else -1f
        }
    )
}

/**
 * Carries every burning fortune up on the heat, over the burn ([FORTUNE_BURN_MILLIS]).
 *
 * - **Rise:** [HEAT_RISE_METERS] in all, slow off the mark and quicker as the fire takes hold.
 * - **Sway:** it slides [HEAT_SWAY_METERS] to one side and back to the other, [HEAT_SWAY_PER_SECOND]
 *   times a second, and leans into each slide by up to [HEAT_SWAY_DEGREES] — a leaf on warm air.
 *
 * Only the position is written here. The lean goes through [FortuneTurnComponent.tiltDegrees], since
 * [FortuneTurnSystem] owns the holder's rotation; it eases toward the new tilt, which softens the sway.
 *
 * Registered and unregistered by [HomeVolume], like [PaperBurnSystem].
 */
internal class HeatLiftSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val duration = FORTUNE_BURN_MILLIS / 1000f
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(HeatLiftComponent::class.java))
            .forEach { entity ->
                val lift = entity.components[HeatLiftComponent::class.java] ?: return@forEach
                if (lift.elapsedSeconds >= duration) return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                lift.elapsedSeconds = (lift.elapsedSeconds + context.deltaTime).coerceAtMost(duration)
                val t = lift.elapsedSeconds / duration

                val wave = 2f * PI.toFloat() * HEAT_SWAY_PER_SECOND * lift.elapsedSeconds
                // The sway grows in from nothing, so it does not jerk sideways as it catches.
                val sway = lift.direction * sin(wave) * t.coerceAtMost(0.3f) / 0.3f
                transform.setPosition(
                    Vector3(
                        lift.start.x + HEAT_SWAY_METERS * sway,
                        lift.start.y + HEAT_RISE_METERS * t * t,
                        lift.start.z,
                    )
                )
                // Leans into the slide: most at the middle of a swing, where it moves fastest.
                entity.components[FortuneTurnComponent::class.java]?.tiltDegrees =
                    lift.tiltDegrees -
                        HEAT_SWAY_DEGREES * lift.direction * cos(wave) * t.coerceAtMost(0.3f) / 0.3f
            }

        super.update(context)
    }
}

/** How far the heat lifts a burning fortune, in meters, by the time it is gone. */
private const val HEAT_RISE_METERS = 0.08f

/** How far it slides to either side as it sways, in meters. */
private const val HEAT_SWAY_METERS = 0.012f

/** How far it leans into each slide, in degrees. */
private const val HEAT_SWAY_DEGREES = 10f

/** How many full swings, side to side and back, it makes a second. */
private const val HEAT_SWAY_PER_SECOND = 1.3f
