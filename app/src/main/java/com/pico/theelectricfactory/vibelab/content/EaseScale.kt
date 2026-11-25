package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * The uniform scale an entity is heading for, eased there by [EaseScaleSystem].
 *
 * [target] is a factor of [unit], the entity's own "full size": the trash can's unit is the scale it
 * was loaded at, a fortune's is 1. So "swell by a quarter" is 1.25 and "shrink away" is 0, whatever
 * size the entity is.
 */
internal class EaseScaleComponent : Component() {
    var unit: Float = 1f
    var target: Float = 1f

    override fun clone(): Component =
        EaseScaleComponent().also {
            it.unit = unit
            it.target = target
        }
}

/**
 * Eases every [EaseScaleComponent] towards its target: the trash can swelling while a fortune is over
 * it, and a deleted fortune shrinking away. The drag only writes the target, once, when something
 * changes; the per-frame work is here. Frame-rate independent smoothing, like [FortuneTurnSystem].
 *
 * Registered and unregistered by [HomeVolume], like [FortuneTurnSystem].
 */
internal class EaseScaleSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val step = 1f - exp(-EASE_SCALE_RATE * context.deltaTime)

        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(EaseScaleComponent::class.java))
            .forEach { entity ->
                val ease = entity.components[EaseScaleComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                if (ease.unit == 0f) return@forEach
                val here = transform.scaleVector.x / ease.unit
                if (here == ease.target) return@forEach
                // Snap the last sliver, or smoothing would write a new scale every frame forever.
                val next =
                    if (abs(ease.target - here) <= EASE_SCALE_SETTLED) ease.target
                    else here + (ease.target - here) * step
                transform.setScaleVector(Vector3(next * ease.unit))
            }

        super.update(context)
    }
}

/** Fraction of the remaining scale closed per second; ~0.33s to arrive. Raise for a snappier pop. */
private const val EASE_SCALE_RATE = 14f

/** Close enough to snap onto the target. */
private const val EASE_SCALE_SETTLED = 0.002f

/**
 * How long [EaseScaleSystem] takes to settle — the time smoothing takes to close 99% of the distance.
 * Derived from the rate so it cannot drift from it: a deleted fortune is removed after it.
 */
internal val EASE_SCALE_SETTLE_MILLIS: Long = (ln(100f) / EASE_SCALE_RATE * 1000f).toLong()
