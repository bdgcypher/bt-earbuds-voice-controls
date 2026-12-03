package dev.ebc.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.IBinder
import dev.ebc.Config
import dev.ebc.Term
import dev.ebc.core.Actions
import dev.ebc.core.Grammar
import dev.ebc.core.Matcher
import dev.ebc.core.Text
import dev.ebc.media.MediaBackend
import dev.ebc.media.SessionWatcher
import dev.ebc.ui.MainActivity
import kotlin.concurrent.thread
import org.vosk.Model
import org.vosk.Recognizer

/**
 * Always-listening foreground service. Holds the chosen microphone route, streams audio into Vosk
 * with the grammar constrained to our command set, and turns recognised text into media actions.
 */
class VoiceService : Service() {

    companion object {
        const val ACTION_START = "dev.ebc.action.START"
        const val ACTION_STOP = "dev.ebc.action.STOP"

        private const val CHANNEL = "ebc"
        private const val NOTIFICATION_ID = 7
        private const val SAMPLE_RATE = 16000

        /** Number words stuffed into the grammar so "volume thirty" can be understood. */
        private val NUMBER_WORDS = listOf("ten", "fifteen", "twenty", "thirty", "forty five", "sixty", "ninety")

        /** Vosk's filler token for anything outside the grammar. */
        private const val UNKNOWN = "[unk]"

        @Volatile var listening: Boolean = false
            private set
        @Volatile var routeLabel: String = "—"
            private set
        @Volatile var lastHeard: String = ""
            private set
        @Volatile var lastCommand: String = ""
            private set

        /** Whoever else holds the microphone right now; blank when it is ours. */
        @Volatile var micSharedWith: String = ""
            private set
    }

    private var worker: Thread? = null

