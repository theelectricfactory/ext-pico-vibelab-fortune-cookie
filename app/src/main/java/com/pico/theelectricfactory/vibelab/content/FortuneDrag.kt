package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.SpatialDragValue
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture

/**
 * Pinch-and-drag a fortune, and throw it away over the trash can.
 *
 * A ray lands on whatever it hit — the paper's mesh, the message panel or the holder — so both the
 * filter and the handler walk up to the holder ([fortuneHolder]).
 *
 * Carried over the [trash], a fortune makes the can swell ([TrashTarget.hover]); carried off, it
 * settles back. Let go over it and the fortune is out of reach at once, and [onTrashed] is told its
 * id — burning it away (see `FortuneBurn.kt`) and deleting it is the caller's job. Only a drag that
 * **ends** over the can deletes: a cancelled one never does, since the user did not let go.
 *
 * Only the position is written here; the turn that follows where the fortune is in the volume is
 * [FortuneTurnSystem]'s job, and the can's swelling [EaseScaleSystem]'s. Keep this in a
 * `pointerInput` of its own: gestures sharing one block consume each other's events. It writes the
 * transform straight from the gesture callback — no Compose state in the loop, so a fortune follows
 * the hand without a recomposition.
 *
 * @param metersPerPixel drag deltas arrive in the view's pixels; a transform is in meters.
 * @param bounds where a fortune may be carried: past the volume's walls it would be clipped out of
 *   sight, so its centre is held inside — pulled toward the user, it stops at the front wall.
 * @param onDrop called with the fortune's id and where it was left, in its parent's (the scene's)
 *   space, **once, when it is let go** — never per frame. A cancelled drag reports too: the fortune
 *   has already moved, and it stays where it was left.
 * @param onTrashed called with a fortune's id when it is let go over the trash. The fortune is no
 *   longer grabbable by then; burning it and forgetting it is the caller's job.
 */
internal fun Modifier.fortuneDragGesture(
    context: Context,
    metersPerPixel: Float,
    bounds: FortuneBounds,
    trash: TrashTarget?,
    onDrop: (id: Int, position: Vector3) -> Unit,
    onTrashed: (id: Int) -> Unit,
): Modifier =
    pointerInput(metersPerPixel, bounds, trash, onDrop, onTrashed) {
        val isFortune = { entity: Entity -> entity.fortuneHolder() != null }

        // Whether the fortune being carried is over the trash right now. Kept here rather than in
        // Compose state: it changes mid-drag, and only the can's scale has to hear about it.
        var overTrash = false

        // The drag has already written the fortune's final position; reading it straight back off
        // the entity is what gets reported, so what is saved matches what is on screen.
        val drop: (SpatialDragValue) -> Unit = drop@{ drag ->
            if (overTrash) {
                overTrash = false
                trash?.hover(false)
            }
            val holder = drag.targetEntity?.fortuneHolder() ?: return@drop
            val id = holder.fortuneId() ?: return@drop
            val transform = holder.components[TransformComponent::class.java] ?: return@drop
            onDrop(id, transform.position)
        }

        val end: (SpatialDragValue) -> Unit = end@{ drag ->
            if (!overTrash) return@end drop(drag)
            overTrash = false
            trash?.hover(false)
            // It lands in the bowl, which rocks on its base for a moment.
            trash?.wobble()
            val holder = drag.targetEntity?.fortuneHolder() ?: return@end
            val id = holder.fortuneId() ?: return@end
            // Out of reach before it starts to burn, so it cannot be grabbed on its way out.
            holder.makeUninteractable()
            onTrashed(id)
        }

        detectSpatialDragGesture(
            context = context,
            targetedToEntity = TargetEntity.any(isFortune),
            onDragStart = { _, _ -> overTrash = false },
            onDragEnd = end,
            onDragCancel = drop,
        ) { drag ->
            val holder = drag.targetEntity?.fortuneHolder() ?: return@detectSpatialDragGesture
            // Taken hold of: the glitter round a fresh fortune fades away for good.
            holder.findEntity(SPARKLE_RINGS_NAME)?.dismissSparkles()
            val transform =
                holder.components[TransformComponent::class.java] ?: return@detectSpatialDragGesture
            val parent = holder.getParent() ?: return@detectSpatialDragGesture
            // The deltas are in the view's axes, which are the volume's — but the fortune hangs from
            // the scene, which is turned. So the move is made in the volume's frame and brought back
            // into the parent's: the fortune follows the hand however the scene is turned.
            val volume = holder.topmost()
            val here = parent.convertPositionTo(transform.position, volume)
            // View space has +Y down and 3D space +Y up, so that one axis flips.
            // Held inside the volume, so it is never carried out of sight.
            val moved =
                bounds.clamp(
                    Vector3(
                        here.x + drag.dragAmount.x * metersPerPixel,
                        here.y - drag.dragAmount.y * metersPerPixel,
                        here.z + drag.dragAmount.z * metersPerPixel,
                    )
                )
            transform.setPosition(volume.convertPositionTo(moved, parent))

            // Over the trash? Only a change is written, so the can's target is set once per crossing
            // rather than every frame.
            val over = trash?.catches(moved) == true
            if (over != overTrash) {
                overTrash = over
                trash?.hover(over)
            }
        }
    }
