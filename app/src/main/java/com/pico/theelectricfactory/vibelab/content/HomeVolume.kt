package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.theelectricfactory.vibelab.settings.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * The app's root 3D content: the two 3D titles, the authored scene's cookie, the next-fortune
 * panel and the trash can — each standing where `Layout.kt` says.
 *
 * The panel pattern: `attachments` declares each panel with an `id`, `initial` looks the same `id`
 * back up as an entity, places it, and adds it to the scene. The `id` is the only link between the
 * two lambdas. Positions are in `Layout.kt`, and an [AttachmentPanel] declared without a `size` wraps
 * its content, so a panel's real size comes from Compose.
 *
 * The scene comes from the packed `editor-asset.bundle` — see [loadEditorScene]. Its `Cookie` node is the
 * fortune cookie: tapping it plays its crack animation ([CookieCrack]), and once that is over a
 * fortune floats out and unfolds (see [spawnFortune]); the user can then drag the fortune wherever
 * they want. Each fortune lives in
 * its own composable, [Fortunes], beside the `SpatialView`.
 *
 * State lives here and the panels stay stateless — add more `AttachmentPanel`s (or 3D entities via
 * `content.addEntity`) alongside the existing ones as the app grows.
 */
@Composable
fun HomeVolume() {
    var scene by remember { mutableStateOf<Entity?>(null) }
    var cookie by remember { mutableStateOf<Entity?>(null) }
    var trash by remember { mutableStateOf<TrashTarget?>(null) }
    // Copies of the paper's burn material, one per fortune thrown away; keeps the bundle open.
    var burnMaterials by remember { mutableStateOf<BurnMaterials?>(null) }
    // Closes the copy it was keyed on: reading `burnMaterials` in onDispose would see the *new* one
    // once it lands, and close that instead.
    DisposableEffect(burnMaterials) {
        val materials = burnMaterials
        onDispose { materials?.close() }
    }
    // Only ever *written* here, never read: [Fortunes] reads it, so a new fortune recomposes that
    // node alone rather than this whole volume and its panels.
    val fortuneSpawns = remember { mutableStateListOf<FortuneSpawn>() }
    // The fortunes thrown in the trash and burning away, by id. Read by [Fortunes] alone, like the spawns.
    val burning = remember { mutableStateSetOf<Int>() }
    val crack = remember(cookie) { cookie?.let { CookieCrack(it) } }
    DisposableEffect(crack) { onDispose { crack?.close() } }
    var revealTitle by remember { mutableStateOf<AnimatedTitle?>(null) }
    DisposableEffect(revealTitle) { onDispose { revealTitle?.close() } }
    var oldMessagesTitle by remember { mutableStateOf<AnimatedTitle?>(null) }
    DisposableEffect(oldMessagesTitle) { onDispose { oldMessagesTitle?.close() } }
    // Closed and tappable while a fortune is waiting, open and untouchable otherwise.
    // Gold glitter circling the cookie while a fortune waits in it — shown and hidden by the gate.
    var cookieSparkles by remember { mutableStateOf<Entity?>(null) }
    val gate =
        remember(cookie, crack, cookieSparkles) {
            val whole = cookie
            if (whole != null && crack != null) {
                CookieGate(whole, crack, cookieSparkles)
            } else null
        }

    // Turns each fortune to follow where it is in the volume. Registration is global to the process
    // rather than owned by a scene, so it has to be undone — hence a DisposableEffect, not `initial`.
    DisposableEffect(Unit) {
        EcsSystem.register(FortuneTurnSystem::class.java)
        EcsSystem.register(EaseScaleSystem::class.java)
        EcsSystem.register(StarTwinkleSystem::class.java)
        EcsSystem.register(StarDriftSystem::class.java)
        EcsSystem.register(PaperBurnSystem::class.java)
        EcsSystem.register(BowlWobbleSystem::class.java)
        EcsSystem.register(HeatLiftSystem::class.java)
        EcsSystem.register(FlameFlickerSystem::class.java)
        EcsSystem.register(SparkleRingSystem::class.java)
        EcsSystem.register(LanternFlickerSystem::class.java)
        EcsSystem.register(LanternSwaySystem::class.java)
        EcsSystem.register(LightSweepSystem::class.java)
        EcsSystem.register(StarDustSystem::class.java)
        onDispose {
            EcsSystem.unregister(LanternFlickerSystem::class.java)
            EcsSystem.unregister(LanternSwaySystem::class.java)
            EcsSystem.unregister(LightSweepSystem::class.java)
            EcsSystem.unregister(StarDustSystem::class.java)
            EcsSystem.unregister(FlameFlickerSystem::class.java)
            EcsSystem.unregister(SparkleRingSystem::class.java)
            EcsSystem.unregister(HeatLiftSystem::class.java)
            EcsSystem.unregister(BowlWobbleSystem::class.java)
            EcsSystem.unregister(PaperBurnSystem::class.java)
            EcsSystem.unregister(StarDriftSystem::class.java)
            EcsSystem.unregister(StarTwinkleSystem::class.java)
            EcsSystem.unregister(FortuneTurnSystem::class.java)
            EcsSystem.unregister(EaseScaleSystem::class.java)
        }
    }

    val context = LocalContext.current

    // Revealed fortunes outlive the session: the store mints their ids and keeps what they say, which
    // paper they are and where they were left. Loaded once, and put back where they were.
    val store = remember { FortuneStore(context.applicationContext) }
    DisposableEffect(store) { onDispose { store.close() } }
    val sounds = remember { Sounds(context.applicationContext) }
    DisposableEffect(sounds) { onDispose { sounds.close() } }
    // Plays while the app is in front and music is on — see [MusicPlayback].
    val music = remember { BackgroundMusic(context.applicationContext) }
    DisposableEffect(music) { onDispose { music.close() } }
    MusicPlayback(music)

    // The settings panel, shown over the next-fortune panel while open. Written by the two buttons and
    // read only inside the effect below, so opening it never recomposes this volume.
    val settingsOpen = remember { mutableStateOf(false) }
    var settingsPanel by remember { mutableStateOf<Entity?>(null) }
    LaunchedEffect(settingsPanel) {
        val panel = settingsPanel ?: return@LaunchedEffect
        snapshotFlow { settingsOpen.value }.collect { open -> panel.enabled = open }
    }
    val onOpenSettings: () -> Unit = remember { { settingsOpen.value = true } }
    val onCloseSettings: () -> Unit = remember { { settingsOpen.value = false } }
    // The how-to hints (see `Hints.kt`). Each shows once what it explains is possible — the cookie
    // ready to open; a fortune out to throw away or keep — until its action is taken or its × closes
    // it. Both conditions are written here and read only in the effect that shows the hint panels,
    // so a hint coming or going never recomposes this volume.
    val hints = remember { HintStore(context.applicationContext) }

    // The first-run introduction: open by itself until it is closed once (× or start button), and
    // from Settings at any time after. The hints wait while it is up, so the first thing the user
    // sees is the welcome alone. Read only in effects, like `settingsOpen`.
    val introOpen = remember { mutableStateOf(!hints.isIntroDone) }

    val fortuneReady = remember { mutableStateOf(false) }
    val fortuneOut = remember { mutableStateOf(false) }
    var hintPanels by remember { mutableStateOf<Map<Hint, Entity>>(emptyMap()) }
    LaunchedEffect(hintPanels) {
        coroutineScope {
            hintPanels.forEach { (hint, panel) ->
                launch {
                    snapshotFlow {
                        val possible =
                            when (hint) {
                                Hint.OpenCookie -> fortuneReady.value
                                Hint.Discard, Hint.Keep -> fortuneOut.value
                            }
                        possible && !hints.isDone(hint) && !introOpen.value
                    }
                        .collect { shown -> panel.enabled = shown }
                }
            }
        }
    }
    val onCloseHint: (Hint) -> Unit = remember(hints) { { hint -> hints.complete(hint) } }

    var introPanel by remember { mutableStateOf<Entity?>(null) }
    LaunchedEffect(introPanel) {
        val panel = introPanel ?: return@LaunchedEffect
        snapshotFlow { introOpen.value }.collect { open -> panel.enabled = open }
    }
    val onCloseIntro: () -> Unit =
        remember(hints) {
            {
                introOpen.value = false
                hints.completeIntro()
            }
        }
    val onShowIntro: () -> Unit =
        remember {
            {
                settingsOpen.value = false
                introOpen.value = true
            }
        }

    LaunchedEffect(store) {
        val saved = store.load()
        fortuneSpawns.addAll(saved.map { it.toSpawn() })
        if (saved.isNotEmpty()) fortuneOut.value = true
    }
    // A fortune just landed: kept from now on, and there is something to throw away or keep.
    val onFortuneRevealed: (SavedFortune) -> Unit =
        remember(store) {
            { fortune ->
                store.save(fortune)
                fortuneOut.value = true
            }
        }
    val converter = LocalPhysicalLengthConverter.current
    val onFortuneDropped: (Int, Vector3) -> Unit =
        remember(store, hints, converter) {
            { id, position ->
                store.updatePosition(id, position)
                // [position] is in the scene's space; the keep area is in the volume's.
                val sceneRoot = scene
                val volume = sceneRoot?.getParent()
                if (sceneRoot != null && volume != null &&
                    KEEP_AREA.contains(sceneRoot.convertPositionTo(position, volume), converter)
                ) {
                    hints.complete(Hint.Keep)
                }
            }
        }
    // Thrown away: forgotten by the store at once, burnt away (see `FortuneBurn.kt`), and removed
    // from the scene once the burn is over — dropping it from the list is what destroys its entity
    // (see [FortuneEntity]).
    val scope = rememberCoroutineScope()
    val onFortuneTrashed: (Int) -> Unit =
        remember(store, sounds, hints) {
            { id ->
                hints.complete(Hint.Discard)
                sounds.play(Sound.Delete)
                sounds.play(Sound.Burn)
                store.delete(id)
                burning += id
                scope.launch {
                    delay(FORTUNE_BURN_TOTAL_MILLIS)
                    fortuneSpawns.removeAll { it.id == id }
                    burning -= id
                }
            }
        }

    // One fortune per wait, the waits growing with each opening (see `FortuneStore.kt`). The
    // countdown's seconds are a State the next-fortune panel reads inside itself, so the tick
    // recomposes that panel alone — never this volume. The same tick keeps the cookie in step: open
    // while waiting, closed again the moment the wait is up.
    val secondsLeft = remember { mutableIntStateOf(0) }
    LaunchedEffect(gate) {
        val cookieGate = gate ?: return@LaunchedEffect
        while (!store.isLoaded) delay(FORTUNE_TICK_MILLIS)
        while (true) {
            val left = store.millisUntilNextFortune(System.currentTimeMillis())
            secondsLeft.intValue = ((left + 999) / 1000).toInt()
            fortuneReady.value = left <= 0
            cookieGate.sync(open = left > 0)
            delay(FORTUNE_TICK_MILLIS)
        }
    }

    val density = LocalDensity.current

    // Drag deltas arrive in view pixels and a transform is in meters: one scalar bridges them.
    val metersPerPixel = converter.dpToLength(1.dp, LengthUnit.Meters) / density.density
    val fortuneBounds = remember(converter) { fortuneBounds(converter) }

    SpatialView(
        // `fillMaxSize` is load-bearing: a spatial gesture reaches the SDK inside an ordinary
        // Compose pointer event, dispatched by 2D layout bounds, and a `SpatialView` does not size
        // itself. Unsized, its hit region is far smaller than the volume and taps and grabs work
        // only from some angles.
        //
        // Tap and drag live in separate pointerInput blocks: recognizers sharing one block consume
        // each other's events. The tap block restarts once the cookie has loaded.
        modifier =
            Modifier.fillMaxSize()
                .pointerInput(cookie) {
                    val target = cookie ?: return@pointerInput
                    detectSpatialTapGesture(context, TargetEntity.hit(target)) {
                        // Only once the saved fortunes are read — an id minted before then could
                        // collide with a saved one's — and only when a fortune is due. The open
                        // cookie has no collider, so this is a second line of defence.
                        val now = System.currentTimeMillis()
                        if (!store.isLoaded || store.millisUntilNextFortune(now) > 0) {
                            return@detectSpatialTapGesture
                        }
                        store.markOpened(now)
                        hints.complete(Hint.OpenCookie)
                        gate?.openNow()
                        sounds.play(Sound.CookieCrack)
                        sounds.play(Sound.RevealMessage)
                        // The fortune is created at once, inside the cookie, and waits there for
                        // crackSeconds before it floats out.
                        val crackSeconds = 0.6f
                        // No repeats until every message has come out — see [FortuneStore.pickMessageKey].
                        val messageKey = store.pickMessageKey(FORTUNE_MESSAGE_KEYS)
                        // Clear of every fortune already out, so two opened back to back never land
                        // inside one another: the kept ones where they were left, the ones still
                        // floating out where they are headed.
                        val occupied =
                            store.positions() +
                                fortuneSpawns
                                    .filter { !store.has(it.id) }
                                    .map { it.restoredPosition ?: it.restPosition ?: FORTUNE_REST_POSITION }
                        fortuneSpawns +=
                            FortuneSpawn(
                                id = store.newId(),
                                messageKey = messageKey,
                                message = englishFortuneMessage(messageKey).orEmpty(),
                                restPosition = freeRestPosition(occupied),
                                modelUri = randomFortuneModelUri(),
                                tiltDegrees = randomFortuneTilt(),
                                releaseAfterSeconds = crackSeconds,
                            )
                    }
                }
                .fortuneDragGesture(
                    context,
                    metersPerPixel,
                    fortuneBounds,
                    trash,
                    onFortuneDropped,
                    onFortuneTrashed,
                ),
        initial = { content, attachments ->
            val sceneRoot = loadEditorScene()
            val cookieEntity = sceneRoot.findEntity(COOKIE_NODE)
            // Round the cookie's middle, hidden until the gate says a fortune is waiting.
            cookieEntity?.let { whole ->
                val middle = whole.getVisualBounds(relativeTo = sceneRoot, recursive = true).center
                cookieSparkles =
                    newSparkleRings(COOKIE_SPARKLE_RINGS, COOKIE_SPARK_COLORS, shown = false).apply {
                        components[TransformComponent::class.java]?.setPosition(middle)
                        sceneRoot.addChild(this)
                    }
            }
            BurnMaterials.hideHolder(sceneRoot)
            lightLanterns(sceneRoot)
            swayLanterns(sceneRoot)
            lightCandles(sceneRoot)
            noShadows(sceneRoot)
            burnMaterials = BurnMaterials.load()

            // Everything stands where `Layout.kt` says.
            sceneRoot.apply {
                placeAt(SCENE_PLACEMENT, converter)
                content.addEntity(this)
                scene = this
                // Its collider comes and goes with the wait — see [CookieGate].
                cookie = cookieEntity
            }
            // The crack and the reveal are heard from the cookie, not from everywhere.
            cookieEntity?.let {
                sounds.emitFrom(Sound.CookieCrack, it)
                sounds.emitFrom(Sound.RevealMessage, it)
            }

            attachments.entity(id = NEXT_FORTUNE_PANEL_ID)?.apply {
                placeAt(NEXT_FORTUNE_PANEL_PLACEMENT, converter)
                content.addEntity(this)
            }
            // Hidden until the settings button opens it — see `settingsOpen`.
            attachments.entity(id = SETTINGS_PANEL_ID)?.apply {
                placeAt(SETTINGS_PANEL_PLACEMENT, converter)
                enabled = false
                content.addEntity(this)
                settingsPanel = this
            }

            // The introduction, shown or hidden by `introOpen`.
            attachments.entity(id = INTRO_PANEL_ID)?.apply {
                placeAt(INTRO_PANEL_PLACEMENT, converter)
                enabled = false
                content.addEntity(this)
                introPanel = this
            }

            // The hints, each by what it explains, hidden until it should show — see `hintPanels`.
            hintPanels =
                HINT_PLACEMENTS.mapNotNull { (hint, placement) ->
                    attachments.entity(id = hint.panelId)?.apply {
                        placeAt(placement, converter)
                        enabled = false
                        content.addEntity(this)
                    }?.let { hint to it }
                }.toMap()

            revealTitle =
                AnimatedTitle.load(REVEAL_TITLE).apply {
                    entity.placeAt(REVEAL_TITLE_PLACEMENT, converter)
                    content.addEntity(entity)
                }
            oldMessagesTitle =
                AnimatedTitle.load(OLD_MESSAGES_TITLE).apply {
                    entity.placeAt(OLD_MESSAGES_TITLE_PLACEMENT, converter)
                    content.addEntity(entity)
                }

            // In the volume's own space, not the scene's, so moving the scene leaves it in place.
            val trashCan = loadTrashCan().apply { placeAt(TRASH_CAN_PLACEMENT, converter) }
            content.addEntity(trashCan)
            trash = trashCan.toTrashTarget()
            // Throwing a fortune away is heard from the can, not from everywhere.
            sounds.emitFrom(Sound.Delete, trashCan)
            sounds.emitFrom(Sound.Burn, trashCan)

            // Decoration only: no collider, so they never catch a tap or a drag.
            // Every so often a glint of light runs across the titles and stars.
            content.addEntity(newLightSweep())

            val stars = loadGoldStars(GOLD_STARS.map { it.scale })
            GOLD_STARS.zip(stars) { star, entity ->
                content.addEntity(
                    entity.apply {
                        placeAt(star.placement, converter)
                        // Golden dust round it, as wide as the star — see `StarDust.kt`.
                        addChild(newStarDust(STAR_DUST_RADIUS_PER_SCALE * star.scale))
                    }
                )
            }
        },
        attachments = {
            AttachmentPanel(id = NEXT_FORTUNE_PANEL_ID) {
                NextFortunePanel(
                    secondsLeft = { secondsLeft.intValue },
                    onOpenSettings = onOpenSettings,
                )
            }
            AttachmentPanel(id = SETTINGS_PANEL_ID) {
                SettingsPanel(onClose = onCloseSettings, onShowIntro = onShowIntro)
            }
            AttachmentPanel(id = INTRO_PANEL_ID) { IntroPanel(onClose = onCloseIntro) }
            Hint.entries.forEach { hint ->
                AttachmentPanel(id = hint.panelId) { HintPanel(hint, onClose = { onCloseHint(hint) }) }
            }
        },
    )

    Fortunes(
        fortuneSpawns,
        cookie,
        scene,
        FORTUNE_REST_POSITION,
        burning,
        burnMaterials,
        onRevealed = onFortuneRevealed,
    )
}

