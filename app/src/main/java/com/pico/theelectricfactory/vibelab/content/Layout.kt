package com.pico.theelectricfactory.vibelab.content

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.PhysicalLengthConverter

/*
 * Where everything in the volume stands — one place, plain numbers.
 *
 * Positions are in dp, in the volume's own space: the origin is the volume's centre, +X is right, +Y
 * up and +Z toward the user. The volume is 1800 × 1300 × 800dp (the manifest's `defaultsize`, mirrored
 * in [VOLUME_WIDTH], [VOLUME_HEIGHT] and [VOLUME_DEPTH]), so X runs from −900 to 900, Y from −650 to
 * 650 and Z from −400 to 400. Anything placed past those walls is clipped away. On this device 1dp is
 * 0.8mm.
 *
 * A panel's position is its centre. The scene's position is its origin, which is where the cookie
 * sits. The trash can's is the middle of its base.
 *
 * The turn is about Y, in degrees: positive turns a face toward the right, negative toward the left.
 * The tilt is about X, in degrees: positive tips the top toward the user, so they see into it.
 */

/** The volume's size, as the manifest's `defaultsize` declares it. Change both together. */
internal val VOLUME_WIDTH = 1800.dp
internal val VOLUME_HEIGHT = 1300.dp
internal val VOLUME_DEPTH = 800.dp

/**
 * How far a fortune's centre keeps from each wall of the volume while it is dragged, in meters: half
 * its paper (about 15 × 4.5 cm), with room for the turn it takes toward the user, so no part of it is
 * ever clipped.
 */
private val FORTUNE_WALL_MARGIN = Vector3(0.09f, 0.04f, 0.09f)

/** The box a fortune's centre must stay in, in the volume's space, in meters — see [clamp]. */
internal class FortuneBounds(private val min: Vector3, private val max: Vector3) {
    /** [position], pulled back inside the box on every axis it has crossed. */
    fun clamp(position: Vector3): Vector3 =
        Vector3(
            position.x.coerceIn(min.x, max.x),
            position.y.coerceIn(min.y, max.y),
            position.z.coerceIn(min.z, max.z),
        )
}

/** The volume, less [FORTUNE_WALL_MARGIN] on every side. */
internal fun fortuneBounds(converter: PhysicalLengthConverter): FortuneBounds {
    fun half(value: Dp) = converter.dpToLength(value, LengthUnit.Meters) / 2
    val half = Vector3(half(VOLUME_WIDTH), half(VOLUME_HEIGHT), half(VOLUME_DEPTH))
    return FortuneBounds(
        min = Vector3(-half.x + FORTUNE_WALL_MARGIN.x, -half.y + FORTUNE_WALL_MARGIN.y, -half.z + FORTUNE_WALL_MARGIN.z),
        max = Vector3(half.x - FORTUNE_WALL_MARGIN.x, half.y - FORTUNE_WALL_MARGIN.y, half.z - FORTUNE_WALL_MARGIN.z),
    )
}

/** A spot in the volume, in dp, a turn about Y and a tilt about X, in degrees. */
internal data class Placement(
    val x: Dp,
    val y: Dp,
    val z: Dp,
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
)

/** The 3D "Reveal your fortune" title — its centre. */
internal val REVEAL_TITLE_PLACEMENT = Placement(x = (-300).dp, y = 292.dp, z = (-100).dp, yawDegrees = 15f)

/** The scene — and so the cookie, at its origin. The fortunes hang from it and move with it. */
internal val SCENE_PLACEMENT = Placement(x = (-300).dp, y = 0.dp, z = (-100).dp, yawDegrees = 15f)

internal val NEXT_FORTUNE_PANEL_PLACEMENT =
    Placement(x = (-260).dp, y = (-300).dp, z = (60).dp, yawDegrees = 18f)

/**
 * Settings: over the next-fortune panel, in the same spot and turn, a little nearer the user — it
 * covers the countdown while it is open.
 */
internal val SETTINGS_PANEL_PLACEMENT =
    NEXT_FORTUNE_PANEL_PLACEMENT.copy(z = NEXT_FORTUNE_PANEL_PLACEMENT.z + 40.dp)

