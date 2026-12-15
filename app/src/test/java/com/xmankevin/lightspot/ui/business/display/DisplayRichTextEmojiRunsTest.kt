package com.xmankevin.lightspot.ui.business.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayRichTextEmojiRunsTest {

    @Test
    fun splitsTextAndEmojiRuns() {
        assertEquals(emptyList<Pair<String, Boolean>>(), "".toEmojiRuns())
        assertEquals(listOf("纯文字 plain" to false), "纯文字 plain".toEmojiRuns())
        assertEquals(
            listOf("a" to false, "\uD83D\uDE00\uD83D\uDE01" to true, "b " to false, "☀" to true),
            "a\uD83D\uDE00\uD83D\uDE01b ☀".toEmojiRuns(),
        )
        assertEquals(listOf("☀" to true, "x" to false), "☀x".toEmojiRuns())
        assertEquals(listOf("\uD83D" to false), "\uD83D".toEmojiRuns())
    }

    @Test
    fun runsConcatenateBackToSource() {
        val source = buildString {
            repeat(2000) { append(if (it % 97 == 0) "\uD83D\uDE00" else "字") }
        }
        val runs = source.toEmojiRuns()
        assertEquals(source, runs.joinToString("") { it.first })
        assertTrue(runs.zipWithNext().all { (a, b) -> a.second != b.second })
    }
}
