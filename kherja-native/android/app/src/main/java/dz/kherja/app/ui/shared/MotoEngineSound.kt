package dz.kherja.app.ui.shared

import android.content.Context
import android.media.MediaPlayer

/**
 * Motorcycle engine + horn sounds for the splash intro.
 *
 * Plays the bundled `res/raw/moto_engine.mp3` (engine loop, looping
 * for the whole intro) and `res/raw/moto_horn.mp3` (one loud horn
 * blast, played at the start of the video when the motorcycle
 * appears). If a file is ever absent, its sound silently does nothing
 * and the intro continues without it. Nothing is faked or synthesised.
 */
class MotoEngineSound(private val context: Context) {
    private var player: MediaPlayer? = null
    private var hornPlayer: MediaPlayer? = null

    /** Starts the engine loop. No-op when no `moto_engine.mp3` is bundled. */
    fun play() {
        val resId = context.resources.getIdentifier("moto_engine", "raw", context.packageName)
        if (resId == 0) return // No sound file bundled — intro plays silently.
        stopEngine()
        player = MediaPlayer.create(context, resId)?.apply {
            isLooping = true // loop while the videos play
            setVolume(0.8f, 0.8f)
            start()
        }
    }

    /**
     * One loud horn blast. No-op when no `moto_horn.mp3` is bundled.
     * Call it when the video starts, as the motorcycle appears.
     */
    fun playHorn() {
        val resId = context.resources.getIdentifier("moto_horn", "raw", context.packageName)
        if (resId == 0) return // No horn file bundled — intro plays without the horn.
        hornPlayer?.release()
        hornPlayer = MediaPlayer.create(context, resId)?.apply {
            isLooping = false // one blast
            setVolume(1.0f, 1.0f) // loud, as the scene demands
            setOnCompletionListener { releaseHorn() }
            start()
        }
    }

    private fun releaseHorn() {
        hornPlayer?.release()
        hornPlayer = null
    }

    private fun stopEngine() {
        player?.stop()
        player?.release()
        player = null
    }

    fun stop() {
        stopEngine()
        releaseHorn()
    }
}
