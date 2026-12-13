package com.xmankevin.lightspot.data.article.pdf

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleWafUnlockPolicy
import com.xmankevin.lightspot.data.article.PdfPageExpansion
import com.xmankevin.lightspot.data.article.PdfTranslation
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.hash.sha256Hex
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.lang.ref.SoftReference
import java.util.Locale

/** [readable] 为假表示这次没能下载或打开文件，和「文件里确实没有可识别文字」分开处理。 */
internal data class PdfFavoriteContent(val text: String, val skippedPages: List<Int>, val readable: Boolean = true) {
    companion object {
        val Unreadable = PdfFavoriteContent("", emptyList(), readable = false)
    }
}

internal fun PdfTextSource.favoriteContent(): PdfFavoriteContent {
    val text = pages.joinToString("\n\n") { page ->
        page.regions.joinToString("\n") { it.text.trim() }
    }.trim()
    return PdfFavoriteContent(text, pages.filter { page -> page.regions.none { it.text.isNotBlank() } }.map { it.index + 1 })
}

internal data class PdfArticleSource(val key: String, val uri: Uri, val content: PdfTextSource)

private const val MAX_INDEX_COUNT = 1_000_000

private fun PdfTranslation.checkPageLayout() {
    check(sourcePageIndices.size in 1..MAX_INDEX_COUNT && sourcePageIndices.size == pageHeights.size)
    check(sourcePageIndices.last() == sourceHeights.lastIndex && sourceHeights.all { it > 0 })
    check(pageExpansions.size == sourceHeights.size)
    var remaining = MAX_INDEX_COUNT
    var previous = -1
    for ((i, page) in sourcePageIndices.withIndex()) {
        check(page in sourceHeights.indices && page in previous..previous + 1)
        check(pageHeights[i] > 0)
        if (page == previous) continue // 续页不占用新的原页扩展表。
        previous = page
        val segments = pageExpansions[page]
        check(segments.size <= remaining)
        remaining -= segments.size
        var bottom = 0f
        var extra = 0.0
        for (segment in segments) {
            check(segment.top >= bottom && segment.top < segment.bottom && segment.bottom <= sourceHeights[page])
            check(segment.extra.isFinite() && segment.extra > 0f)
            bottom = segment.bottom
            extra += segment.extra
        }
        // 主体之后还可以有页脚和补译，但主体本身必须完整容纳在这张译页。
        check(extra.toFloat() <= pageHeights[i] - sourceHeights[page])
    }
    check(skippedPages.size <= sourceHeights.size && skippedPages.all { it in 1..sourceHeights.size })
}

/** 页高与源页表同一次发布。缺项、越界或文档已被替换都不能拿来定位。 */
internal fun PdfTranslation.writeIndex(out: DataOutputStream, length: Long) {
    checkPageLayout()
    out.writeLong(length)
    out.writeInt(sourcePageIndices.size)
    sourcePageIndices.forEach(out::writeInt)
    sourceHeights.forEach(out::writeInt)
    pageHeights.forEach(out::writeInt)
    out.writeInt(skippedPages.size)
    skippedPages.forEach(out::writeInt)
    for (segments in pageExpansions) {
        out.writeInt(segments.size)
        for (segment in segments) {
            out.writeFloat(segment.top)
            out.writeFloat(segment.bottom)
            out.writeFloat(segment.extra)
        }
    }
}

internal fun readPdfTranslationIndex(input: DataInputStream, length: Long, uri: String): PdfTranslation {
    check(input.readLong() == length)
    val size = input.readInt()
    check(size in 1..MAX_INDEX_COUNT)
    val pages = List(size) { input.readInt() }
    check(pages.last() in pages.indices)
    val original = List(pages.last() + 1) { input.readInt() }
    val heights = List(size) { input.readInt() }
    val skipped = input.readInt()
    check(skipped in 0..original.size)
    val missing = List(skipped) { input.readInt() }
    var remaining = MAX_INDEX_COUNT
    val expansions = List(original.size) {
        val count = input.readInt()
        check(count in 0..remaining)
        remaining -= count
        if (count == 0) emptyList() else List(count) {
            PdfPageExpansion(input.readFloat(), input.readFloat(), input.readFloat())
        }
    }
    check(input.read() == -1)
    return PdfTranslation(uri, pages, missing, original, heights, expansions).also { it.checkPageLayout() }
}

/**
 * PDF 文字和译本都以本地原件为准，不读写同一链接的 RSS 译文缓存。
 * 进程内只有一份（由 AppContainer 创建并注入），识别锁和发布锁才能真正互斥。
 */
class PdfArticleRepository(private val context: Context) {
    private val extraction = Mutex()
    private val publishing = Mutex()
    private var recent = SoftReference<PdfArticleSource>(null)

    private fun key(file: File) = "${file.nameWithoutExtension}-${file.lastModified()}-${file.length()}"

