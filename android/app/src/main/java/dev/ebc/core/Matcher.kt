package dev.ebc.core

data class Match(
    val commandId: String,
    val action: String,
    val slots: Map<String, Int>,
    val score: Double
)

/**
 * Turns a transcript into a command. Deliberately conservative: a wrong "next track" is worse than
 * no action, so anything below the threshold, or close to a *different* action, is rejected and
 * logged for tuning.
 *
 * Scoring: exact phrase 1.00, phrase template with a captured number 0.97, phrase fully contained in
 * the utterance 0.90, otherwise token overlap / edit similarity.
 *
 * [wholeUtteranceOnly] exists for the no-wake-word mode. With a wake word, "media play that thing"
 * should still work, so a contained phrase is accepted; with nothing gating the utterance, a phrase
 * merely sitting inside a sentence ("I'll play it later") must not fire a command.
 */
class Matcher(
    private val grammar: Grammar,
    private val threshold: Double = 0.82,
    private val margin: Double = 0.05
) {

    fun match(utterance: String, wholeUtteranceOnly: Boolean = false): Match? {
        val candidates = mutableListOf<Match>()
        for (text in candidatesFor(utterance)) {
            for (command in grammar.commands) {
                for (phrase in command.phrases) {
                    val scored = score(text, phrase) ?: continue
                    candidates += Match(command.id, command.action, scored.second, scored.first)
                }
            }
        }
        val best = candidates.maxByOrNull { it.score } ?: return null
        if (best.score < threshold) return null
        if (wholeUtteranceOnly && best.score < TEMPLATE_ONLY) return null
        val rival = candidates.any { it.action != best.action && it.score > best.score - margin }
        return if (rival) null else best
    }

    /** The transcript itself, plus variants with a leading wake word removed. */
    private fun candidatesFor(utterance: String): List<String> {
        val text = Text.normalize(utterance)
        val out = mutableListOf(text)
        for (keyword in grammar.wakeKeywords) {
            val wake = Text.normalize(keyword)
            if (wake.isNotEmpty() && text != wake && text.startsWith("$wake ")) {
                out += text.removePrefix("$wake ").trim()
            }
        }
        return out.filter { it.isNotEmpty() }
    }

    /** Pair of score to captured slots, or null when the phrase cannot match at all. */
    private fun score(text: String, phrase: String): Pair<Double, Map<String, Int>>? {
        val hasSlot = phrase.contains(SLOT)
        val normalized = Text.normalize(phrase.replace(SLOT, MARKER))
        if (normalized.isEmpty()) return null

        if (!hasSlot && normalized == text) return 1.0 to emptyMap()

        val hit = Text.regex(normalized, MARKER).matchEntire(text)
        if (hit != null) {
            val captured = hit.groupValues.getOrNull(1)?.toIntOrNull()
            return 0.97 to (if (captured != null) mapOf("n" to captured) else emptyMap())
        }

        val spoken = text.split(' ').toSet()
        val required = normalized.split(' ').filter { it != MARKER }.toSet()
        if (required.isNotEmpty() && spoken.containsAll(required)) {
            val slots = if (hasSlot) {
                Text.firstNumber(text)?.let { mapOf("n" to it) } ?: emptyMap()
            } else {
                emptyMap()
            }
            return 0.90 to slots
        }

        val overlap = required.intersect(spoken).size.toDouble() / (required union spoken).size
        val ratio = Text.similarity(normalized.replace(MARKER, "").trim(), text)
        val best = maxOf(overlap, ratio * 0.95)
        return if (best > 0.0) best to emptyMap() else null
    }

    private companion object {
        const val SLOT = "{n}"
        const val TEMPLATE_ONLY = 0.96
        const val MARKER = "zslotz"
    }
}
