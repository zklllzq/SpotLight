package com.xmankevin.lightspot.data.article.pdf

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ArticlePdfDocumentStoreCleanupTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val store = ArticlePdfDocumentStore

    private class Files(val original: File, val edition: File, val index: File)

    private fun seed(link: String, ageMs: Long = 0L): Files {
        val original = store.fileFor(app, link).apply { writeText("%PDF-1") }
        val edition = store.editionFile(original, "e1").apply { writeText("%PDF-2") }
        val index = File("${edition.path}.pages").apply { writeText("idx") }
        if (ageMs > 0) listOf(original, edition, index).forEach { it.setLastModified(System.currentTimeMillis() - ageMs) }
        return Files(original, edition, index)
    }

    private fun Files.all() = listOf(original, edition, index)

    @Before
    fun clean() {
        store.deleteAll(app)
    }

    @Test
    fun filesLiveInPrivateDirNotSystemCache() {
        val original = store.fileFor(app, "https://a.example/x.pdf")
        assertEquals(File(app.filesDir, "article_pdf"), original.parentFile)
    }

    @Test
    fun deleteForLinksRemovesOriginalEditionAndIndexOfThatLinkOnly() {
        val gone = seed("https://a.example/1.pdf")
        val kept = seed("https://a.example/2.pdf")
        store.deleteForLinks(app, listOf("https://a.example/1.pdf"))
        gone.all().forEach { assertFalse(it.name, it.exists()) }
        kept.all().forEach { assertTrue(it.name, it.exists()) }
    }

    @Test
    fun clearingTranslationsKeepsOriginalsAndInFlightLayout() {
        val files = seed("https://a.example/1.pdf")
        val inFlight = File(files.original.parentFile, "${PDF_EDITION_TMP_PREFIX}123.tmp").apply { writeText("partial") }
        store.deleteAllEditions(app)
        assertTrue(files.original.exists())
        assertFalse(files.edition.exists())
        assertFalse(files.index.exists())
        assertTrue("正在排版的译本由发布任务自己发布或删除", inFlight.exists())
    }

    @Test
    fun sweepDeletesStaleLayoutLeftByCrash() {
        val day = 24L * 60 * 60 * 1000
        val stale = File(store.fileFor(app, "https://a.example/1.pdf").parentFile, "${PDF_EDITION_TMP_PREFIX}9.tmp")
            .apply { writeText("partial"); setLastModified(System.currentTimeMillis() - 30 * day) }
        store.pruneUnreferenced(app, keepLinks = emptySet(), cutoffMs = System.currentTimeMillis() - 7 * day)
        assertFalse(stale.exists())
    }

    @Test
    fun manualCleanupDeletesEverything() {
        val files = seed("https://a.example/1.pdf")
        store.deleteAll(app)
        files.all().forEach { assertFalse(it.exists()) }
    }

    @Test
    fun sweepKeepsReferencedAndRecentFilesAndDeletesOldOrphans() {
        val day = 24L * 60 * 60 * 1000
        val favorite = seed("https://a.example/fav.pdf", ageMs = 30 * day)
        val orphanOld = seed("https://a.example/old.pdf", ageMs = 30 * day)
        val orphanRecent = seed("https://a.example/new.pdf")
        store.pruneUnreferenced(app, keepLinks = setOf("https://a.example/fav.pdf"), cutoffMs = System.currentTimeMillis() - 7 * day)
        favorite.all().forEach { assertTrue("收藏的 PDF 超龄也保留", it.exists()) }
        orphanOld.all().forEach { assertFalse("不再被引用的超龄文件删除", it.exists()) }
        orphanRecent.all().forEach { assertTrue("刚下载的孤儿留到超龄", it.exists()) }
    }
}
