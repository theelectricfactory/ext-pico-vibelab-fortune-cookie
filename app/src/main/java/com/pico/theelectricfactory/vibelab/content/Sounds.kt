package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.MainThread
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.theelectricfactory.vibelab.settings.AppSettings

private const val TAG = "Sounds"

/**
 * How big a placed sound's source is, for spatial audio — the SDK's default is 0.1. Object audio
 * fades with the square of the distance and is already at full volume, so a larger source is what
 * keeps the effects loud from where the user stands. Raise it for louder effects; the music is not
 * placed, so it is unaffected.
 */
private const val SFX_SOUND_RADIUS = 0.5f

/**
 * Every sound the app makes, and the file under `assets/` that each one plays.
 *
 * A null [assetPath] is a sound not recorded yet: playing it does nothing, so the call can be wired in
 * before the file exists. To add one, drop the file in `app/src/main/assets/audio/` and set its path.
 *
 * [delaySeconds] is how long after [Sounds.play] the sound actually starts — to line it up with
 * something on screen.
 */
internal enum class Sound(val assetPath: String?, val delaySeconds: Float = 0f) {
    /** The cookie breaking open, on the tap. Comes from the cookie. */
    CookieCrack("audio/Crunch.wav", delaySeconds = 0.6f),

    /** The fortune's message, played together with [CookieCrack]. Comes from the cookie. */
    RevealMessage("audio/MagicRevealMythic.wav"),

    /** A fortune let go over the trash can. Comes from the can itself — see [Sounds.emitFrom]. */
    Delete("audio/Delete.wav"),

    /** The fortune burning away, played together with [Delete]. Comes from the can too. */
    Burn("audio/burning.wav"),
}

/**
 * Plays the app's [Sound]s. Playing a sound that is still going starts it over.
 *
 * **Flat or from a place.** Every sound starts flat: one [MediaPlayer] each, prepared up front so a
 * play starts straight away, heard the same wherever the user's head is. [emitFrom] moves a sound onto
 * an entity instead, as SDK object audio ([ObjectAudioComponent]): it then comes from where that
 * entity stands — louder up close, from the left when the entity is on the left.
 *
 * `MediaPlayer` rather than `SoundPool` for the flat ones: SoundPool decodes each sound into a 1MB
 * buffer and truncates anything longer, and [Sound.RevealMessage] is longer than that.
 *
 * Close it when its owner goes away — every player holds a native decoder.
 */
internal class Sounds(context: Context) : AutoCloseable {
    private val flat: MutableMap<Sound, MediaPlayer> =
        Sound.entries
            .mapNotNull { sound ->
                val path = sound.assetPath ?: return@mapNotNull null
                load(context, path)?.let { sound to it }
            }
            .toMap(mutableMapOf())

    private val placed = mutableMapOf<Sound, Pair<AudioPlayerController, AudioResource>>()

    /** Runs the delayed plays — see [Sound.delaySeconds]. */
    private val handler = Handler(Looper.getMainLooper())

    /**
     * From now on [sound] comes from [source]: wherever it stands, and following it if it moves. Its
     * flat player is let go. If the SDK cannot take it, the sound stays flat rather than going silent.
     *
     * Object audio is mono only; a stereo file is mixed down to mono by the SDK.
     */
    @MainThread
    fun emitFrom(sound: Sound, source: Entity) {
        val path = sound.assetPath ?: return
        try {
            // An entity carries one kind of audio component, and it has to be there before
            // `prepareAudio`. Several sounds on one entity share it.
            if (source.components[ObjectAudioComponent::class.java] == null) {
                source.components.set(ObjectAudioComponent(soundRadiusLevel = SFX_SOUND_RADIUS))
            }
            val resource = AudioResource.load(sound.name, "asset://$path", LoadType.FROM_ASSETS)
            placed.remove(sound)?.let { (controller, old) -> controller.close(); old.close() }
            placed[sound] = source.prepareAudio(resource) to resource
            flat.remove(sound)?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Could not place \"$path\" on \"${source.getName()}\"; it stays flat", e)
        }
    }

    /** Plays [sound], after its [Sound.delaySeconds] — unless sounds are switched off (see [AppSettings]). */
    @MainThread
    fun play(sound: Sound) {
        if (!AppSettings.soundsEnabled) return
        if (sound.delaySeconds <= 0f) {
            playNow(sound)
            return
        }
        // Posted rather than slept on: the caller is a gesture handler and must not wait. Any still
        // pending when this closes are dropped in [close].
        handler.postDelayed({ playNow(sound) }, (sound.delaySeconds * 1000).toLong())
    }

    @MainThread
    private fun playNow(sound: Sound) {
        placed[sound]?.let { (controller, _) ->
            controller.seekTo(0)
            controller.play()
            return
        }
        val player = flat[sound] ?: return
        player.seekTo(0)
        player.start()
    }

    @MainThread
    override fun close() {
        handler.removeCallbacksAndMessages(null)
        flat.values.forEach { it.release() }
        flat.clear()
        placed.values.forEach { (controller, resource) ->
            controller.close()
            resource.close()
        }
        placed.clear()
    }

    private fun load(context: Context, assetPath: String): MediaPlayer? =
        try {
            context.assets.openFd(assetPath).use { file ->
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(file.fileDescriptor, file.startOffset, file.length)
                    prepare()
                }
            }
        } catch (e: Exception) {
            // A missing or unreadable file costs that one sound, never the app.
            Log.w(TAG, "Could not load \"$assetPath\"; it stays silent", e)
            null
        }
}