private const val NEXT_FORTUNE_PANEL_ID = "next_fortune_panel"
private const val SETTINGS_PANEL_ID = "settings_panel"
private const val INTRO_PANEL_ID = "intro_panel"

/** Each hint's panel id — see the `attachments` lambda. */
private val Hint.panelId: String
    get() = "hint_${key}_panel"

/** Where each hint stands — see `Layout.kt`. */
private val HINT_PLACEMENTS =
    mapOf(
        Hint.OpenCookie to OPEN_COOKIE_HINT_PLACEMENT,
        Hint.Discard to DISCARD_HINT_PLACEMENT,
        Hint.Keep to KEEP_HINT_PLACEMENT,
    )

/**
 * Plays [music] while the app is in front and music is switched on (see [AppSettings]); pauses it
 * behind another app, with the headset off, or the moment music is switched off.
 *
 * Its own composable so that toggling music recomposes this node alone, not the whole volume.
 */
@Composable
private fun MusicPlayback(music: BackgroundMusic) {
    val enabled = AppSettings.musicEnabled
    LifecycleResumeEffect(music, enabled) {
        if (enabled) music.resume()
        onPauseOrDispose { music.pause() }
    }
}

/** How often the countdown and the cookie's state are brought up to date. */
private const val FORTUNE_TICK_MILLIS = 250L

