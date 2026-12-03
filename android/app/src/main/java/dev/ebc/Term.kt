package dev.ebc

import android.os.Handler
import android.os.Looper
import java.time.LocalTime

/** The app's only output surface: a terminal log the UI renders verbatim. */
object Term {

    private const val MAX_LINES = 600

    enum class Level { OUT, CMD, ERR, DIM }

    data class Line(val stamp: String, val level: Level, val text: String)

    private val lines = ArrayDeque<Line>()
    private val listeners = mutableListOf<(Line) -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun out(text: String) = add(Level.OUT, text)
    fun cmd(text: String) = add(Level.CMD, text)
    fun err(text: String) = add(Level.ERR, text)
    fun dim(text: String) = add(Level.DIM, text)

    private fun add(level: Level, text: String) {
        val line = Line(LocalTime.now().withNano(0).toString(), level, text)
        synchronized(lines) {
            lines.addLast(line)
            while (lines.size > MAX_LINES) lines.removeFirst()
        }
        main.post { synchronized(listeners) { listeners.toList() }.forEach { it(line) } }
        android.util.Log.i("ebc", "[${level.name}] $text")
    }

    fun all(): List<Line> = synchronized(lines) { lines.toList() }

    fun observe(listener: (Line) -> Unit) {
        synchronized(listeners) { listeners += listener }
    }

    fun unobserve(listener: (Line) -> Unit) {
        synchronized(listeners) { listeners -= listener }
    }
}
