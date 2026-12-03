package dev.ebc.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import dev.ebc.BuildConfig
import dev.ebc.Term
import dev.ebc.voice.RouteInfo
import dev.ebc.voice.VoiceService

/**
 * The home screen answers two questions and nothing else: which earbuds are connected, and whether
 * the listener is running. Everything diagnostic — routes, mic choice, wake word, the log — lives
 * one tap away in [SettingsActivity].
 */
class MainActivity : Activity() {

    private lateinit var stateWord: DotMatrixView
    private lateinit var deviceName: TextView
    private lateinit var toggle: TextView
    private val ticker = Handler(Looper.getMainLooper())

    private val refresh = object : Runnable {
        override fun run() {
            render()
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Theme.BG

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.BG)
            setPadding(dp(24), dp(44), dp(24), dp(26))
        }

        root.addView(header())
        root.addView(centre(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        toggle = Theme.button(this, "start listening", filled = true, heightDp = 58).apply {
            setOnClickListener { if (VoiceService.listening) stop() else start() }
        }
        root.addView(toggle)
        root.addView(gap(14))
        root.addView(TextView(this).apply {
            text = "v${BuildConfig.VERSION_NAME}"
            setTextColor(Theme.FAINT)
            textSize = 9f
            letterSpacing = 0.18f
            typeface = Theme.displayTypeface()
            includeFontPadding = false
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, -2)
        })

        setContentView(root)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(PERMISSIONS, REQUEST_ALL)
        }

        render()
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
            val granted = grantResults.getOrNull(index) == PackageManager.PERMISSION_GRANTED
            Term.dim("perm ${permission.substringAfterLast('.')}: $granted")
        }
    }

    // ------------------------------------------------------------------ pieces

    private fun header(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(DotMatrixView(this, "WC", maxCellPx = dp(4)))
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        row.addView(Theme.pill(this, "settings") { openSettings() })
        return row
    }

    private fun centre(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        stateWord = DotMatrixView(this, "IDLE", maxCellPx = dp(8), fitWidth = true, ink = Theme.MUTED)
        column.addView(
            stateWord,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, -2)
        )
        column.addView(gap(30))

        column.addView(Theme.label(this, "device").apply { gravity = Gravity.CENTER })
        column.addView(gap(8))

        deviceName = TextView(this).apply {
            text = "—"
            setTextColor(Theme.INK)
            textSize = 15f
            letterSpacing = 0.14f
            typeface = Theme.displayTypeface()
            includeFontPadding = false
            gravity = Gravity.CENTER
            maxLines = 2
        }
        column.addView(
            deviceName,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, -2)
        )
        return column
    }

    private fun gap(heightDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(heightDp)
        )
    }

    private fun dp(value: Int): Int = Theme.dp(this, value)

    // ------------------------------------------------------------------ state

    private fun render() {
        val listening = VoiceService.listening
        val word = if (listening) "LISTENING" else "IDLE"
        if (stateWord.text != word) stateWord.text = word
        stateWord.ink = if (listening) Theme.INK else Theme.FAINT

        val device = RouteInfo.deviceName(this)
        deviceName.text = (device ?: "no earbuds connected").uppercase()
        deviceName.setTextColor(if (device == null) Theme.FAINT else Theme.INK)

        toggle.text = if (listening) "stop listening" else "start listening"
        toggle.setTextColor(if (listening) Theme.ACCENT else Theme.BG)
        toggle.background = Theme.pillShape(this, filled = !listening, accent = listening)
    }

    private fun start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(PERMISSIONS, REQUEST_ALL)
            return
        }
        startForegroundService(Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_START))
        toggle.postDelayed({ render() }, 300)
    }

    private fun stop() {
        startService(Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_STOP))
        toggle.postDelayed({ render() }, 300)
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private companion object {
        const val REQUEST_ALL = 11
        val PERMISSIONS = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.MODIFY_AUDIO_SETTINGS,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.POST_NOTIFICATIONS
        )
    }
}
