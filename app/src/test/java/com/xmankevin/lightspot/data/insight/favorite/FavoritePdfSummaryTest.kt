package com.xmankevin.lightspot.data.insight.favorite

import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.article.pdf.PdfFavoriteContent
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_OTHER
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.fakes.FakeFeedItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FavoritePdfSummaryTest {
    private val pdf = FakeFeedItem.sample("https://lightspot.test/download?id=42", "RSS 标题")
        .copy(description = "RSS 简介", descriptionHtml = "<p>RSS 正文</p>")
    private val host = mockk<FavoriteSummaryHost>(relaxed = true)
    private val coordinator = FavoriteSummaryCoordinator(host)
    private val entries = mutableMapOf<String, FavoriteAutoSummaryEntry>()
    private val queued = mutableListOf<String>()
    // 单独持有：链式写法在 exactly = 0 校验里会把 getter 本身算成调用。
    private val favorites = mockk<FavoritesDataStore>(relaxed = true)

    private fun setup(vararg items: FeedItem) {
        val links = items.map { it.link }.toSet()
        val insights = links.associateWith { link ->
            ArticleInsight(
                link = link,
                quickConclusion = "速览结论",
                narrativeBody = "RSS 速览正文不能覆盖文件。",
                meta = InsightStatusMeta(stalenessHint = "模型已生成"),
            )
        }
        every { host.feedItems() } returns items.toList()
        every { host.favoriteLinks() } returns links
        every { host.articleSessionState.value } returns ArticleSessionUiState()
        every { host.silentAutoSummaryLastTriggerMs } returns mutableMapOf()
        every { host.silentAutoSummaryRetryCooldownMs } returns 30_000L
        every { host.emptyOutputCounts } returns mutableMapOf()
        every { host.inferenceTaskCoordinator.queueState } returns MutableStateFlow(InferenceTaskQueueState())
        every { host.topicClassificationDataStore.hiddenTags } returns flowOf(emptySet())
        every { host.topicClassificationDataStore.tagToTopic } returns flowOf(emptyMap())
        every { host.favoritesDataStore } returns favorites
        coEvery { favorites.getFavoriteLinks() } returns links
        coEvery { favorites.isFavorite(any()) } returns true
        coEvery { host.isPdfFavorite(any()) } returns true
        coEvery { host.articleInsightDataStore.getAll() } returns insights
        coEvery { host.articleInsightDataStore.get(any()) } answers { insights[firstArg<String>()] }
        coEvery { host.favoriteAutoSummaryDataStore.isMigrationDone() } returns false
        coEvery { host.favoriteAutoSummaryDataStore.getAll() } answers { entries.toMap() }
        coEvery { host.favoriteAutoSummaryDataStore.get(any()) } answers { entries[firstArg<String>()] }
        coEvery { host.favoriteAutoSummaryDataStore.set(any(), any()) } answers {
            entries[firstArg()] = secondArg()
        }
        coEvery { host.llmTaskRouter.isCapabilityDisabled(any()) } returns false
        coEvery { host.llmTaskRouter.willUseOnDeviceForFavoriteSummary() } returns true
        coEvery { host.deepSeekDataStore.getEffectiveApiKey() } returns ""
        coEvery { host.topicClassificationDataStore.getTagRenameAliases() } returns emptyMap()
        coEvery { host.topicClassificationDataStore.getTagToTopic() } returns emptyMap()
        coEvery { host.topicClassificationDataStore.getCustomTopics() } returns emptySet()
        coEvery { host.topicClassificationDataStore.getHiddenTags() } returns emptySet()
        coEvery {
            host.onDeviceTaskQueue.runWithTaskId<Any?>(any(), any(), any(), any(), any(), any(), any(), any())
        } coAnswers {
            queued.add(arg<String>(1))
            arg<suspend (String) -> Any?>(7).invoke("favorite-test")
        }
    }

    /** 等待协调器启动的单篇、补跑与批量写回子任务全部完成。 */
    private suspend fun runJobs(block: FavoriteSummaryCoordinator.() -> Unit) = coroutineScope {
        val scope = this
        every { host.appScope } returns scope
        every { host.scope } returns scope
        every { host.exceptionHandler } returns CoroutineExceptionHandler { _, error -> throw error }
        coordinator.block()
    }

    @Test
    fun singleReplacesLegacyRssAndReusesOnlyTheNewPdfSummary() = runBlocking {
        setup(pdf)
        entries[pdf.link] = FavoriteAutoSummaryEntry("RSS 速览正文不能覆盖文件。", emptyList(), 1L)
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent("首页\n\n第三页", listOf(2))
        coEvery {
            host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                "", "首页\n\n第三页", null, pdf.link, null, null, pdf.title,
            )
        } returns Result.success("两页共有的发现。" to listOf("研究"))
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        val entry = entries.getValue(pdf.link)
        assertTrue(entry.fromPdf)
        assertTrue(entry.hasSuccessfulEnhancePayload())
        assertEquals("仅依据可识别内容（有 1 页未识别）：两页共有的发现。", entry.oneLineSummary)
        assertEquals(listOf(InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL), queued)
        coVerify(exactly = 1) { host.pdfFavoriteContent(pdf.link, any()) }
        coVerify(exactly = 0) { host.articleInsightDataStore.get(any()) }
        coVerify(exactly = 0) { host.feedRepo.getArticleBlockCache(any()) }
    }

    @Test
    fun unreadableFileStaysRetryableAndRetryUsesFreshText() = runBlocking {
        setup(pdf)
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent(" \n", listOf(1))
        runJobs { enqueueFavoriteSummaryAfterUserAction(pdf.link) }
        val failure = entries.getValue(pdf.link)
        assertFalse(failure.hasSuccessfulEnhancePayload())
        assertEquals(FAV_AUTO_FAIL_OTHER, failure.lastFailureType)
        assertEquals(0L, failure.generatedAt)
        assertTrue(queued.isEmpty())
        verify(exactly = 0) { host.triggerPreVectorizationAfterFavoriteSummary(any()) }
        coVerify(exactly = 0) { favorites.removeFavorite(any()) }
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent("重新识别的内容", emptyList())
        coEvery {
            host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                "", "重新识别的内容", null, pdf.link, null, null, pdf.title,
            )
        } returns Result.success("完整文档摘要。" to listOf("文档"))
        runJobs { runRetryOtherFavoritesWithoutSummary(exceptLink = "other") }
        assertEquals("完整文档摘要。", entries.getValue(pdf.link).oneLineSummary)
        assertEquals(1, queued.size)
    }

    @Test
    fun migrationWithOnlyOnePdfDoesNotRequireFeedMetadataOrCloudKey() = runBlocking {
        setup(pdf)
        every { host.feedItems() } returns emptyList()
        coEvery { host.feedRepo.getCachedItemByLink(pdf.link) } returns null
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent("保留的文件正文", emptyList())
        coEvery {
            host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(
                "", "保留的文件正文", null, pdf.link, null, null, "",
            )
        } returns Result.success("归档文件摘要。" to listOf("归档"))
        runJobs { runMigrationBatchIfNeeded() }
        val entry = entries.getValue(pdf.link)
        assertTrue(entry.fromPdf)
        assertEquals("归档文件摘要。", entry.oneLineSummary)
    }

    @Test
    fun mixedBatchSkipsUnreadableFilesPreservesArticleReuseAndRejectsTitleFallback() = runBlocking {
        val unreadable = FakeFeedItem.sample("https://lightspot.test/scan.pdf")
        val failed = FakeFeedItem.sample("https://lightspot.test/failed.pdf", "标题占位")
        val article = FakeFeedItem.sample()
        setup(unreadable, pdf, failed, article)
        coEvery { host.pdfFavoriteContent(unreadable.link, any()) } throws IllegalStateException("无法提取")
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent("可识别页", listOf(1, 4))
        coEvery { host.pdfFavoriteContent(failed.link, any()) } returns PdfFavoriteContent("其他 PDF", listOf(1))
        coEvery { host.pdfFavoriteContent(article.link, any()) } returns null
        coEvery { host.feedRepo.getArticleBlockCache(article.link) } returns null
        coEvery { host.feedRepo.descriptionHtmlOf(article) } returns null
        coEvery {
            host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTagsBatch(any(), null)
        } answers {
            val rows = firstArg<List<FavoriteOneLineBatchInput>>()
            assertEquals(3, rows.size)
            assertEquals(FavoriteOneLineBatchInput("", "可识别页"), rows[0])
            assertEquals(FavoriteOneLineBatchInput("", "其他 PDF"), rows[1])
            assertEquals("${article.title} ${article.description}", rows[2].content)
            assertEquals("RSS 速览正文不能覆盖文件。", rows[2].prefilledSummary)
            assertTrue(!rows[2].insightContext.isNullOrBlank())
            Result.success(listOf("文件结论。" to listOf("报告"), failed.title to emptyList(), "另写" to listOf("文章")))
        }
        runJobs { runMigrationBatchIfNeeded() }
        assertEquals("仅依据可识别内容（有 2 页未识别）：文件结论。", entries.getValue(pdf.link).oneLineSummary)
        assertEquals("RSS 速览正文不能覆盖文件。", entries.getValue(article.link).oneLineSummary)
        assertFalse(entries.getValue(article.link).fromPdf)
        // 打不开的文件不写失败记录，下次补跑时重新读取。
        assertNull(entries[unreadable.link])
        assertFalse(entries.getValue(failed.link).hasSuccessfulEnhancePayload())
        verify(exactly = 1) { host.triggerPreVectorizationAfterFavoriteSummary(setOf(pdf.link, article.link)) }
    }

    @Test
    fun downloadFailureKeepsExistingSummaryAndWritesNoFailure() = runBlocking {
        setup(pdf)
        val legacy = FavoriteAutoSummaryEntry("RSS 速览正文不能覆盖文件。", emptyList(), 1L)
        entries[pdf.link] = legacy
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent.Unreadable
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        assertEquals(legacy, entries.getValue(pdf.link))
        entries.clear()
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        assertNull(entries[pdf.link])
        assertTrue(queued.isEmpty())
        verify { host.applyFavoriteGeneratingUi(skipReason = "PDF 暂时无法读取") }
    }

    @Test
    fun migrationKeepsLegacySummaryWhenPdfHasNoTextAndTriesOncePerProcess() = runBlocking {
        setup(pdf)
        val legacy = FavoriteAutoSummaryEntry("RSS 速览正文不能覆盖文件。", listOf("旧标签"), 1L)
        entries[pdf.link] = legacy
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent(" \n", listOf(1))
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        assertEquals(legacy, entries.getValue(pdf.link))
        assertTrue(queued.isEmpty())
        coVerify(exactly = 1) { host.pdfFavoriteContent(pdf.link, false) }
        coVerify(exactly = 0) { favorites.removeFavorite(any()) }
        coVerifyOrder {
            host.markFavoriteGenerating(pdf.link, true)
            host.pdfFavoriteContent(pdf.link, false)
        }
    }

    @Test
    fun migrationKeepsLegacySummaryAndFavoriteWhenGenerationFailsOrIsEmpty() = runBlocking {
        setup(pdf)
        val legacy = FavoriteAutoSummaryEntry("RSS 速览正文不能覆盖文件。", emptyList(), 1L)
        entries[pdf.link] = legacy
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } returns PdfFavoriteContent("文件正文", emptyList())
        coEvery {
            host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(any(), any(), any(), any(), any(), any(), any())
        } returns Result.failure(IllegalStateException("生成内容为空"))
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        assertEquals(legacy, entries.getValue(pdf.link))
        coVerify(exactly = 0) { favorites.removeFavorite(any()) }
        val summaries = host.favoriteAutoSummaryDataStore
        coVerify(exactly = 0) { summaries.remove(any()) }
        assertEquals(1, queued.size)

        val other = FavoriteSummaryCoordinator(host)
        coEvery {
            host.aiRunners.favoriteSummary.generateFavoriteOneLineSummaryAndTags(any(), any(), any(), any(), any(), any(), any())
        } returns Result.success("" to emptyList())
        runJobs { other.runSilentAutoSummaryIfNeeded(pdf.link, bypassCooldown = true) }
        assertEquals(legacy, entries.getValue(pdf.link))
        coVerify(exactly = 0) { favorites.removeFavorite(any()) }
    }

    @Test
    fun migrationBatchReadsOnlyCachedFilesWithoutDownloading() = runBlocking {
        setup(pdf)
        coEvery { host.pdfFavoriteContent(pdf.link, true) } returns PdfFavoriteContent.Unreadable
        runJobs { runMigrationBatchIfNeeded() }
        coVerify(exactly = 0) { host.pdfFavoriteContent(pdf.link, false) }
        assertNull(entries[pdf.link])
        assertTrue(queued.isEmpty())
    }

    @Test
    fun cancellationDoesNotWriteFailureOrEnqueue() = runBlocking {
        setup(pdf)
        coEvery { host.pdfFavoriteContent(pdf.link, any()) } throws CancellationException("取消收藏")
        runJobs { runSilentAutoSummaryIfNeeded(pdf.link) }
        assertNull(entries[pdf.link])
        assertTrue(queued.isEmpty())
    }
}
