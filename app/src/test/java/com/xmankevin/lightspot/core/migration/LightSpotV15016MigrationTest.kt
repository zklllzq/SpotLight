package com.xmankevin.lightspot.core.migration

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LightSpotV15016MigrationTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    private val ctx = object : MigrationStepContext {
        override val originVersion = 15015
        override val targetVersion = 15016
        override val runId = "run-v15016"
        override fun hasWriterLease(runId: String) = true
    }

    private fun step() = LightSpotV15016Migration.steps(app, Dispatchers.Unconfined).single()

    @Test
    fun overlay15015to15016_declaresPdfStorage() {
        val decl = LightSpotV15016Migration.declaration()
        assertFalse(decl.noStorageChanges)
        assertEquals(listOf("fav_auto_summary", "article_pdf"), decl.changes.single().affectedStores)

        val plan = LightSpotMigrationManifest.registry().plan(15015, 15016)
        assertEquals(listOf(15016), plan.mergedVersionCodes)
        assertEquals(listOf(LightSpotV15016Migration.PDF_EDITION_STEP_ID), plan.candidateStepIds)
        assertEquals(LightSpotV15016Migration.PDF_EDITION_STEP_ID, step().id)
    }

    @Test
    fun factory_wiresTheStepWithContext() {
        val factory = SourceGuard.read("core/migration/LightSpotMigrationFactory.kt")
        assertTrue(factory.hasCode("LightSpotV15016Migration.steps(ctx)"))
    }

    @Test
    fun legacyCachePdfMovesToPrivateDirWithoutOverwriting() = runBlocking {
        val legacy = File(app.cacheDir, "article_pdf").apply { mkdirs() }
        File(legacy, "aaaaaaaaaaaaaaaa.pdf").writeText("%PDF-old")
        File(legacy, "bbbbbbbbbbbbbbbb.pdf").writeText("%PDF-legacy")
        File(legacy, "cccccccccccccccc.pdf.tmp.1").writeText("partial")
        File(legacy, "0123abcd.translated.pdf").writeText("%PDF-edition")
        File(legacy, "0123abcd.translated.pdf.pages").writeText("idx")
        val private = File(app.filesDir, "article_pdf").apply { mkdirs() }
        File(private, "bbbbbbbbbbbbbbbb.pdf").writeText("%PDF-new")

        val step = step()
        assertTrue(step.inspect(ctx).requiresWork)
        step.execute(ctx, null) {}

        assertEquals("%PDF-old", File(private, "aaaaaaaaaaaaaaaa.pdf").readBytes().decodeToString())
        assertEquals("已有的私有文件不被旧缓存覆盖", "%PDF-new", File(private, "bbbbbbbbbbbbbbbb.pdf").readBytes().decodeToString())
        assertFalse("未完成的下载不搬", File(private, "cccccccccccccccc.pdf.tmp.1").exists())
        assertFalse("旧命名译本用不上，不搬", File(private, "0123abcd.translated.pdf").exists())
        assertFalse(File(private, "0123abcd.translated.pdf.pages").exists())
        assertFalse(legacy.exists())
        assertTrue(step.validate(ctx))
        assertFalse(step.inspect(ctx).requiresWork)
    }

    @Test
    fun noLegacyCacheNeedsNoMigrationPage() = runBlocking {
        File(app.cacheDir, "article_pdf").deleteRecursively()
        assertFalse(ArticlePdfDocumentStore.hasLegacyCache(app))
        assertFalse(step().inspect(ctx).requiresWork)
    }

    @Test
    fun oldFavoriteSummaryRowReadsAsNotFromPdf() {
        val old = """{"oneLineSummary":"一句话","tags":["a"],"generatedAt":1}"""
        val entry = LightSpotJsonEngine.shared.decodeFromString(FavoriteAutoSummaryEntry.serializer(), old)
        assertFalse(entry.fromPdf)
    }
}
