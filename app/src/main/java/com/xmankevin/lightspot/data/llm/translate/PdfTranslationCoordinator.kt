package com.xmankevin.lightspot.data.llm.translate

import android.net.Uri
import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
import com.xmankevin.lightspot.data.article.PdfTranslation
import com.xmankevin.lightspot.data.article.pdf.PdfArticleRepository
import com.xmankevin.lightspot.data.article.pdf.PdfArticleSource
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.disabledActionToast
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal const val PdfUnsupportedTranslation = "这份 PDF 没有可识别的文字，不支持翻译"
internal const val PdfTranslationError = "PDF 翻译失败，请重试"
internal const val PdfTranslationOpenError = "无法打开 PDF 译文，已切回原文"
internal const val PdfTranslationPartial = "PDF 部分翻译完成："
internal const val PdfTranslationNotReady = "PDF 尚未加载完成"
internal const val PdfTranslationLoadError = "PDF 加载失败，请重新加载"

internal fun isPdfTranslationNotice(message: String): Boolean = when (message) {
    PdfUnsupportedTranslation, PdfTranslationError, PdfTranslationOpenError,
    PdfTranslationNotReady, PdfTranslationLoadError -> true
    else -> message.startsWith(PdfTranslationPartial)
}

internal class PdfTranslationCoordinator(
    private val session: ArticleSessionStateWriter,
    private val llm: LlmTaskRouter,
    private val runner: TranslationRunner,
    private val queue: OnDeviceTaskQueue,
    private val cloudReady: suspend () -> Boolean,
    private val toast: (String) -> Unit,
    private val repository: PdfArticleRepository,
    private val readSource: suspend (String, Uri) -> PdfArticleSource = repository::source,
) {
    private val jobs = ConcurrentHashMap<String, Job>()

    fun activeJob(link: String): Job? = jobs[link]?.takeIf { it.isActive }

    private fun update(link: String, uri: String, change: (ArticleFileBody.PdfReady) -> ArticleFileBody.PdfReady) {
        session.update { state ->
            val article = state.article
            val current = article.fileBody as? ArticleFileBody.PdfReady
            if (article.selectedArticle?.link != link || current?.uri != uri) state
            else state.copy(article = article.copy(fileBody = change(current)))
        }
    }

    fun action(scope: CoroutineScope, link: String, title: String) {
        val article = session.value.article
        if (article.selectedArticle?.link != link) return
        val pdf = article.fileBody as? ArticleFileBody.PdfReady
        if (pdf == null) {
            toast(if (article.fileBody == ArticleFileBody.PdfFailed) PdfTranslationLoadError else PdfTranslationNotReady)
            return
        }
        val existing = jobs[link]
        if (pdf.translating || existing?.isActive == true) {
            existing?.cancel() ?: update(link, pdf.uri) { it.copy(translating = false) }
            return
        }
        if (pdf.translation != null) {
            update(link, pdf.uri) { it.copy(showTranslation = !it.showTranslation) }
            return
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            fun notifyCurrent(message: String) {
                if (session.value.article.selectedArticle?.link == link) toast(message)
            }
            try {
                if (llm.isCapabilityDisabled(AiCapability.TRANSLATION)) {
                    notifyCurrent(AiCapability.TRANSLATION.disabledActionToast())
                    return@launch
                }
                update(link, pdf.uri) { it.copy(translating = true, translationFailed = false) }
                val language = Locale.getDefault().language
                val source = readSource(link, Uri.parse(pdf.uri))
                currentCoroutineContext().ensureActive()
                if (source.content.pages.none { page -> page.regions.any { it.text.any(Char::isLetter) } }) {
                    notifyCurrent(PdfUnsupportedTranslation)
                    return@launch
                }
                val local = llm.willUseOnDeviceForTranslation()
                if (!local && !cloudReady()) return@launch
                val result = PerfTrace.asyncSection("PdfTranslation.translateAndPublish") {
                    translate(source, link, title, language, local)
                }
                currentCoroutineContext().ensureActive()
                update(link, pdf.uri) { it.copy(translation = result, showTranslation = true, translating = false) }
                if (result.skippedPages.isNotEmpty()) {
                    notifyCurrent("${PdfTranslationPartial}有 ${result.skippedPages.size} 页未识别到文字，已保留原页")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("LightSpot/Translate", "PDF translation failed: ${error.javaClass.simpleName}")
                update(link, pdf.uri) { it.copy(translationFailed = true) }
                notifyCurrent(PdfTranslationError)
            }
        }
        val previous = jobs.putIfAbsent(link, job)
        if (previous != null) {
            job.cancel()
            update(link, pdf.uri) { it.copy(translating = previous.isActive) }
            return
        }
        // 翻译态只在确认 AI 翻译仍开启后进入；关闭时与普通资讯一样只 toast，不闪 translating。
        job.invokeOnCompletion {
            update(link, pdf.uri) { it.copy(translating = false) }
            jobs.remove(link, job)
        }
        job.start()
    }

    private suspend fun translate(
        source: PdfArticleSource,
        link: String,
        title: String,
        language: String,
        local: Boolean,
    ): PdfTranslation {
        val task = UUID.randomUUID().toString()
        val caller = currentCoroutineContext()
        suspend fun generate() = runCatchingCancellable {
            caller.ensureActive()
            val dest = runner.translatePdfRegions(source.content, language, local)
            caller.ensureActive()
            llm.reportPhase("排版中")
            repository.publish(link, source, language, dest)
        }
        try {
            return if (local) {
                queue.run(ModelSlot.SUMMARY, "翻译", articleTitle = title, articleLink = link, taskIdOverride = task) {
                    generate()
                }.getOrThrow()
            } else {
                llm.reportCloudTask(
                    "翻译", articleTitle = title, articleLink = link, taskIdOverride = task,
                    cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.TRANSLATION),
                ) { generate() }.getOrThrow()
            }
        } catch (cancelled: CancellationException) {
            if (local) queue.cancelTask(task) else llm.cancelCloudTask(task)
            throw cancelled
        }
    }
}
