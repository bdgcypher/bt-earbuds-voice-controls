package dev.ebc.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class MatcherTest {

    private val grammar: Grammar = specGrammar()
    private val matcher = Matcher(grammar)

    private fun specGrammar(): Grammar {
        val candidates = listOf(
            File("../../spec/phrases.toml"),
            File("../spec/phrases.toml"),
            File("spec/phrases.toml")
        )
        val file = candidates.firstOrNull { it.exists() }
        assumeTrue("spec/phrases.toml not found from ${File(".").absolutePath}", file != null)
        return Grammar.parse(file!!.readText())
    }

    private fun actionOf(utterance: String): Action? =
        matcher.match(utterance)?.let { Actions.resolve(it.action, it.slots) }

    private fun assertAction(expected: Action, utterance: String) {
        val resolved = actionOf(utterance)
        assertNotNull("expected a match for \"$utterance\"", resolved)
        assertEquals("wrong action for \"$utterance\"", expected, resolved)
    }

    private fun assertNoMatch(utterance: String) {
        assertNull("expected no match for \"$utterance\"", matcher.match(utterance))
    }

    @Test
    fun grammarLoads() {
        assumeTrue(grammar.commands.isNotEmpty())
        assertEquals(11, grammar.commands.size)
        assertEquals(listOf("computer", "hey computer"), grammar.wakeKeywords)
    }

    @Test
    fun transportPhrases() {
        assertAction(Action.Next, "next")
        assertAction(Action.Next, "next track")
        assertAction(Action.Next, "skip")
        assertAction(Action.Next, "next song please")
        assertAction(Action.Previous, "previous")
        assertAction(Action.Previous, "go back")
        assertAction(Action.Pause, "pause")
        assertAction(Action.Pause, "pause the music")
        assertAction(Action.Play, "play music")
        assertAction(Action.Play, "resume")
    }

    @Test
    fun wakeWordIsStripped() {
        assertAction(Action.Next, "computer next track")
        assertAction(Action.Pause, "hey computer pause the music")
        assertAction(Action.Status, "computer whats playing")
    }

    @Test
    fun volumeCommands() {
        assertEquals(Action.VolumeUp(1), actionOf("volume up"))
        assertEquals(Action.VolumeUp(1), actionOf("louder"))
        assertEquals(Action.VolumeUp(1), actionOf("turn it up a bit"))
        assertEquals(Action.VolumeDown(1), actionOf("quieter"))
        assertEquals(Action.VolumeSet(30), actionOf("volume thirty percent"))
        assertEquals(Action.VolumeSet(30), actionOf("volume 30 percent"))
        assertEquals(Action.VolumeSet(45), actionOf("set volume to forty five"))
    }

    @Test
    fun seekCommands() {
        assertEquals(Action.Seek(30), actionOf("forward thirty seconds"))
        assertEquals(Action.Seek(30), actionOf("skip ahead 30 seconds"))
        assertEquals(Action.Seek(-15), actionOf("rewind"))
        assertEquals(Action.Seek(-10), actionOf("go back ten seconds"))
        assertEquals(Action.Seek(-15), actionOf("start over"))
    }

    @Test
    fun statusCommand() {
        assertAction(Action.Status, "what's playing")
        assertAction(Action.Status, "what is this")
        assertAction(Action.Status, "now playing")
    }

    @Test
    fun unrelatedSpeechIsRejected() {
        assertNoMatch("hello there")
        assertNoMatch("turn the lights on")
        assertNoMatch("what time is it")
        assertNoMatch("")
        assertNoMatch("   ")
    }

    @Test
    fun numbersAreNormalised() {
        assertEquals("volume 35", Text.normalize("Volume thirty-five!"))
        assertEquals("go back 15 seconds", Text.normalize("Go  back fifteen seconds."))
        assertEquals("whats playing", Text.normalize("What's playing?"))
    }

    @Test
    fun similarityIsSane() {
        assertEquals(1.0, Text.similarity("next", "next"), 0.0)
        assertEquals(true, Text.similarity("next track", "next trak") > 0.85)
        assertEquals(true, Text.similarity("next", "previous") < 0.4)
    }
}