/** The scene node of the cookie. Renaming it in the Editor breaks this lookup. */
private const val COOKIE_NODE = "Cookie"


/**
 * Where a fortune comes to rest, in the scene's space (the cookie is at its origin): below the
 * cookie and in front of it, toward the user.
 */
private val FORTUNE_REST_POSITION = Vector3(0f, 0f, 0.16f)

/**
 * The resting spots a fresh fortune may take, in the scene's space: [FORTUNE_REST_POSITION] first,
 * then a cascade stepping right, down and toward the user, so a stack of unread fortunes shows each
 * one's message — and, at a different depth each, none can z-fight another.
 */
private val FORTUNE_REST_SLOTS =
    (0 until 5).map { i ->
        Vector3(
            FORTUNE_REST_POSITION.x + 0.04f * i,
            // Nearly a paper's height down, so the message on the one behind stays readable.
            FORTUNE_REST_POSITION.y - 0.035f * i,
            FORTUNE_REST_POSITION.z + 0.012f * i,
        )
    }

/** A fortune nearer a slot than this, in meters, takes it. */
private const val FORTUNE_REST_CLEARANCE = 0.012f

/**
 * The first of [FORTUNE_REST_SLOTS] no fortune in [occupied] is sitting in — or, when all are taken,
 * the one farthest from any of them.
 */
private fun freeRestPosition(occupied: List<Vector3>): Vector3 {
    fun distance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    }
    fun nearest(slot: Vector3) = occupied.minOfOrNull { distance(it, slot) } ?: Float.MAX_VALUE
    return FORTUNE_REST_SLOTS.firstOrNull { nearest(it) > FORTUNE_REST_CLEARANCE }
        ?: FORTUNE_REST_SLOTS.maxBy(::nearest)
}
