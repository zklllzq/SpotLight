package com.xmankevin.lightspot.data.feed

import android.util.Log
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class FeedDisplayCopySidecarStoreTest {

    /** 调试变体下整份索引重写会打诊断日志。 */
    @Before
    fun mockLog() {
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
    }

    @After
    fun unmockLog() {
        unmockkStatic(Log::class)
    }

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
    fun deleteForLinks_beforeIndexHydrated_rowStaysGoneAfterReopen() {
        val dir = File.createTempFile("feed-display-copy-del-cold", "").apply { delete(); mkdirs() }
        val writer = FeedDisplayCopySidecarStore(dir)
        writer.save(entry("https://example.com/a"))
        writer.save(entry("https://example.com/b"))

        FeedDisplayCopySidecarStore(dir).deleteForLinks(listOf("https://example.com/a"))

        val loaded = FeedDisplayCopySidecarStore(dir)
            .getForLinks(listOf("https://example.com/a", "https://example.com/b"), fillFromDisk = false)
        assertNull(loaded["https://example.com/a"])
        assertNotNull(loaded["https://example.com/b"])
    }

    @Test
    fun pruneOrphans_keepsOnlyKeepLinks_rowsAndFiles() {
        val dir = File.createTempFile("feed-display-copy-orphan", "").apply { delete(); mkdirs() }
        val writer = FeedDisplayCopySidecarStore(dir)
        listOf("a", "b", "c").forEach { writer.save(entry("https://example.com/$it")) }
        File(dir, "${FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME}.tmp.1").writeText("x")

        val result = FeedDisplayCopySidecarStore(dir)
            .pruneOrphans(setOf("https://example.com/a"), startedAtMs = System.currentTimeMillis() + 60_000L)
        assertEquals(2, result.rows)
        assertEquals(3, result.files)

        val reopened = FeedDisplayCopySidecarStore(dir)
        val rows = reopened.getForLinks(
            listOf("https://example.com/a", "https://example.com/b", "https://example.com/c"),
            fillFromDisk = false,
        )
        assertEquals(setOf("https://example.com/a"), rows.keys)
        assertNull(reopened.get("https://example.com/b"))
        assertNotNull(reopened.get("https://example.com/a"))
        assertEquals(2, dir.listFiles()!!.size)
    }

    @Test
    fun pruneOrphans_spareFilesWrittenAfterStart() {
        val dir = File.createTempFile("feed-display-copy-orphan-new", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        store.save(entry("https://example.com/new"))
        val result = store.pruneOrphans(emptySet(), startedAtMs = 0L)
        assertEquals(0, result.files)
    }

    @Test
    fun clearAll_removesEverything() {
        val dir = File.createTempFile("feed-display-copy-clear", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        store.save(entry("https://example.com/a"))
        store.clearAll()
        assertTrue(dir.listFiles().isNullOrEmpty())
        assertNull(store.get("https://example.com/a"))
        assertNull(FeedDisplayCopySidecarStore(dir).get("https://example.com/a"))
    }

    private fun entry(link: String) = FeedDisplayCopySidecarStore.StoredEntry(
        link = link,
        formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
        savedAt = 1L,
        formattedTitle = "标题 $link",
        rawTitleFingerprint = "fp",
    )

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
