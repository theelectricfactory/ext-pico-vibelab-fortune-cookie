package com.pico.theelectricfactory.vibelab.content

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlinx.coroutines.delay

/**
 * Where a fresh fortune first appears, from the cookie's middle, in the scene's space (in meters):
 * a little to the left. Only where it sets off from — where it comes to rest is unchanged.
 */
private val FORTUNE_SPAWN_OFFSET = Vector3(-0.015f, 0f, 0f)

/**
 * How far from the volume's centre a fortune reaches its full turn about Y — half the container's
 * 1300dp width, so the turn tops out at the walls. Lower it for a fortune to turn fully sooner.
 */
private val FORTUNE_YAW_RANGE = 650.dp

/**
 * A fortune to put in the scene: either a fresh one out of the cookie, or one restored from a previous
 * session ([restoredPosition] set).
 *
 * [messageKey] (with [message], its English text, as the fallback — see [SavedFortune]),
 * [modelUri] and [tiltDegrees] are picked once — at the tap, or read back from the store —
 * so a fortune looks the same every time it is shown. A fresh one waits [releaseAfterSeconds] inside
 * the cookie before floating out: the length of the cookie's crack.
 */
internal data class FortuneSpawn(
    val id: Int,
    val messageKey: String?,
    val message: String,
    val modelUri: String,
    val tiltDegrees: Float,
    val releaseAfterSeconds: Float = 0f,
    /** Where a restored fortune was left, in the scene's space; null for a fresh one. */
    val restoredPosition: Vector3? = null,
    /**
     * Where a fresh fortune comes to rest, in the scene's space — picked clear of the others (see
     * [HomeVolume]); null for the default spot.
     */
    val restPosition: Vector3? = null,
)

/** A saved fortune, ready to be put back where it was left. */
internal fun SavedFortune.toSpawn() =
    FortuneSpawn(
        id = id,
        messageKey = messageKey,
        message = message,
        modelUri = modelUri,
        tiltDegrees = tiltDegrees,
        restoredPosition = position,
    )

/**
 * Every fortune that has come out of the cookie.
 *
 * Its own composable on purpose: the list has to be *read* somewhere, and reading it inside
 * [HomeVolume] would make every new fortune recompose the whole volume — which rebuilds the
 * `SpatialView`'s `attachments` lambda and calls `setContent` on every panel. Reading it here keeps
 * the recomposition to this node. `key(id)` ties each fortune's panel and entity to that fortune.
 */
@Composable
internal fun Fortunes(
    spawns: List<FortuneSpawn>,
    cookie: Entity?,
    parent: Entity?,
    restPosition: Vector3,
    burning: Set<Int>,
    burnMaterials: BurnMaterials?,
    onRevealed: (SavedFortune) -> Unit,
) {
    spawns.forEach { spawn ->
        key(spawn.id) {
            FortuneEntity(
                spawn, cookie, parent, restPosition, spawn.id in burning, burnMaterials, onRevealed,
            )
        }
    }
}

/**
 * One fortune in the scene.
 *
 * A fresh one is spawned inside [cookie] the moment the cookie is tapped (see [spawnFortune]),
 * released once the cookie has cracked ([FortuneSpawn.releaseAfterSeconds]), and its message fades
 * in once the paper lies open. When it lands it counts as revealed, and [onRevealed] hands it to the
 * store. A restored one skips all that: it appears where it was left, open and grabbable.
 *
 * Emits no layout node — it only owns an entity's lifetime — so it sits beside the `SpatialView`
 * without touching the 2D layout.
 *
 * The message is an [attachmentPanelComponent] rather than an `AttachmentPanel` in the `SpatialView`'s
 * `attachments` lambda, which is torn down and rebuilt on every recomposition. It hangs on a child of
 * the **holder**, beside the paper rather than under it: the holder is what floats out of the cookie,
 * so the message travels with the paper, but the paper's skinning never reaches it. It sits
 * at [FORTUNE_LABEL_POSITION] from the start, hidden until the reveal — which is also when the
 * fortune becomes grabbable.
 *
 * Once [burning] — thrown in the trash — paper and message burn away together, the paper in a copy of
 * the burn material from [burnMaterials] (see `FortuneBurn.kt`). Removing it from the scene is the caller's, once the burn is over.
 */