    @Volatile private var running = false
    private var tone: ToneGenerator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!running) {
            running = true
            listening = true
            worker = thread(name = "ebc-voice") { pipeline() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        listening = false
        micSharedWith = ""
        if (!inCall()) runCatching { RouteInfo.close(this) }
        tone?.release()
        tone = null
        Term.dim("listener stopped")
        super.onDestroy()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "WhisperControl listening", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, VoiceService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val wake = if (Config.requireWake(this)) "say \"media next track\"" else "listening — no wake word"
        val notification: Notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("WhisperControl — listening")
            .setContentText(wake)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    }

    // ------------------------------------------------------------------ pipeline

    private fun pipeline() {
        val grammar = loadGrammar() ?: return
        val matcher = Matcher(grammar)
        val media = MediaBackend(this)
        val wakeWords = grammar.wakeKeywords.map { Text.normalize(it) }
        val requireWake = Config.requireWake(this)
        val earbudMic = Config.micSource(this) == Config.MIC_EARBUD

        val wakeSummary = if (requireWake) grammar.wakeKeywords.joinToString(" / ") else "off"
        Term.out("grammar: ${grammar.commands.size} commands · wake word: $wakeSummary")
        if (!SessionWatcher.granted()) {
            Term.err("no notification access — transport falls back to blind media keys (tap grant)")
        }

        val modelDir = ModelStore.ensure(filesDir) { Term.dim(it) } ?: run {
            stopSelf()
            return
        }

        val route = RouteInfo.probe(this)
        routeLabel = if (earbudMic) "${route.kind}: ${route.label}" else "DEVICE mic (buds untouched)"
        var preferred: RouteInfo? = if (earbudMic && route.device != null) route else null
        var routeLatched = false
        if (earbudMic) {
            Term.out("route: ${route.label}")
            if (route.degradesMusic) {
                Term.err("classic SCO route — music drops to call quality while listening (tap mic for the phone mic)")
            }
        }
        when {
            !earbudMic -> Term.out("mic: device — earbud route untouched, music keeps its quality")
            preferred == null -> Term.err("no earbud mic route; using the device mic")
            RouteInfo.open(this, route) -> routeLatched = true
            else -> Term.err("could not latch the earbud route; using the default mic")
        }

        val model = runCatching { Model(modelDir.absolutePath) }
            .getOrElse {
                Term.err("model load failed: ${it.javaClass.simpleName} ${it.message ?: ""}")
                stopSelf()
                return
            }
        val recognizer = runCatching { Recognizer(model, SAMPLE_RATE.toFloat()) }
            .getOrElse {
                Term.err("recognizer failed: ${it.javaClass.simpleName}")
                runCatching { model.close() }
                stopSelf()
                return
            }
        runCatching { recognizer.setGrammar(grammarJson(grammar, requireWake)) }
            .onFailure { Term.dim("grammar constraint unavailable; using the full model vocabulary") }

        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 40) }.getOrNull()

        // A Galaxy Bud recognises its commands on the bud, so the phone never opens a microphone at
        // all. We have no such hook (docs/VOICE-COMMANDS.md), so the next best thing: hold nothing
        // that anyone else might want — give up the recorder AND the Bluetooth route as soon as
        // another app or a call takes the microphone, then come back when it is free again.
        val share = MicShare(this).also { it.start() }
        val buffer = ShortArray(3200) // 200 ms at 16 kHz
        var recorder: AudioRecord? = null
        var steppedAsideFor: String? = null
        var lastPartialAt = 0L

        try {
            Term.out(
                if (requireWake) "listening for \"${grammar.wakeKeywords.firstOrNull() ?: "…"}\""
                else "listening (wake word off)"
            )
            while (running) {
                val blocker = share.blocker()
                if (blocker != null) {
                    // Never clear the route in the middle of a call: that selection belongs to the
                    // call, and pulling it could move call audio off the buds.
                    release(recorder, routeOpen = blocker != MicShare.CALL && routeLatched)
                    if (blocker != MicShare.CALL) routeLatched = false
                    recorder = null
                    micSharedWith = blocker
                    if (steppedAsideFor != blocker) {
                        steppedAsideFor = blocker
                        Term.dim("$blocker has the mic — stepped aside")
                    }
                    Thread.sleep(400)
                    continue
                }
                if (steppedAsideFor != null) {
                    steppedAsideFor = null
                    micSharedWith = ""
                    Term.out("mic free again — listening")
                }

                var active = recorder
                if (active == null) {
                    if (preferred != null) {
                        routeLatched = RouteInfo.open(this, preferred)
                        if (!routeLatched) {
                            Term.dim("earbud route unavailable — falling back to the default mic")
                            preferred = null
                        }
                    }
                    active = buildRecorder(preferred) ?: break
                    runCatching { recognizer.reset() }
                    active.startRecording()
                    share.claim(active.audioSessionId)
                    recorder = active
                }

                val read = active.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                if (recognizer.acceptWaveForm(buffer, read)) {
                    handle(field(recognizer.result), matcher, media, wakeWords, requireWake)
                } else {
                    val now = System.currentTimeMillis()
                    if (now - lastPartialAt > 1200) {
                        lastPartialAt = now
                        val partial = field(recognizer.partialResult)
                        if (partial.isNotBlank()) lastHeard = partial
                    }
                }
            }
        } finally {
            release(recorder, routeOpen = routeLatched && !inCall())
            share.stop()
            micSharedWith = ""
            runCatching { recognizer.close() }
            runCatching { model.close() }
            runCatching { RouteInfo.close(this) }
        }
    }

    /** A call owns audio routing while it runs; our preference must not fight it. */
    private fun inCall(): Boolean {
        val mode = getSystemService(AudioManager::class.java).mode
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    /** Drops the capture and the latched route, so music returns to A2DP instead of call audio. */
    private fun release(recorder: AudioRecord?, routeOpen: Boolean) {
        recorder?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        if (routeOpen) RouteInfo.close(this)
    }

    private fun loadGrammar(): Grammar? = runCatching {
        assets.open("phrases.toml").bufferedReader().use { Grammar.parse(it.readText()) }
    }.getOrElse {
        Term.err("grammar asset: ${it.javaClass.simpleName}")
        null
    }

    private fun handle(
        text: String,
        matcher: Matcher,
        media: MediaBackend,
        wakeWords: List<String>,
        requireWake: Boolean
    ) {
        if (text.isBlank() || text.equals(UNKNOWN, ignoreCase = true)) return
        lastHeard = text
        val normalized = Text.normalize(text)

        if (requireWake && wakeWords.none { normalized == it || normalized.startsWith("$it ") }) {
            Term.dim("heard \"$text\" — no wake word")
            return
        }

        val match = matcher.match(text, wholeUtteranceOnly = !requireWake)
        if (match == null) {
            Term.dim("heard \"$text\" — no command")
            return
        }
        val action = Actions.resolve(match.action, match.slots)
        if (action == null) {
            Term.dim("unmapped action ${match.action}")
            return
        }
        val outcome = media.execute(action)
        lastCommand = "${match.commandId} ${"%.2f".format(match.score)}"
        Term.cmd("$ ${match.commandId} · $outcome")
        tone?.startTone(ToneGenerator.TONE_PROP_ACK, 70)
    }

    private fun buildRecorder(preferredRoute: RouteInfo?): AudioRecord? {
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        // VOICE_COMMUNICATION is the only source Android routes to a Bluetooth headset's mic; with
        // VOICE_RECOGNITION the request is silently ignored and the phone mic records instead. Since
        // that source is private by default — it would lock a voice assistant out — opt out of the
        // privacy policy on it so the buds' mic stays shareable.
        val source = if (preferredRoute?.device != null) MediaRecorder.AudioSource.VOICE_COMMUNICATION
        else MediaRecorder.AudioSource.VOICE_RECOGNITION
        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioSource(source)
                .setPrivacySensitive(false)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minimum * 4, 8192))
                .build()
        }.getOrElse {
            Term.err("AudioRecord: ${it.javaClass.simpleName}")
            return null
        }
        preferredRoute?.device?.let { recorder.setPreferredDevice(it) }
        Term.dim("capture: ${RouteInfo.describe(recorder.routedDevice)}")
        return recorder
    }

    /**
     * Vosk grammar. This is the load-bearing part of wake word handling: with the wake word
     * required, ONLY the prefixed phrases go in, because a decoder given both variants reliably
     * picks the shorter one — the wake word then never appears in the transcript and the gate
     * rejects every command. With the wake word off, only the bare phrases go in.
     *
     * "[unk]" is included so that non-command speech decodes to filler instead of being forced
     * onto the nearest command.
     */
    private fun grammarJson(grammar: Grammar, requireWake: Boolean): String {
        val phrases = linkedSetOf<String>()
        for (command in grammar.commands) {
            for (template in command.phrases) {
                val variants = if (template.contains("{n}")) {
                    NUMBER_WORDS.map { template.replace("{n}", it) }
                } else {
                    listOf(template)
                }
                for (variant in variants) {
                    if (requireWake) {
                        for (wake in grammar.wakeKeywords) phrases += "$wake $variant"
                    } else {
                        phrases += variant
                    }
                }
            }
        }
        phrases += UNKNOWN
        return phrases.joinToString(prefix = "[", postfix = "]", separator = ",") { "\"" + escape(it) + "\"" }
    }

    private fun escape(value: String) = value.replace("\\", "").replace("\"", "")

    /** Vosk returns small JSON objects; a text-field pluck avoids a JSON dependency. */
    private fun field(json: String): String =
        Regex("\"text\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)?.trim() ?: ""
}
