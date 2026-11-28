package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceMatchTest {

    private val source = SourceMatch.register(
        """
        class Repo(private val store: Store) {
            fun load(id: String) = store
                .read(
                    id,
                )
            fun log() = Log.i(TAG, "runBlocking is banned here; tab_apply dest=${'$'}dest")
            private val key = "podcast_position_v14903"
            fun busy() = withContext(Dispatchers.IO) { HazeState() }
        }
        """.trimIndent(),
    )

    @Test
    fun hasCode_ignoresWhitespaceAndNewlines() {
        assertTrue(source.hasCode("store.read(id,)"))
        assertTrue(source.hasCode("store.read(id)"))
        assertTrue(source.hasCode("id,"))
        assertFalse(source.hasCode("store.read(id, x)"))
        assertTrue(source.hasCode("withContext( Dispatchers.IO )"))
    }

    @Test
    fun hasCode_doesNotMatchInsideStringLiterals() {
        assertFalse(source.hasCode("runBlocking"))
        assertFalse(source.hasCode("podcast_position_v14903"))
        assertTrue(source.hasCode("\"podcast_position_v14903\""))
    }

    @Test
    fun hasCode_keepsSubstringSemanticsAtEdges() {
        assertTrue(source.hasCode("Haze"))
        assertTrue(source.hasCode("zeState()"))
        assertTrue(source.hasCode("Dispatchers.I"))
        assertFalse(source.hasCode("Dispatchers.Main"))
    }

    @Test
    fun hasText_onlyMatchesLiteralContent() {
        assertTrue(source.hasText("runBlocking is banned"))
        assertTrue(source.hasText("tab_apply dest="))
        assertFalse(source.hasText("withContext"))
    }

    @Test
    fun fragmentCutInsideString_usesFullSourceLexing() {
        val fragment = source.substringAfter("runBlocking is ").substringBefore("private val key")
        assertTrue(fragment.hasText("banned here"))
        assertFalse(fragment.hasCode("banned"))
        assertTrue(fragment.hasCode("Log") || !fragment.contains("Log"))
    }
}