    /** 只看链接和本地原件，不下载、不识别；无后缀的链接可能已通过响应类型识别为 PDF。只在 IO 调用。 */
    internal fun isPdfLink(link: String, knownPdf: Boolean = false): Boolean {
        val store = ArticlePdfDocumentStore
        return knownPdf || ArticleWafUnlockPolicy.isPdfArticleUrl(link) || store.hasPdfMagic(store.fileFor(context, link))
    }

    /** [localOnly] 为真时只读已缓存的原件，没有缓存按这次读不到处理，不发起下载。 */
    internal suspend fun favoriteContent(
        link: String,
        knownPdf: Boolean = false,
        localOnly: Boolean = false,
    ): PdfFavoriteContent? {
        if (!isPdfLink(link, knownPdf)) return null
        val store = ArticlePdfDocumentStore
        val uri = if (localOnly) {
            store.fileFor(context, link).takeIf { store.hasPdfMagic(it) }?.let { store.uriFor(context, it) }
        } else {
            store.ensureLocalUri(context, link)
        } ?: return PdfFavoriteContent.Unreadable
        return source(link, uri).content.favoriteContent()
    }

    /** 限制同时驻留的 OCR 位图；锁不跨推理、译本排版或网络下载。 */
    internal suspend fun source(link: String, uri: Uri): PdfArticleSource =
        PerfTrace.ioSection("PdfArticle.extract") {
            extraction.withLock {
                val file = ArticlePdfDocumentStore.fileFor(context, link)
                val id = key(file)
                recent.get()?.takeIf { it.key == id && it.uri == uri } ?: run {
                    val result = PdfArticleSource(id, uri, PdfTextExtractionEngine.extract(context, uri))
                    check(file.isFile && key(file) == id)
                    if (result.content.pages.any { it.regions.isNotEmpty() }) recent = SoftReference(result)
                    result
                }
            }
        }

    private fun edition(original: File, language: String): File {
        // 旧译本没有原位扩展布局和页内映射，不能复用。
        val id = sha256Hex("${key(original)}:$language:inline-reflow").take(32)
        return ArticlePdfDocumentStore.editionFile(original, id)
    }

    /** 索引先写、译本最后改名发布，读取时校验文件长度与页码映射；译本被清理后仍可读原件。只在 IO 调用。 */
    internal fun cachedTranslation(link: String, language: String = Locale.getDefault().language): PdfTranslation? {
        val store = ArticlePdfDocumentStore
        val file = edition(store.fileFor(context, link), language)
        if (!file.isFile) return null
        return runCatchingCancellable {
            check(store.hasPdfMagic(file))
            DataInputStream(AtomicFile(File("${file.path}.pages")).openRead().buffered()).use { input ->
                readPdfTranslationIndex(input, file.length(), store.uriFor(context, file).toString())
            }
        }.onFailure { Log.w("ArticleContentEngine", "pdf edition unavailable: ${it.javaClass.simpleName}") }.getOrNull()
    }

    internal suspend fun publish(
        link: String,
        original: PdfArticleSource,
        language: String,
        translations: List<List<String>>,
    ): PdfTranslation = PerfTrace.ioSection("PdfArticle.publish") {
        val store = ArticlePdfDocumentStore
        val file = store.fileFor(context, link)
        val target = edition(file, language)
        val tmp = File.createTempFile(PDF_EDITION_TMP_PREFIX, ".tmp", target.parentFile)
        try {
            val heights = mutableListOf<Int>()
            val expansions = mutableListOf<List<PdfPageExpansion>>()
            val pages = PdfTranslationRenderEngine.write(
                context, original.uri, original.content, translations, tmp,
                onPageReflow = { expansions.add(it.toList()) },
                onPageWritten = { _, height -> heights += height },
            )
            val skipped = original.content.pages.filter { it.regions.isEmpty() }.map { it.index + 1 }
            val result = PdfTranslation(
                store.uriFor(context, target).toString(), pages, skipped, original.content.pages.map { it.height }, heights,
                pageExpansions = expansions,
            )
            result.checkPageLayout()
            check(key(file) == original.key && store.hasPdfMagic(tmp))
            // 已取消的旧任务可能仍在排版；索引与文件必须出自同一次排版，并在同一把锁里成对替换。
            publishing.withLock {
                currentCoroutineContext().ensureActive()
                synchronized(store.editionFiles) {
                    val index = AtomicFile(File("${target.path}.pages"))
                    val stream = index.startWrite()
                    try {
                        val out = DataOutputStream(stream.buffered())
                        result.writeIndex(out, tmp.length())
                        out.flush()
                        index.finishWrite(stream)
                    } catch (e: Exception) {
                        index.failWrite(stream)
                        throw e
                    }
                    if (!tmp.renameTo(target)) {
                        index.delete()
                        error("rename failed")
                    }
                }
            }
            Log.i("ArticleContentEngine", "pdf layout published original=${result.sourceHeights.size} output=${pages.size} skipped=${skipped.size}")
            result
        } finally {
            tmp.delete()
        }
    }
}
