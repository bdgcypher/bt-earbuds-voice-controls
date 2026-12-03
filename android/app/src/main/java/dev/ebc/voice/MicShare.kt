package dev.ebc.voice

import android.content.Context
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper

/**
 * Watches who owns the microphone.
 *
 * Android hands the input to the highest-priority capture, but an app that latched a Bluetooth route
 * keeps it — and keeps the music in call quality — even once it has been silenced. Samsung's earbuds
 * sidestep the whole problem by recognising commands on the bud itself and never asking the phone
 * for a microphone; off-the-shelf buds give us no such hook (see `docs/VOICE-COMMANDS.md`), so the
 * closest we get is to let go of the microphone the moment anything else wants it.
 *
 * Sessions are told apart by their audio session id: Android does not expose the recording app's uid.
 */
class MicShare(context: Context) {

    companion object {
        /** Returned by [blocker] while the audio mode says a call is in progress. */
        const val CALL = "a call"
    }

    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    /** Our own capture session; 0 until a recorder is running. */
    @Volatile private var session = 0

    /** Somebody else has an input open. */
    @Volatile private var stranger = false

    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            stranger = strangers(configs)
        }
    }

    fun start() {
        runCatching { audio.registerAudioRecordingCallback(callback, handler) }
        stranger = strangers(runCatching { audio.activeRecordingConfigurations }.getOrDefault(emptyList()))
    }

    fun stop() {
        runCatching { audio.unregisterAudioRecordingCallback(callback) }
        stranger = false
        session = 0
    }

    /** Declares which capture session belongs to us, so it stops being counted as a stranger. */
    fun claim(audioSession: Int) {
        session = audioSession
        stranger = strangers(runCatching { audio.activeRecordingConfigurations }.getOrDefault(emptyList()))
    }

    /** Whatever else wants the microphone right now, or null when it is ours to take. */
    fun blocker(): String? {
        val mode = audio.mode
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) return CALL
        return if (stranger) "another app" else null
    }

    private fun strangers(configs: List<AudioRecordingConfiguration>) =
        configs.any { it.clientAudioSessionId != session }
}
