package com.xmankevin.lightspot.data.llm.translate

import android.app.Application
import android.net.Uri
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import com.xmankevin.lightspot.data.article.ArticleState
import com.xmankevin.lightspot.data.article.PdfTranslation
import com.xmankevin.lightspot.data.article.pdf.PdfArticleSource
import com.xmankevin.lightspot.data.article.pdf.PdfSourcePage
import com.xmankevin.lightspot.data.article.pdf.PdfTextSource
import com.xmankevin.lightspot.fakes.FakeFeedItem
import android.graphics.RectF
import com.xmankevin.lightspot.data.article.pdf.PdfTextRegion
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PdfTranslationCoordinatorTest {
    private val item = FakeFeedItem.sample("https://example.org/file.pdf", "标题").copy(description = "RSS 不是正文")
    private val ready = ArticleFileBody.PdfReady("content://test/original")
    private val session = object : ArticleSessionStateWriter {
        override var value = ArticleSessionUiState(article = ArticleState(selectedArticle = item, fileBody = ready))
        override fun update(transform: (ArticleSessionUiState) -> ArticleSessionUiState) { value = transform(value) }
    }
    private val messages = mutableListOf<String>()
    private var reads = 0
    private val enabledLlm = mockk<LlmTaskRouter> {
        coEvery { isCapabilityDisabled(AiCapability.TRANSLATION) } returns false
    }
    private val coordinator = PdfTranslationCoordinator(
        session, enabledLlm, mockk(), mockk(), { error("不应访问云端") }, { messages.add(it) }, mockk(),
    ) { _, uri ->
        reads++
        PdfArticleSource("test", uri, PdfTextSource(listOf(PdfSourcePage(0, 100, 100, emptyList()))))
    }

    @Test
    fun noRecognizableTextShowsToastWithoutInferenceOrRssFallback() = runTest {
        coordinator.action(this, item.link, item.title)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("这份 PDF 没有可识别的文字，不支持翻译"), messages)
        assertEquals(ready, session.value.article.fileBody)
        assertNull(coordinator.activeJob(item.link))
    }

    @Test
    fun cancellingBeforeDispatchNeverLeavesTheMenuBusy() = runTest {
        coordinator.action(this, item.link, item.title)
        coordinator.action(this, item.link, item.title)
        testScheduler.advanceUntilIdle()
        assertEquals(0, reads)
        assertEquals(ready, session.value.article.fileBody)
        assertFalse((session.value.article.fileBody as ArticleFileBody.PdfReady).translating)
        assertTrue(messages.isEmpty())
    }

    private fun textSource(uri: Uri) = PdfArticleSource(
        "test", uri,
        PdfTextSource(listOf(PdfSourcePage(0, 100, 100, listOf(PdfTextRegion("Hello", RectF(0f, 0f, 50f, 10f), false))))),
    )

    @Test
    fun cancellingWhileReadingClearsBusyStateWithoutToastOrFailure() = runTest {
        val gate = CompletableDeferred<Unit>()
        val slow = PdfTranslationCoordinator(session, enabledLlm, mockk(), mockk(), { error("不应访问云端") }, { messages.add(it) }, mockk()) { _, uri ->
            gate.await()
            textSource(uri)
        }
        slow.action(this, item.link, item.title)
        testScheduler.advanceUntilIdle()
        assertTrue(slow.activeJob(item.link) != null)
        // 运行中再点一次即取消；重复点击不会另起任务。
        slow.action(this, item.link, item.title)
        testScheduler.advanceUntilIdle()
        assertNull(slow.activeJob(item.link))
        assertEquals(ready, session.value.article.fileBody)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun readFailureMarksFailedAndToastsOnlyForTheOpenArticle() = runTest {
        val failing = PdfTranslationCoordinator(session, enabledLlm, mockk(), mockk(), { error("不应访问云端") }, { messages.add(it) }, mockk()) { _, _ ->
            error("broken file")
        }
        failing.action(this, item.link, item.title)
        testScheduler.advanceUntilIdle()
        val body = session.value.article.fileBody as ArticleFileBody.PdfReady
        assertTrue(body.translationFailed)
        assertFalse(body.translating)
        assertEquals(listOf(PdfTranslationError), messages)
    }

    @Test
    fun disabledTranslationToastsWithoutInference() = runTest {
        val llm = mockk<LlmTaskRouter> { coEvery { isCapabilityDisabled(AiCapability.TRANSLATION) } returns true }
        val disabled = PdfTranslationCoordinator(session, llm, mockk(), mockk(), { error("不应访问云端") }, { messages.add(it) }, mockk()) { _, uri ->
            textSource(uri)
        }
        disabled.action(this, item.link, item.title)
        assertFalse((session.value.article.fileBody as ArticleFileBody.PdfReady).translating)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(AiCapability.TRANSLATION.disabledActionToast()), messages)
        assertEquals(ready, session.value.article.fileBody)
        assertFalse((session.value.article.fileBody as ArticleFileBody.PdfReady).translating)
    }

    @Test
    fun toggleIsLocalAndDoesNotChangeAnotherArticle() = runTest {
        val translated = ready.copy(translation = PdfTranslation("content://test/translated", listOf(0), emptyList()))
        session.value = session.value.copy(article = session.value.article.copy(fileBody = translated))
        coordinator.action(this, "other", item.title)
        assertFalse((session.value.article.fileBody as ArticleFileBody.PdfReady).showTranslation)
        coordinator.action(this, item.link, item.title)
        assertTrue((session.value.article.fileBody as ArticleFileBody.PdfReady).showTranslation)
        coordinator.action(this, item.link, item.title)
        assertEquals(translated, session.value.article.fileBody)
        assertEquals(0, reads)
    }
}
