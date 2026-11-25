package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import androidx.annotation.MainThread

private const val TAG = "BackgroundMusic"

/** The music under the whole experience, looped. Drop another file in `assets/audio/` to change it. */
private const val BACKGROUND_MUSIC = "audio/oriental.wav"

/**
 * How loud the music plays, 0 to 1. Below the [Sound]s, which play at full volume, so the crack and
 * the reveal still stand out over it.
 */
private const val BACKGROUND_MUSIC_VOLUME = 0.25f

/**
 * The background music: [BACKGROUND_MUSIC] on a loop, flat — heard the same wherever the user is,
 * unlike the [Sound]s placed on an entity.
 *
 * It does not start by itself: [resume] and [pause] follow the app being in front or not (see
 * [HomeVolume]), so the music never keeps playing behind another app. Close it when its owner goes
 * away — the player holds a native decoder. A missing or unreadable file means no music, never a
 * crash.
 */
internal class BackgroundMusic(context: Context) : AutoCloseable {
    private val player: MediaPlayer? =
        try {
            context.assets.openFd(BACKGROUND_MUSIC).use { file ->
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(file.fileDescriptor, file.startOffset, file.length)
                    isLooping = true
                    setVolume(BACKGROUND_MUSIC_VOLUME, BACKGROUND_MUSIC_VOLUME)
                    prepare()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load \"$BACKGROUND_MUSIC\"; the app stays without music", e)
            null
        }

    /** Plays on from where it was paused, or from the start the first time. */
    @MainThread
    fun resume() {
        if (player?.isPlaying == false) player.start()
    }

    @MainThread
    fun pause() {
        if (player?.isPlaying == true) player.pause()
    }

    @MainThread
    override fun close() {
        player?.release()
    }
}