/** The 3D "Old messages" title — its centre. */
internal val OLD_MESSAGES_TITLE_PLACEMENT =
    Placement(x = 333.dp, y = 343.dp, z = (-148).dp, yawDegrees = -10f)

/** Tipped a little toward the user, like the plate, so they see into the bowl. */
internal val TRASH_CAN_PLACEMENT = Placement(x = 320.dp, y = (-320).dp, z = 0.dp, pitchDegrees = 10f)

/**
 * The first-run introduction: in the middle of the volume and well forward, in front of everything,
 * facing the user straight on.
 */
internal val INTRO_PANEL_PLACEMENT = Placement(x = 0.dp, y = 40.dp, z = 200.dp)

/*
 * The how-to hints (see `Hints.kt`), each by what it explains. A hint is [HINT_WIDTH] wide and as
 * tall as its text.
 */

/** Left of the cookie, turned toward the user like the scene. */
internal val OPEN_COOKIE_HINT_PLACEMENT =
    Placement(x = (-505).dp, y = 70.dp, z = (-40).dp, yawDegrees = 20f)

/** Over the bowl it is about, turned a little left. */
internal val DISCARD_HINT_PLACEMENT = Placement(x = 320.dp, y = (-150).dp, z = 20.dp, yawDegrees = -10f)

/** Under the "Old messages" title, in its turn. */
internal val KEEP_HINT_PLACEMENT = Placement(x = 333.dp, y = 252.dp, z = (-130).dp, yawDegrees = -10f)

/** A box in the volume, in dp: the left/right and bottom/top edges. Depth does not matter. */
internal data class Area(val left: Dp, val right: Dp, val bottom: Dp, val top: Dp)

/**
 * Where the kept fortunes go: the upper right of the volume, under the "Old messages" title. A
 * fortune left here completes the keep hint.
 */
internal val KEEP_AREA = Area(left = 0.dp, right = 650.dp, bottom = 60.dp, top = 500.dp)

/** Whether [position] — in the volume's space, in meters — is inside this area. */
internal fun Area.contains(position: Vector3, converter: PhysicalLengthConverter): Boolean {
    fun meters(value: Dp) = converter.dpToLength(value, LengthUnit.Meters)
    return position.x in meters(left)..meters(right) && position.y in meters(bottom)..meters(top)
}

/**
 * A gold star: where its centre stands, and its scale — uniform, 1 being the size it was modelled at,
 * about 18cm tall.
 */
internal data class GoldStarSpot(val placement: Placement, val scale: Float)

/** One gold star per entry. Add or remove entries for more or fewer stars. */
internal val GOLD_STARS =
    listOf(
        GoldStarSpot(Placement(x = (-600).dp, y = 360.dp, z = (-30).dp, yawDegrees = 0f), scale = 0.3f),
        GoldStarSpot(Placement(x = (-550).dp, y = 250.dp, z = (20).dp, yawDegrees = 0f), scale = 0.5f),
        GoldStarSpot(Placement(x = (20).dp, y = 270.dp, z = (-100).dp, yawDegrees = 15f), scale = 0.45f),
        GoldStarSpot(Placement(x = (-70).dp, y = 230.dp, z = (-250).dp, yawDegrees = 0f), scale = 0.2f),
        GoldStarSpot(Placement(x = (20).dp, y = 180.dp, z = (-150).dp, yawDegrees = 10f), scale = 0.3f),
        
    )

/** Stands this entity at [placement]: the position, converted from dp to meters, the turn and tilt. */
internal fun Entity.placeAt(placement: Placement, converter: PhysicalLengthConverter) {
    fun meters(value: Dp) = converter.dpToLength(value, LengthUnit.Meters)
    components[TransformComponent::class.java]
        ?.setPosition(Vector3(meters(placement.x), meters(placement.y), meters(placement.z)))
        ?.setEulerAngles(EulerAngles(pitch = placement.pitchDegrees, yaw = placement.yawDegrees))
}