@Composable
private fun FortuneEntity(
    spawn: FortuneSpawn,
    cookie: Entity?,
    parent: Entity?,
    restPosition: Vector3,
    burning: Boolean,
    burnMaterials: BurnMaterials?,
    onRevealed: (SavedFortune) -> Unit,
) {
    val id = spawn.id
    var revealed by remember { mutableStateOf(false) }
    val alpha by
        animateFloatAsState(
            targetValue = if (revealed) 1f else 0f,
            animationSpec = tween(FORTUNE_REVEAL_MILLIS),
            label = "fortune-reveal",
        )

    val burn by
        animateFloatAsState(
            targetValue = if (burning) 1f else 0f,
            animationSpec = tween(FORTUNE_BURN_MILLIS, easing = LinearEasing),
            label = "fortune-burn",
        )

    // The list is written in ordinary case; the fortune prints its message in capitals. Looked up in
    // the app's current language, so a language switch rewrites every fortune's paper at once.
    val text = fortuneMessageText(spawn.messageKey, spawn.message)
    val message = remember(text) { text.uppercase() }

    // In meters, not dp: the panel has to match a physical sheet of paper.
    val label =
        attachmentPanelComponent(
            size =
                panelSize(
                    width = FORTUNE_LABEL_WIDTH_METERS,
                    height = FORTUNE_LABEL_HEIGHT_METERS,
                    lengthUnit = LengthUnit.Meters,
                )
        ) {
            FortuneLabel(message, alpha, burn)
        }
    val handle = remember { FortuneHandle() }

    // How far from the volume's centre a fortune turns fully about Y: the volume's half-width, so the
    // turn reaches its maximum at the walls.
    val yawRangeMeters =
        LocalPhysicalLengthConverter.current.dpToLength(FORTUNE_YAW_RANGE, LengthUnit.Meters)

    // `cookie` and `parent` start null — `initial` loads the scene — so the effect keys on them and
    // re-runs once they land. The guard stops a second pass from spawning twice.
    LaunchedEffect(id, cookie, parent) {
        if (parent == null || handle.fortune != null) return@LaunchedEffect
        val restored = spawn.restoredPosition
        // A fresh fortune sets off from inside the cookie; a restored one only needs the scene.
        val start =
            restored
                ?: cookie?.convertPositionTo(Vector3(0f, 0f, 0f), parent)?.plus(FORTUNE_SPAWN_OFFSET)
                ?: return@LaunchedEffect

        val fortune =
            spawnFortune(
                id = id,
                modelUri = spawn.modelUri,
                tiltDegrees = spawn.tiltDegrees,
                start = start,
                parent = parent,
                restPosition = restored ?: spawn.restPosition ?: restPosition,
                yawRangeMeters = yawRangeMeters,
            )
        handle.fortune = fortune

        val labelEntity =
            Entity().apply {
                setName("fortune_label_$id")
                components.set(label)
                components[TransformComponent::class.java]?.setPosition(FORTUNE_LABEL_POSITION)
            }
        fortune.holder.addChild(labelEntity)

        if (restored != null) {
            fortune.openAtOnce()
            revealed = true
            fortune.makeGrabbable()
            return@LaunchedEffect
        }

        delay((spawn.releaseAfterSeconds * 1000).toLong())
        fortune.release()

        delay((fortune.openAfterSeconds * 1000).toLong())
        revealed = true
        // Pale glitter circles the message just out; the drag dismisses it (see `FortuneDrag.kt`).
        fortune.holder.addChild(
            newSparkleRings(FORTUNE_SPARKLE_RINGS, FORTUNE_SPARK_COLORS, shown = true)
        )

        // Picking it up mid-flight would have the drag and the float fighting over its position.
        val untilLanded = (fortune.landsAfterSeconds - fortune.openAfterSeconds).coerceAtLeast(0f)
        delay((untilLanded * 1000).toLong())
        fortune.makeGrabbable()

        // Landed: revealed, and from now on kept across sessions.
        onRevealed(
            SavedFortune(
                id = id,
                messageKey = spawn.messageKey,
                message = spawn.message,
                modelUri = spawn.modelUri,
                tiltDegrees = spawn.tiltDegrees,
                position = fortune.holder.components[TransformComponent::class.java]?.position
                    ?: spawn.restPosition
                    ?: restPosition,
            )
        )
    }

    // The paper burns in its own copy of the burn material, alongside the message. Without one it
    // shrinks away instead, once the message's fire has got going; [EaseScaleSystem] does that.
    LaunchedEffect(burning) {
        if (!burning) return@LaunchedEffect
        val fortune = handle.fortune ?: return@LaunchedEffect
        fortune.holder.liftWithHeat()
        val material = burnMaterials?.newMaterial()
        if (material != null && fortune.burnPaper(material)) return@LaunchedEffect
        delay(FORTUNE_BURN_PAPER_DELAY_MILLIS)
        fortune.holder.components.set(EaseScaleComponent().apply { target = 0f })
    }

    DisposableEffect(id) { onDispose { handle.fortune?.destroy() } }
}

/**
 * Holds the fortune across recompositions without being state — nothing recomposes on it, and
 * making it state would restart the effect that fills it.
 */
private class FortuneHandle {
    var fortune: Fortune? = null
}
