package com.xmankevin.lightspot.data.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsPodcastProsodyTest {

    @Test
    fun applyAsciiPunctuation_keepsThousandsComma() {
        val t = TtsPodcastProsody.applyAsciiPunctuationForPodcast("售价1,234元，还行")
        assertTrue(t.contains("1,234"))
        assertTrue(t.contains("，还行"))
    }

    @Test
    fun applyAsciiPunctuation_convertsCommaBetweenWords() {
        val t = TtsPodcastProsody.applyAsciiPunctuationForPodcast("Hello, world")
        assertTrue(t.contains("Hello，"))
    }

    @Test
    fun splitForPcmClauses_twoSentences_lastSilenceZero() {
        val clauses = TtsPodcastProsody.splitForPcmClauses("第一句。第二句")
        assertEquals(2, clauses.size)
        assertEquals("第一句。", clauses[0].first)
        assertEquals(TtsPodcastProsody.PAUSE_AFTER_SENTENCE_MS, clauses[0].second)
        assertEquals("第二句", clauses[1].first)
        assertEquals(0L, clauses[1].second)
    }

    @Test
    fun splitForPcmClauses_commaPauseBetween() {
        val clauses = TtsPodcastProsody.splitForPcmClauses("你好，世界")
        assertEquals(2, clauses.size)
        assertEquals("你好，", clauses[0].first)
        assertEquals(TtsPodcastProsody.PAUSE_AFTER_COMMA_MS, clauses[0].second)
        assertEquals("世界", clauses[1].first)
        assertEquals(0L, clauses[1].second)
    }
}
