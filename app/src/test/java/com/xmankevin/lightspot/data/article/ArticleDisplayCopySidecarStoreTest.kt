package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArticleDisplayCopySidecarStoreTest {

    @Test
    fun saveAndGet_roundTrip() {
        val dir = File.createTempFile("display-copy", "").apply { delete(); mkdirs() }
        val store = ArticleDisplayCopySidecarStore(dir)
        val link = "https://example.com/article-1"
        val json = """[{"type":"paragraph","spans":[{"type":"text","text":"Hello"}]}]"""
        val fp = "abc123"
        store.save(link, json, fp)
        val loaded = store.get(link)
        assertNotNull(loaded)
        assertEquals(link, loaded!!.link)
        assertEquals(DisplayCopyCache.FORMATTER_VERSION, loaded.formatterVersion)
        assertEquals(json, loaded.blockJson)
        assertEquals(fp, loaded.rawBlocksFingerprint)
    }

    @Test
    fun deleteForLinks_removesEntry() {
        val dir = File.createTempFile("display-copy-del", "").apply { delete(); mkdirs() }
        val store = ArticleDisplayCopySidecarStore(dir)
        val link = "https://example.com/article-2"
        store.save(link, "[]", "fp")
        assertEquals(1, store.deleteForLinks(listOf(link)))
        assertNull(store.get(link))
    }

    @Test
    fun saveOriginal_keepsTranslatedFields() {
        val dir = File.createTempFile("display-copy-tr", "").apply { delete(); mkdirs() }
        val store = ArticleDisplayCopySidecarStore(dir)
        val link = "https://example.com/article-tr"
        store.saveTranslated(link, """[{"type":"paragraph","spans":[{"type":"text","text":"译"}]}]""", "t-fp")
        store.save(link, """[{"type":"paragraph","spans":[{"type":"text","text":"原"}]}]""", "o-fp")
        val loaded = store.get(link)
        assertNotNull(loaded)
        assertEquals("o-fp", loaded!!.rawBlocksFingerprint)
        assertEquals("t-fp", loaded.rawTranslatedBodyFingerprint)
        assertTrue(loaded.translatedBlockJson!!.contains("译"))
        assertTrue(loaded.blockJson.contains("原"))
    }

    @Test
    fun staleFormatterVersion_returnsNull() {
        val dir = File.createTempFile("display-copy-stale", "").apply { delete(); mkdirs() }
        val store = ArticleDisplayCopySidecarStore(dir)
        val link = "https://example.com/article-3"
        store.save(link, "[]", "fp")
        val file = dir.listFiles()?.firstOrNull()
        assertNotNull(file)
        file!!.writeText(
            """{"link":"$link","formatterVersion":0,"blockJson":"[]","savedAt":0}"""
        )
        assertNull(store.get(link))
    }
}
