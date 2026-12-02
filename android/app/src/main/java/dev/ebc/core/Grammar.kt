package dev.ebc.core

/** What a spoken command turns into. Pure data: no Android types, so it is unit-testable. */
sealed interface Action {
    data object Play : Action
    data object Pause : Action
    data object PlayPause : Action
    data object Next : Action
    data object Previous : Action
    data object Stop : Action
    data object Mute : Action
    data object Status : Action
    data class VolumeUp(val steps: Int) : Action
    data class VolumeDown(val steps: Int) : Action
    data class VolumeSet(val percent: Int) : Action
    data class Seek(val seconds: Int) : Action
}

/** One grammar entry: an id, the action name from the spec, and the phrases that trigger it. */
data class Command(val id: String, val action: String, val phrases: List<String>)

class Grammar(
    val commands: List<Command>,
    val wakeKeywords: List<String> = emptyList()
) {

    companion object {

        /**
         * Parses the strict TOML subset used by spec/phrases.toml: [wake] with keywords, then
         * repeated [[command]] blocks with id / action / phrases (single or multi line).
         */
        fun parse(text: String): Grammar {
            val commands = mutableListOf<Command>()
            val wake = mutableListOf<String>()

            var id: String? = null
            var action: String? = null
            var phrases = mutableListOf<String>()
            var collecting: MutableList<String>? = null

            fun flush() {
                val i = id
                val a = action
                if (i != null && a != null && phrases.isNotEmpty()) {
                    commands += Command(i, a, phrases.toList())
                }
                id = null
                action = null
                phrases = mutableListOf()
                collecting = null
            }

            for (raw in text.lineSequence()) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue

                val open = collecting
                if (open != null) {
                    open += stringsIn(line)
                    if (line.contains(']')) {
                        phrases = open
                        collecting = null
                    }
                    continue
                }

                when {
                    line.startsWith("[[command]]") -> flush()
                    line.startsWith("[") -> Unit // [wake] and any other section header
                    line.startsWith("id") -> id = firstString(line)
                    line.startsWith("action") -> action = firstString(line)
                    line.startsWith("keywords") -> wake += stringsIn(line)
                    line.startsWith("phrases") -> {
                        val found = stringsIn(line)
                        if (line.contains(']')) phrases = found.toMutableList() else collecting = found.toMutableList()
                    }
                }
            }
            flush()
            return Grammar(commands, wake)
        }

        private fun stringsIn(line: String): List<String> =
            Regex("\"([^\"]*)\"").findAll(line).map { it.groupValues[1] }.toList()

        private fun firstString(line: String): String? = stringsIn(line).firstOrNull()
    }
}

/** Maps a grammar action name (plus captured slots) onto a concrete [Action]. */
object Actions {

    fun resolve(action: String, slots: Map<String, Int>): Action? = when (action) {
        "play" -> Action.Play
        "pause" -> Action.Pause
        "play_pause" -> Action.PlayPause
        "next" -> Action.Next
        "previous" -> Action.Previous
        "stop" -> Action.Stop
        "mute" -> Action.Mute
        "status" -> Action.Status
        "volume_up" -> Action.VolumeUp(slots["n"] ?: 1)
        "volume_down" -> Action.VolumeDown(slots["n"] ?: 1)
        "volume_set" -> Action.VolumeSet(slots["n"] ?: 50)
        "seek_forward" -> Action.Seek(slots["n"] ?: 15)
        "seek_back" -> Action.Seek(-(slots["n"] ?: 15))
        else -> null
    }
}
