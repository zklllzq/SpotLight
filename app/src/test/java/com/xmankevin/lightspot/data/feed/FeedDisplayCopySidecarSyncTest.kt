package com.xmankevin.lightspot.data.feed

import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class FeedDisplayCopySidecarSyncTest {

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
    fun persistThenRead_usesFormattedTitle() {
        val dir = File.createTempFile("feed-dcs-sync", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/a", "iPhone15发布", "增长20%")
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, item)
        val maps = FeedDisplayCopySidecarSync.readDisplayMaps(store, listOf(item))
        assertEquals("iPhone 15 发布", maps.formattedTitles[item.link])
    }

    @Test
    fun titleChange_rewritesSidecar() {
        val dir = File.createTempFile("feed-dcs-sync-chg", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val link = "https://example.com/b"
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, sampleItem(link, "iPhone15发布"))
        val first = store.get(link)!!.formattedTitle
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, sampleItem(link, "任天堂Switch2发布"))
        val second = store.get(link)!!.formattedTitle
        assertEquals("iPhone 15 发布", first)
        assertEquals("任天堂 Switch2 发布", second)
        assertNotEquals(first, second)
    }

    @Test
    fun pickTitle_switchesTranslationFieldWithoutRequiringRewrite() {
        val dir = File.createTempFile("feed-dcs-sync-tr", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/c", "Hello World")
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, item, translatedTitle = "你好世界")
        val entry = store.get(item.link)!!
        val original = FeedDisplayCopySidecarSync.pickTitle(entry, showOriginal = true, translatedRaw = "你好世界")
        val translated = FeedDisplayCopySidecarSync.pickTitle(entry, showOriginal = false, translatedRaw = "你好世界")
        assertEquals(entry.formattedTitleOriginal ?: entry.formattedTitle, original)
        assertEquals(entry.formattedTitleTranslated, translated)
        assertTrue(translated.isNotBlank())
        val defaultToTranslated = FeedDisplayCopySidecarSync.readDisplayMaps(store, listOf(item))
        assertEquals(entry.formattedTitleTranslated, defaultToTranslated.formattedTitles[item.link])
        val explicitOriginal = FeedDisplayCopySidecarSync.readDisplayMaps(
            store,
            listOf(item),
            perItemShowOriginal = mapOf(item.link to true),
        )
        assertEquals(entry.formattedTitleOriginal ?: entry.formattedTitle, explicitOriginal.formattedTitles[item.link])
    }

    @Test
    fun readFirstScreenMaps_onlyReadsLimit() {
        val dir = File.createTempFile("feed-dcs-sync-first", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val items = (1..25).map { i ->
            sampleItem("https://example.com/$i", "iPhone${i}发布")
        }
        items.forEach { FeedDisplayCopySidecarSync.persistFromFeedItem(store, it) }
        val maps = FeedDisplayCopySidecarSync.readFirstScreenMaps(store, items, limit = 20)
        assertEquals(20, maps.formattedTitles.size)
        assertTrue(maps.formattedTitles.containsKey(items[0].link))
        assertTrue(maps.formattedTitles.containsKey(items[19].link))
        assertTrue(!maps.formattedTitles.containsKey(items[20].link))
    }

    @Test
    fun ensuringSidecar_persistsMissThenReadsTitle() {
        val dir = File.createTempFile("feed-dcs-sync-ensure", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/ensure", "iPhone15发布", "增长20%")
        val empty = FeedDisplayCopySidecarSync.readDisplayMaps(store, listOf(item))
        assertTrue(empty.formattedTitles.isEmpty())
        val maps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(store, listOf(item), searchQuery = "增长")
        assertEquals("iPhone 15 发布", maps.formattedTitles[item.link])
        assertTrue(maps.formattedDescSnippets[item.link]?.contains("增长") == true)
        val persisted = store.get(item.link)
        assertTrue(persisted?.formattedTitle?.isNotBlank() == true)
    }

    @Test
    fun ensuringSidecar_reusesExistingHitWithoutRewrite() {
        val dir = File.createTempFile("feed-dcs-sync-reuse", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/reuse", "iPhone15发布")
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, item)
        val firstSavedAt = store.get(item.link)!!.savedAt
        Thread.sleep(5)
        val maps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(store, listOf(item))
        assertEquals("iPhone 15 发布", maps.formattedTitles[item.link])
        assertEquals(firstSavedAt, store.get(item.link)!!.savedAt)
    }

    @Test
    fun staleFingerprint_treatedAsMiss() {
        val dir = File.createTempFile("feed-dcs-sync-miss", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/d", "Hello")
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, item)
        val file = dir.listFiles()!!.first {
            it.name.endsWith(".json") && it.name != FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME
        }
        file.writeText(
            """{"link":"${item.link}","formatterVersion":0,"formattedTitle":"旧","rawTitleFingerprint":"x","savedAt":0}""",
        )
        File(dir, FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME).delete()
        val reopened = FeedDisplayCopySidecarStore(dir)
        assertNull(reopened.get(item.link))
        val maps = FeedDisplayCopySidecarSync.readDisplayMaps(reopened, listOf(item))
        assertTrue(maps.formattedTitles.isEmpty())
    }

    @Test
    fun reopenedStore_indexFingerprintsHit_noPerLinkReadOrRewrite() {
        val dir = File.createTempFile("feed-dcs-sync-idxfp", "").apply { delete(); mkdirs() }
        val item = sampleItem("https://example.com/idx", "iPhone15发布", "增长20%")
        val writer = FeedDisplayCopySidecarStore(dir)
        FeedDisplayCopySidecarSync.persistFromFeedItem(writer, item, translatedTitle = "iPhone 15 launched")
        val expected = writer.get(item.link)!!.formattedTitleTranslated
        perLinkFiles(dir).forEach { it.delete() }

        val reopened = FeedDisplayCopySidecarStore(dir)
        val maps = FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(
            reopened,
            listOf(item),
            translations = mapOf(item.link to translation("iPhone 15 launched")),
        )
        assertEquals(expected, maps.formattedTitles[item.link])
        assertTrue(perLinkFiles(dir).isEmpty())
    }

    @Test
    fun legacyIndexWithoutFingerprints_backfilledOnce() {
        val dir = File.createTempFile("feed-dcs-sync-legacy", "").apply { delete(); mkdirs() }
        val item = sampleItem("https://example.com/legacy", "iPhone15发布", "增长20%")
        FeedDisplayCopySidecarSync.persistFromFeedItem(FeedDisplayCopySidecarStore(dir), item)
        val entry = FeedDisplayCopySidecarStore(dir).get(item.link)!!
        File(dir, FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME).writeText(
            """{"formatterVersion":${entry.formatterVersion},"items":[{"link":"${item.link}",""" +
                """"title":"${entry.formattedTitle}","desc":"${entry.formattedDesc}"}]}""",
        )
        assertEquals("", indexOnlyEntry(dir, item.link)?.rawTitleFingerprint)

        FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(FeedDisplayCopySidecarStore(dir), listOf(item))
        assertEquals(entry.savedAt, FeedDisplayCopySidecarStore(dir).get(item.link)!!.savedAt)
        val backfilled = indexOnlyEntry(dir, item.link)
        assertEquals(entry.rawTitleFingerprint, backfilled?.rawTitleFingerprint)
        assertEquals(entry.rawDescFingerprint, backfilled?.rawDescFingerprint)
    }

    private fun indexOnlyEntry(dir: File, link: String): FeedDisplayCopySidecarStore.StoredEntry? {
        val copy = File.createTempFile("feed-dcs-index-only", "").apply { delete(); mkdirs() }
        File(dir, FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME)
            .copyTo(File(copy, FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME))
        return FeedDisplayCopySidecarStore(copy).getForLinks(listOf(link), fillFromDisk = false)[link]
    }

    @Test
    fun unchangedStore_doesNotRewriteIndex() {
        val dir = File.createTempFile("feed-dcs-sync-clean", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/clean", "iPhone15发布")
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, item)
        val index = File(dir, FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME)
        index.setLastModified(1_000L)

        FeedDisplayCopySidecarSync.readDisplayMapsEnsuringSidecar(store, listOf(item))
        FeedDisplayCopySidecarSync.persistAll(store, listOf(item))
        store.flushListTitleIndex()
        assertEquals(1_000L, index.lastModified())

        FeedDisplayCopySidecarSync.persistFromFeedItem(store, sampleItem(item.link, "任天堂Switch2发布"))
        assertNotEquals(1_000L, index.lastModified())
    }

    @Test
    fun sameLinkNewDescription_stillNeedsPersist() {
        val dir = File.createTempFile("feed-dcs-sync-desc", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        val item = sampleItem("https://example.com/desc", "标题", "旧摘要")
        FeedDisplayCopySidecarSync.persistFromFeedItem(store, item)
        val existing = store.get(item.link)
        assertTrue(!FeedDisplayCopySidecarSync.sidecarNeedsPersist(existing, item))
        assertTrue(FeedDisplayCopySidecarSync.sidecarNeedsPersist(existing, item.copy(description = "新摘要")))
        assertTrue(FeedDisplayCopySidecarSync.sidecarNeedsPersist(existing, item, translatedTitle = "Title"))
    }

    @Test
    fun persistMissingTranslatedTitles_indexHit_skipsPerLinkFiles_missStillPersists() {
        val dir = File.createTempFile("feed-dcs-sync-trmiss", "").apply { delete(); mkdirs() }
        val done = sampleItem("https://example.com/tr-done", "Hello")
        val todo = sampleItem("https://example.com/tr-todo", "World")
        FeedDisplayCopySidecarSync.persistFromFeedItem(FeedDisplayCopySidecarStore(dir), done, translatedTitle = "你好")
        perLinkFiles(dir).forEach { it.delete() }

        val reopened = FeedDisplayCopySidecarStore(dir)
        FeedDisplayCopySidecarSync.persistMissingTranslatedTitles(
            reopened,
            listOf(done, todo),
            mapOf(done.link to translation("你好"), todo.link to translation("世界")),
        )
        assertEquals(1, perLinkFiles(dir).size)
        assertTrue(!reopened.get(todo.link)?.formattedTitleTranslated.isNullOrBlank())
    }

    @Test
    fun persistAll_emptyList_isNoOp() {
        val dir = File.createTempFile("feed-dcs-sync-empty", "").apply { delete(); mkdirs() }
        val store = FeedDisplayCopySidecarStore(dir)
        FeedDisplayCopySidecarSync.persistAll(store, emptyList())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".json") })
    }

    private fun perLinkFiles(dir: File): List<File> =
        dir.listFiles().orEmpty().filter { it.name.endsWith(".json") && it.name != FeedDisplayCopySidecarStore.LIST_TITLE_INDEX_NAME }

    private fun translation(title: String): TranslationCacheEntry =
        TranslationCacheEntry(translatedTitle = title, translatedBody = "", generatedAt = 1L)

    private fun sampleItem(link: String, title: String, description: String = ""): FeedItem =
        FeedItem(
            title = title,
            link = link,
            description = description,
            pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
            source = "测试",
        )
}
