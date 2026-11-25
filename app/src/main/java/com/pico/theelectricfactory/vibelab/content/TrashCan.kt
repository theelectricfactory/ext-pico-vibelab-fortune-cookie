package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/** The trash model — a bowl — loaded straight from the APK's assets like the fortune papers. */
private const val TRASH_CAN_MODEL = "asset://models/trash_can.glb"

/**
 * Loads the trash bowl at [TRASH_CAN_SCALE]. Where it stands is [TRASH_CAN_PLACEMENT], in `Layout.kt`.
 *
 * At scale 1 the bowl is about 1.9m wide and 90cm tall, with its origin at its centre. The model is
 * lifted by [TRASH_MODEL_LIFT] inside the holder, so the holder's origin is the middle of the bowl's
 * base and [TRASH_CAN_PLACEMENT] says where the base sits.
 *
 * **The model hangs inside a holder, and the holder is what gets placed.** Writing a position and
 * turn straight onto the model's root would wipe whatever transform it was exported with. Placement,
 * turn and scale go on the holder; the model keeps its own transform underneath.
 *
 * Between the two sits the **wobble** — what [TrashTarget.wobble] tips about, so the bowl rocks on its
 * base ([BowlWobbleSystem]) without touching the holder's placement or swell.
 */
internal suspend fun loadTrashCan(): Entity {
    val model = Entity.loadSuspend(TRASH_CAN_MODEL)
    val lift =
        Entity().apply {
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, TRASH_MODEL_LIFT, 0f))
            addChild(model)
        }
    val wobble =
        Entity().apply {
            setName(TRASH_WOBBLE_NAME)
            components.set(BowlWobbleComponent())
            addChild(lift)
        }
    return Entity().apply {
        setName(TRASH_CAN_NAME)
        components[TransformComponent::class.java]?.setScaleVector(Vector3(TRASH_CAN_SCALE))
        // Starts at full size; [TrashTarget.hover] swells it while a fortune is over it.
        components.set(
            EaseScaleComponent().apply {
                unit = TRASH_CAN_SCALE
                target = TRASH_SCALE_IDLE
            }
        )
        addChild(wobble)
    }
}

/**
 * The trash can as a drop target: where its catch area is, and the can to swell while a fortune is
 * over it.
 *
 * **The catch area is a box, not a physics collider.** The drag asks, with the fortune's position,
 * whether it is inside ([catches]); nothing has to collide. A real collider on the can would also
 * catch the controller's ray, so the can would light up and swallow taps as if it were grabbable.
 *
 * The box is the can's measured size plus [TRASH_CATCH_MARGIN_METERS] on every side, so a fortune
 * does not have to touch the can itself. It is read once, at the can's resting size, so swelling the
 * can never grows the area — that would make a fortune hard to pull back out.
 */
internal class TrashTarget(
    private val entity: Entity,
    private val center: Vector3,
    private val halfExtents: Vector3,
) {
    /** Is a fortune at [pointInVolume] — in the volume's own frame — over the trash? */
    fun catches(pointInVolume: Vector3): Boolean =
        abs(pointInVolume.x - center.x) <= halfExtents.x &&
            abs(pointInVolume.y - center.y) <= halfExtents.y &&
            abs(pointInVolume.z - center.z) <= halfExtents.z

    /** Something has landed in the bowl: it rocks on its base for a moment — see [BowlWobbleSystem]. */
    fun wobble() {
        entity.findEntity(TRASH_WOBBLE_NAME)?.components?.get(BowlWobbleComponent::class.java)?.start()
    }

    /** A fortune has moved onto the trash, or off it: swell, or settle back. Call only on a change. */
    fun hover(over: Boolean) {
        entity.components[EaseScaleComponent::class.java]?.target =
            if (over) TRASH_SCALE_HOVER else TRASH_SCALE_IDLE
    }
}

/**
 * Builds the trash can's drop target. Call once the can has been placed and added to the scene, so
 * its measured bounds are where it stands.
 */
internal fun Entity.toTrashTarget(): TrashTarget {
    val bounds = getVisualBounds(relativeTo = topmost(), recursive = true, enabledOnly = true)
    val margin = TRASH_CATCH_MARGIN_METERS
    return TrashTarget(
        entity = this,
        center = bounds.center,
        halfExtents =
            Vector3(
                bounds.size.x / 2 + margin,
                bounds.size.y / 2 + margin,
                bounds.size.z / 2 + margin,
            ),
    )
}

