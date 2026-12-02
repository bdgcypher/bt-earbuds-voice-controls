package dev.ebc.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.ebc.BuildConfig
import dev.ebc.Config
import dev.ebc.Term
import dev.ebc.core.Action
import dev.ebc.media.MediaBackend
import dev.ebc.media.SessionWatcher
import dev.ebc.voice.RouteInfo
import dev.ebc.voice.VoiceService

/**
 * The whole UI is a terminal: a status header, a scrolling log, and a row of commands.
 * Framework views only — no Compose, no AndroidX, so the APK stays tiny and the build stays fast.
 */
class MainActivity : Activity() {

    private lateinit var header: TextView
    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private val ticker = Handler(Looper.getMainLooper())
    private val media by lazy { MediaBackend(this) }

    private val refresh = object : Runnable {
        override fun run() {
            header.text = statusBlock()
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            setPadding(20, 44, 20, 24)
        }

        header = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(AMBER)
            textSize = 10f
            text = statusBlock()
        }

        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(TEXT)
            textSize = 9.5f
        }
        logScroll = ScrollView(this).apply { addView(logView) }

        val rowOne = row(
            "start" to { start() },
            "stop" to {
                startService(Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_STOP))
            },
            "wake" to {
                val next = !Config.requireWake(this)
                Config.setRequireWake(this, next)
                Term.dim("wake word requirement: ${if (next) "on" else "off"}")
            },
            "clear" to { logView.text = "" }
        )
        val rowTwo = row(
            "prev" to { run(Action.Previous) },
            "next" to { run(Action.Next) },
            "vol-" to { run(Action.VolumeDown(1)) },
            "vol+" to { run(Action.VolumeUp(1)) },
            "status" to { run(Action.Status) }
        )
        val rowThree = row(
            "grant" to { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            "mic" to {
                val mode = Config.toggleMic(this)
                Term.dim("mic: $mode — restart the listener to apply")
            },
            "route" to {
                val route = RouteInfo.probe(this)
                Term.out("route: ${route.label} · ${route.kind}")
            }
        )

        root.addView(header)
        root.addView(rowOne)
        root.addView(rowTwo)
        root.addView(rowThree)
        root.addView(logScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        Term.observe { line -> append(line) }
        Term.all().forEach { append(it) }

        requestPermissions(
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.MODIFY_AUDIO_SETTINGS,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.POST_NOTIFICATIONS
            ),
            REQUEST_ALL
        )

        ticker.post(refresh)
    }

    override fun onDestroy() {
        ticker.removeCallbacks(refresh)
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode != REQUEST_ALL) return
        permissions.forEachIndexed { index, permission ->
            val granted = grantResults.getOrNull(index) == android.content.pm.PackageManager.PERMISSION_GRANTED
            Term.dim("perm ${permission.substringAfterLast('.')}: $granted")
        }
    }

    private fun statusBlock(): String {
        val route = RouteInfo.probe(this)
        val wake = if (Config.requireWake(this)) "on" else "off"
        val listening = if (VoiceService.listening) "yes" else "no"
        val sessions = if (SessionWatcher.granted()) "granted" else "missing"
        val heard = VoiceService.lastHeard.ifBlank { "—" }
        val last = VoiceService.lastCommand.ifBlank { "—" }
        val mic = Config.micSource(this)
        return buildString {
            appendLine("ebc ${BuildConfig.VERSION_NAME}  ·  listening: $listening  ·  wake: $wake  ·  mic: $mic")
            appendLine("route: ${route.kind} ${route.label}")
            appendLine("notifications: $sessions   last: $last")
            append("heard: $heard")
        }
    }

    private fun start() {
        val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Term.err("microphone permission not granted")
            return
        }
        startForegroundService(Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_START))
    }

    private fun run(action: Action) {
        Thread { Term.cmd("$ " + media.execute(action)) }.start()
    }

    private fun append(line: Term.Line) {
        val text = "${line.stamp}  ${line.text}\n"
        val span = SpannableString(text)
        val color = when (line.level) {
            Term.Level.CMD -> GREEN
            Term.Level.ERR -> RED
            Term.Level.DIM -> DIM
            Term.Level.OUT -> TEXT
        }
        span.setSpan(ForegroundColorSpan(color), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        logView.append(span)
        logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun row(vararg entries: Pair<String, () -> Unit>): HorizontalScrollView {
        val container = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        entries.forEach { (label, action) ->
            container.addView(
                Button(this).apply {
                    text = label
                    textSize = 10f
                    typeface = Typeface.MONOSPACE
                    setOnClickListener { action() }
                }
            )
        }
        return HorizontalScrollView(this).apply { addView(container) }
    }

    private companion object {
        const val REQUEST_ALL = 11
        val BG = Color.parseColor("#080B09")
        val TEXT = Color.parseColor("#C6F5D8")
        val GREEN = Color.parseColor("#7CFC9A")
        val AMBER = Color.parseColor("#FFB86C")
        val RED = Color.parseColor("#FF6E6E")
        val DIM = Color.parseColor("#4F6B5D")
    }
}
