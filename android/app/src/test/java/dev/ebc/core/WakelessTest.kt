package dev.ebc.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * No wake word means nothing gates the utterance, so a phrase merely *contained* in a sentence must
 * not fire a command. Exact phrases and number templates still must.
 */
class WakelessTest {

    private val grammar = Grammar.parse(File("../../spec/phrases.toml").readText())
    private val matcher = Matcher(grammar)

    @Test
    fun wholePhraseMatches() {
        assertEquals("next", matcher.match("next track", wholeUtteranceOnly = true)?.commandId)
        assertEquals("volume_set", matcher.match("volume 30 percent", wholeUtteranceOnly = true)?.commandId)
    }

    @Test
    fun phraseInsideASentenceIsIgnored() {
        assertNull(matcher.match("i will play it later", wholeUtteranceOnly = true))
    }

    @Test
    fun wakeWordStillWinsWhenEnabled() {
        assertEquals(listOf("media", "audio"), grammar.wakeKeywords)
        assertEquals("next", matcher.match("audio next track")?.commandId)
        assertNotNull(matcher.match("media play the music"))
    }
}
