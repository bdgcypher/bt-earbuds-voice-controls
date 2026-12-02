package dev.ebc.core

/** Text normalisation shared by the matcher and its tests. */
object Text {

    private val numberWords = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    fun normalize(input: String): String {
        // Apostrophes are deleted, not split: "what's" must stay one token so it matches "whats".
        val cleaned = input.lowercase()
            .replace("'", "")
            .replace("\u2019", "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        if (cleaned.isEmpty()) return ""
        return wordsToDigits(cleaned.split(' ').filter { it.isNotEmpty() }).joinToString(" ")
    }

    /** "thirty five" -> 35, "volume thirty" -> "volume 30". Compound tens+unit only. */
    private fun wordsToDigits(words: List<String>): List<String> {
        val out = mutableListOf<String>()
        var index = 0
        while (index < words.size) {
            val value = numberWords[words[index]]
            if (value == null) {
                out += words[index]
                index++
                continue
            }
            if (value >= 20 && value % 10 == 0 && index + 1 < words.size) {
                val unit = numberWords[words[index + 1]]
                if (unit != null && unit in 1..9) {
                    out += (value + unit).toString()
                    index += 2
                    continue
                }
            }
            out += value.toString()
            index++
        }
        return out
    }

    fun firstNumber(text: String): Int? = Regex("\\d+").find(text)?.value?.toIntOrNull()

    /**
     * Builds a matcher for a normalized phrase. The slot marker stands in for {n} because a literal
     * "{n}" cannot survive normalization (the braces are punctuation), and becomes a number capture.
     */
    fun regex(normalizedPhrase: String, slotMarker: String): Regex {
        val body = normalizedPhrase.split(' ').joinToString(" ") { token ->
            if (token == slotMarker) "(\\d+)" else Regex.escape(token)
        }
        return Regex(body)
    }

    /** Levenshtein similarity in 0..1. */
    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val previous = IntArray(b.length + 1) { it }
        val current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitution = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + substitution
                )
            }
            for (j in 0..b.length) previous[j] = current[j]
        }
        return 1.0 - previous[b.length].toDouble() / maxOf(a.length, b.length)
    }
}