/** Named so nothing mistakes it for part of the scene or a fortune. */
private const val TRASH_CAN_NAME = "trash_can"

/** The trash bowl's scale, uniform. 1 is the size it was modelled at; 0.105 is about 20cm wide. */
private const val TRASH_CAN_SCALE = 0.105f

/** Half the bowl's modelled height, so its base — not its centre — sits at the holder's origin. */
private const val TRASH_MODEL_LIFT = 0.4528f

/** The can at rest, and swollen while a fortune is over it — "let go now and it's gone". */
private const val TRASH_SCALE_IDLE = 1f
private const val TRASH_SCALE_HOVER = 1.25f

/**
 * How far the catch area reaches past the can on every side, in meters. Larger makes it easier to
 * drop a fortune in, and easier to drop one in by accident.
 */
private const val TRASH_CATCH_MARGIN_METERS = 0.05f

/** The entity the bowl rocks on — see [loadTrashCan]. */
private const val TRASH_WOBBLE_NAME = "trash_wobble"

/**
 * A bowl rocking on its base: how long since it was set going, and which way round it rolls. Idle
 * until [start], and idle again once [BOWL_WOBBLE_SECONDS] are up.
 */
internal class BowlWobbleComponent : Component() {
    var elapsedSeconds: Float = BOWL_WOBBLE_SECONDS
    var startAngle: Float = 0f
    var direction: Float = 1f

    /** Sets it rocking from the start, leaning a new way each time. Restarts one already rocking. */
    fun start() {
        elapsedSeconds = 0f
        startAngle = (Math.random() * 2 * PI).toFloat()
        direction = if (Math.random() < 0.5) 1f else -1f
    }

    override fun clone(): Component =
        BowlWobbleComponent().also {
            it.elapsedSeconds = elapsedSeconds
            it.startAngle = startAngle
            it.direction = direction
        }
}

/**
 * Rocks every wobbling bowl on its base, the way a bowl set down hard does: it leans over, and the
 * way it leans rolls round and round its rim while the lean dies away, until it sits still.
 *
 * The lean is a tilt about X and Z only — never a turn about Y. Its size decays from
 * [BOWL_WOBBLE_MAX_DEGREES] and its direction circles [BOWL_WOBBLE_TURNS_PER_SECOND] times a second,
 * speeding up as it settles. The wobble entity's origin is the middle of the bowl's base, so that is
 * what it tips about.
 *
 * Registered and unregistered by [HomeVolume], like [EaseScaleSystem].
 */
internal class BowlWobbleSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(BowlWobbleComponent::class.java))
            .forEach { entity ->
                val wobble = entity.components[BowlWobbleComponent::class.java] ?: return@forEach
                if (wobble.elapsedSeconds >= BOWL_WOBBLE_SECONDS) return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                wobble.elapsedSeconds += context.deltaTime
                val t = wobble.elapsedSeconds
                if (t >= BOWL_WOBBLE_SECONDS) {
                    transform.setEulerAngles(EulerAngles())
                    return@forEach
                }
                // Rises over the first instant rather than snapping over, then dies away.
                val lean =
                    BOWL_WOBBLE_MAX_DEGREES * (1f - exp(-t / BOWL_WOBBLE_RISE_SECONDS)) *
                        exp(-t / BOWL_WOBBLE_DECAY_SECONDS)
                // The rim rolls faster as the lean shrinks, like a coin settling.
                val turns = BOWL_WOBBLE_TURNS_PER_SECOND * (t + t * t / BOWL_WOBBLE_SECONDS)
                val angle = wobble.startAngle + wobble.direction * turns * 2f * PI.toFloat()
                transform.setEulerAngles(
                    EulerAngles(pitch = lean * cos(angle), roll = lean * sin(angle))
                )
            }

        super.update(context)
    }
}

/** How far the bowl leans at most, in degrees, just after something lands in it. */
private const val BOWL_WOBBLE_MAX_DEGREES = 9f

/** How long the bowl rocks before it sits still. */
private const val BOWL_WOBBLE_SECONDS = 1.4f

/** How quickly the lean dies away; lower settles sooner. */
private const val BOWL_WOBBLE_DECAY_SECONDS = 0.45f

/** How quickly it tips over at the start; lower is a harder knock. */
private const val BOWL_WOBBLE_RISE_SECONDS = 0.04f

/** How many times a second the lean rolls round the rim, at the start. */
private const val BOWL_WOBBLE_TURNS_PER_SECOND = 2.2f
