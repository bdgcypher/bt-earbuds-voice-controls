package dev.ebc.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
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
 * Everything the home screen deliberately left out: the live route and mic diagnostics, the wake
 * word and mic toggles, direct action buttons for testing the media backend, and the terminal log.
 */
class SettingsActivity : Activity() {

    private lateinit var logView: TextView
    private lateinit var logScroll: ScrollView
    private val statusValues = mutableMapOf<String, TextView>()
    private var wakeToggle: Segmented? = null
    private var micToggle: Segmented? = null
    private val ticker = Handler(Looper.getMainLooper())
    private val media by lazy { MediaBackend(this) }

    private val listener: (Term.Line) -> Unit = { append(it) }

    private val refresh = object : Runnable {
        override fun run() {
            refreshStatus()
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Theme.BG

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.BG)
            setPadding(dp(22), dp(44), dp(22), dp(18))
        }

        root.addView(header())
        root.addView(gap(20))
        root.addView(Theme.hairline(this))
        root.addView(gap(16))

        root.addView(Theme.label(this, "status"))
        root.addView(gap(10))
        root.addView(status("listening"))
        root.addView(status("route"))
        root.addView(status("mic"))
        root.addView(status("sharing"))
        root.addView(status("notification"))
        root.addView(status("last"))
        root.addView(gap(18))
        root.addView(Theme.hairline(this))
        root.addView(gap(16))

        root.addView(Theme.label(this, "control"))
        root.addView(gap(10))
        root.addView(
            pillRow(
                Theme.pill(this, "prev") { run(Action.Previous) },
                Theme.pill(this, "next") { run(Action.Next) },
                Theme.pill(this, "vol-") { run(Action.VolumeDown(1)) },
                Theme.pill(this, "vol+") { run(Action.VolumeUp(1)) },
                Theme.pill(this, "status") { run(Action.Status) }
            )
        )
        root.addView(gap(8))
        root.addView(
            pillRow(
                Theme.pill(this, "grant") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                Theme.pill(this, "route") { logRoute() },
                Theme.pill(this, "clear") { logView.text = "" }
            )
        )
        root.addView(gap(16))

        val toggles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        wakeToggle = Segmented(
            this, listOf("on", "off"),
            selected = { if (Config.requireWake(this)) "on" else "off" },
            onPick = { picked ->
                Config.setRequireWake(this, picked == "on")
                Term.dim("wake word requirement: $picked — restart the listener")
            }
        )
        micToggle = Segmented(
            this, listOf("earbud", "device"),
            selected = { Config.micSource(this) },
            onPick = { picked ->
                if (Config.micSource(this) != picked) Config.toggleMic(this)
                Term.dim("mic: $picked — restart the listener to apply")
            }
        )
        toggles.addView(sideLabel("wake"))
        toggles.addView(wakeToggle!!.view)
        toggles.addView(Theme.spacer(this, 14))
        toggles.addView(sideLabel("mic"))
        toggles.addView(micToggle!!.view)
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(toggles)
        })

        root.addView(gap(18))
        root.addView(Theme.hairline(this))
        root.addView(gap(14))
        root.addView(Theme.label(this, "log"))

        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(Theme.BODY)
            textSize = 9.5f
            letterSpacing = 0.02f
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        logScroll = ScrollView(this).apply {
            addView(logView)
            isVerticalScrollBarEnabled = false
        }
        root.addView(
            logScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        setContentView(root)

        Term.observe(listener)
        Term.all().forEach { append(it) }

        refreshStatus()
        ticker.post(refresh)
    }

    override fun onDestroy() {
        ticker.removeCallbacks(refresh)
        Term.unobserve(listener)
        super.onDestroy()
    }

    // ------------------------------------------------------------------ pieces

    private fun header(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(Theme.pill(this, "back") { finish() })
        row.addView(Theme.spacer(this, 12))
        row.addView(TextView(this).apply {
            text = "SETTINGS"
            setTextColor(Theme.INK)
            textSize = 11f
            letterSpacing = 0.3f
            typeface = Theme.displayTypeface()
            includeFontPadding = false
        })
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        row.addView(TextView(this).apply {
            text = "v${BuildConfig.VERSION_NAME}"
            setTextColor(Theme.FAINT)
            textSize = 9.5f
            letterSpacing = 0.18f
            typeface = Theme.displayTypeface()
            includeFontPadding = false
        })
        return row
    }

    private fun status(key: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(5), 0, dp(5))
        }
        row.addView(Theme.label(this, key).apply {
            layoutParams = LinearLayout.LayoutParams(dp(104), -2)
        })
        val value = Theme.value(this, "—")
        statusValues[key] = value
        row.addView(value, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun sideLabel(text: String): TextView = Theme.label(this, text).apply {
        setPadding(0, 0, dp(8), 0)
    }

    private fun pillRow(vararg pills: View): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pills.forEachIndexed { index, pill ->
            if (index > 0) row.addView(Theme.spacer(this, 8))
            row.addView(pill)
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun gap(heightDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
        )
    }

    private fun dp(value: Int): Int = Theme.dp(this, value)

    // ------------------------------------------------------------------ state

    private fun refreshStatus() {
        val route = RouteInfo.probe(this)
        val listening = VoiceService.listening
        set("listening", if (listening) "true" else "false", if (listening) Theme.INK else Theme.MUTED)
        val degraded = route.degradesMusic && Config.micSource(this) == Config.MIC_EARBUD
        set("route", "${route.kind} · ${route.label}", if (degraded) Theme.ACCENT else Theme.BODY)
        set("mic", Config.micSource(this), Theme.BODY)
        val shared = VoiceService.micSharedWith
        set("sharing", shared.ifBlank { "ours alone" }, if (shared.isBlank()) Theme.BODY else Theme.ACCENT)
        set("notification", if (SessionWatcher.granted()) "granted" else "missing — tap grant",
            if (SessionWatcher.granted()) Theme.BODY else Theme.ACCENT)
        val last = VoiceService.lastCommand.ifBlank { "—" }
        set("last", if (listening) last else "idle · heard ${VoiceService.lastHeard.ifBlank { "—" }}", Theme.BODY)
    }

    private fun set(key: String, text: String, color: Int) {
        statusValues[key]?.apply {
            this.text = text.uppercase()
            setTextColor(color)
        }
    }

    private fun run(action: Action) {
        Thread { Term.cmd("$ " + media.execute(action)) }.start()
    }

    private fun logRoute() {
        val route = RouteInfo.probe(this)
        Term.out("route: ${route.label} · ${route.kind}")
    }

    private fun append(line: Term.Line) {
        val stamp = "${line.stamp}  "
        val body = line.text
        val text = stamp + body + "\n"
        val span = SpannableString(text)
        span.setSpan(
            ForegroundColorSpan(Theme.FAINT), 0, stamp.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        val bodyColor = when (line.level) {
            Term.Level.CMD -> Theme.INK
            Term.Level.ERR -> Theme.ACCENT
            Term.Level.DIM -> Theme.MUTED
            Term.Level.OUT -> Theme.BODY
        }
        span.setSpan(
            ForegroundColorSpan(bodyColor), stamp.length, stamp.length + body.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        if (line.level == Term.Level.CMD && body.startsWith("$")) {
            span.setSpan(
                ForegroundColorSpan(Theme.ACCENT), stamp.length, stamp.length + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        logView.append(span)
        logScroll.post { logScroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }
}
