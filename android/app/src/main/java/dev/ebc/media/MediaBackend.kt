package dev.ebc.media

import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.view.KeyEvent
import dev.ebc.Term
import dev.ebc.core.Action

/**
 * One place where a resolved [Action] becomes something the system does. Prefers MediaController
 * (needs notification access) and degrades to simulated media keys, then to the volume stream.
 */
class MediaBackend(private val context: Context) {

    private val audio: AudioManager
        get() = context.getSystemService(AudioManager::class.java)

    /** @return a short line for the terminal log. */
    fun execute(action: Action): String = when (action) {
        Action.Play -> transport("play", KeyEvent.KEYCODE_MEDIA_PLAY) { it.play() }
        Action.Pause -> transport("pause", KeyEvent.KEYCODE_MEDIA_PAUSE) { it.pause() }
        Action.Next -> transport("next", KeyEvent.KEYCODE_MEDIA_NEXT) { it.skipToNext() }
        Action.Previous -> transport("previous", KeyEvent.KEYCODE_MEDIA_PREVIOUS) { it.skipToPrevious() }
        Action.Stop -> transport("stop", KeyEvent.KEYCODE_MEDIA_STOP) { it.stop() }
        Action.PlayPause -> toggle()
        is Action.Seek -> seek(action.seconds)
        is Action.VolumeUp -> volumeBy(action.steps)
        is Action.VolumeDown -> volumeBy(-action.steps)
        is Action.VolumeSet -> volumeTo(action.percent)
        Action.Mute -> toggleMute()
        Action.Status -> SessionWatcher.describe(SessionWatcher.active(context))
    }

    private fun toggle(): String {
        val controller = SessionWatcher.active(context)
        if (controller == null) {
            sendKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return "play/pause → media key (no notification access)"
        }
        val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        runCatching { if (playing) controller.transportControls.pause() else controller.transportControls.play() }
        return (if (playing) "paused" else "playing") + " → " + SessionWatcher.describe(controller)
    }

    private fun transport(
        name: String,
        fallbackKey: Int,
        operation: (MediaController.TransportControls) -> Unit
    ): String {
        val controller = SessionWatcher.active(context)
        if (controller == null) {
            // Without notification access, a key event still reaches whatever Android considers
            // the current player — we just cannot name it or read its metadata.
            sendKey(fallbackKey)
            return "$name → media key (no notification access: player unknown)"
        }
        runCatching { operation(controller.transportControls) }
            .onFailure { return "$name failed: ${it.javaClass.simpleName}" }
        return "$name → ${SessionWatcher.describe(controller)}"
    }

    private fun seek(seconds: Int): String {
        val label = "seek ${if (seconds > 0) "+" else ""}${seconds}s"
        val controller = SessionWatcher.active(context)
        if (controller == null) {
            sendKey(if (seconds > 0) KeyEvent.KEYCODE_MEDIA_FAST_FORWARD else KeyEvent.KEYCODE_MEDIA_REWIND)
            return "$label → media key (no notification access)"
        }
        val position = controller.playbackState?.position ?: 0L
        val target = (position + seconds * 1000L).coerceAtLeast(0L)
        runCatching { controller.transportControls.seekTo(target) }
            .onFailure { return "$label failed: ${it.javaClass.simpleName}" }
        return "$label → ${SessionWatcher.describe(controller)}"
    }

    private fun volumeBy(steps: Int): String {
        val direction = if (steps > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(kotlin.math.abs(steps)) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
        return "volume ${if (steps > 0) "up" else "down"} → ${volumePercent()}%"
    }

    private fun volumeTo(percent: Int): String {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val index = (max * percent / 100.0).toInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, AudioManager.FLAG_SHOW_UI)
        return "volume → ${volumePercent()}% (asked $percent%)"
    }

    private fun toggleMute(): String {
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_TOGGLE_MUTE,
            AudioManager.FLAG_SHOW_UI
        )
        return "mute → ${if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) "on" else "off"}"
    }

    /** The media stream volume is mirrored to the buds over AVRCP absolute volume, if supported. */
    private fun volumePercent(): Int {
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return current * 100 / max
    }

    private fun sendKey(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
