package com.xmankevin.lightspot.data.feed

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedDisplayCopySidecarStoreTest {

    @Test
    fun saveAndGet_roundTripTitleDescDateInsightAndTranslation() {
        val dir = File.createTempFile("feed-display-copy", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val link = "https://example.com/feed-1"
        store.save(
            FeedDisplayCopySidecarStore.StoredEntry(
                link = link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                savedAt = 1L,
                formattedTitle = "iPhone 15 发布",
                formattedDesc = "增长 20%",
                formattedDate = "5 月 31 日",
                formattedInsight = "一句话速览",
                rawTitleFingerprint = "title-fp",
                rawDescFingerprint = "desc-fp",
                formattedTitleOriginal = "iPhone 15 发布",
                formattedTitleTranslated = "iPhone 15 launched",
                rawTitleOriginalFingerprint = "title-fp",
                rawTitleTranslatedFingerprint = "title-tr-fp",
            ),
        )
        val loaded = store.get(link)
        assertNotNull(loaded)
        assertEquals(link, loaded!!.link)
        assertEquals(DisplayCopyCache.FORMATTER_VERSION, loaded.formatterVersion)
        assertEquals("iPhone 15 发布", loaded.formattedTitle)
        assertEquals("增长 20%", loaded.formattedDesc)
        assertEquals("5 月 31 日", loaded.formattedDate)
        assertEquals("一句话速览", loaded.formattedInsight)
        assertEquals("title-fp", loaded.rawTitleFingerprint)
        assertEquals("iPhone 15 launched", loaded.formattedTitleTranslated)
    }

    @Test
    fun deleteForLinks_removesEntry() {
        val dir = File.createTempFile("feed-display-copy-del", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val link = "https://example.com/feed-2"
        store.save(
            FeedDisplayCopySidecarStore.StoredEntry(
                link = link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                savedAt = 1L,
                formattedTitle = "标题",
                rawTitleFingerprint = "fp",
            ),
        )
        assertEquals(1, store.deleteForLinks(listOf(link)))
        assertNull(store.get(link))
    }

    @Test
    fun staleFormatterVersion_returnsNull() {
        val dir = File.createTempFile("feed-display-copy-stale", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val link = "https://example.com/feed-3"
        store.save(
            FeedDisplayCopySidecarStore.StoredEntry(
                link = link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                savedAt = 1L,
                formattedTitle = "标题",
                rawTitleFingerprint = "fp",
            ),
        )
        val file = dir.listFiles()?.firstOrNull {
            it.name.endsWith(".json") && it.name != FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME
        }
        assertNotNull(file)
        file!!.writeText(
            """{"link":"$link","formatterVersion":0,"formattedTitle":"旧","rawTitleFingerprint":"fp","savedAt":0}""",
        )
        File(dir, FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME).delete()
        assertNull(FeedDisplayCopySidecarStore(dir).get(link))
    }

    @Test
    fun listTitleIndex_newStoreReadsWithoutOpeningPerLinkFiles() {
        val dir = File.createTempFile("feed-display-copy-idx", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val link = "https://example.com/feed-index"
        store.save(
            FeedDisplayCopySidecarStore.StoredEntry(
                link = link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                savedAt = 1L,
                formattedTitle = "iPhone 15 发布",
                formattedTitleOriginal = "iPhone 15 发布",
                formattedTitleTranslated = "iPhone 15 launched",
                rawTitleFingerprint = "fp",
            ),
        )
        dir.listFiles()
            ?.filter { it.name.endsWith(".json") && it.name != FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME }
            ?.forEach { it.delete() }
        val reopened = FeedDisplayCopySidecarStore(dir)
        val loaded = reopened.getForLinks(listOf(link), fillFromDisk = false)
        assertEquals("iPhone 15 发布", loaded[link]?.formattedTitle)
        assertEquals("iPhone 15 launched", loaded[link]?.formattedTitleTranslated)
        assertNull(reopened.get(link))
    }

    @Test
    fun sourceHasNoGetAll() {
        val src = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/feed/FeedDisplayCopySidecarStore.kt"),
            File("../app/src/main/java/com/xmankevin/lightspot/data/feed/FeedDisplayCopySidecarStore.kt"),
        ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 FeedDisplayCopySidecarStore")
        assertTrue(src.hasCode("fun deleteForLinks"))
        assertTrue(src.hasCode("fun getForLinks"))
        assertTrue(src.hasCode("LIST_TITLE_INDEX_NAME"))
        assertTrue(!src.hasCode("fun getAll"))
    }
}
