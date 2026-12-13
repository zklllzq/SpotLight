package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.llm.CloudEmptyResponseException
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

internal data class CloudTranslationPiece(val id: Int, val text: String)

/** 只记录位置、大小和枚举原因；不把原文、译文或 JSON 异常带入日志。 */
internal data class CloudTranslationRejection(
    val firstId: Int,
    val count: Int,
    val depth: Int,
    val metric: String,
    val sourceLen: Int,
    val outputLen: Int,
)

private fun htmlBody(html: String): Element {
    val doc = Jsoup.parseBodyFragment(html)
    doc.outputSettings().prettyPrint(false)
    doc.select("script, style").remove()
    return doc.body()
}

private fun visibleNodes(body: Element): List<TextNode> = buildList {
    body.traverse { node, _ ->
        if (node is TextNode && !node.isBlank) add(node)
    }
}

internal fun cloudVisibleText(text: String, html: Boolean): String =
    if (html) HtmlLinkParser.bodyToParagraphPlain(htmlBody(text)) else text

/**
 * 纯文本按行、HTML 按可见文本节点分段，保留原来的空行、行内空格、标签和属性。
 * 序号只在一次翻译内有效，重组从不依赖模型返回顺序或模型生成的换行。
 */
internal object CloudTranslationEngine {
    // 在 4096 输出 token 内为中英膨胀、JSON 结构和低频字留余量；非 ASCII 计三份。
    const val MAX_WEIGHT = 3600
    const val MAX_ITEMS = 20
    private const val MAX_RECOVERY_DEPTH = 3
    /** 首轮同时在途的批次数；恢复重试始终逐个请求。 */
    private const val FIRST_ROUND_PARALLELISM = 2
    private val NonBlankLine = Regex("""[^\r\n]+""")
    private val Markup = Regex("""</?[A-Za-z][^>\n]*>""")

    private fun weight(c: Char): Int = if (c.code < 128) 1 else 3

    /** 优先句界、其次词界；无空格的超长串也要前进，且不能拆开代理对。 */
    private fun split(text: String, budget: Int): List<String> = buildList {
        var start = 0
        while (start < text.length) {
            var end = start
            var used = 0
            var sentence = -1
            var word = -1
            while (end < text.length && used + weight(text[end]) <= budget) {
                val c = text[end++]
                used += weight(c)
                if (used < budget / 2) continue
                if (c.isWhitespace()) word = end
                if (c in "。！？" || (c in ".!?" && text.getOrNull(end)?.isWhitespace() == true)) sentence = end
            }
            if (end < text.length) {
                end = when {
                    sentence > start -> sentence
                    word > start -> word
                    text[end - 1].isHighSurrogate() -> end - 1
                    else -> end
                }
            }
            add(text.substring(start, end))
            start = end
        }
    }

    private fun batches(pieces: List<CloudTranslationPiece>): List<List<CloudTranslationPiece>> = buildList {
        var start = 0
        var used = 0
        for ((i, piece) in pieces.withIndex()) {
            val size = piece.text.sumOf(::weight)
            if (i > start && (used + size > MAX_WEIGHT || i - start >= MAX_ITEMS)) {
                add(pieces.subList(start, i))
                start = i
                used = 0
            }
            used += size
        }
        if (start < pieces.size) add(pieces.subList(start, pieces.size))
    }

    private fun pieceProblem(source: String, dest: String, chinese: Boolean, html: Boolean): String? {
        if (dest.isBlank()) return "EMPTY_ITEM"
        if (dest.any { it == '\n' || it == '\r' } || Markup.containsMatchIn(dest)) return "UNEXPECTED_STRUCTURE"
        // 行内格式会把句子切成短词（如 I <em>...</em>）。孤字仍在重组后的真实段落复检。
        val metric = TranslationBodyHealth.paragraphMetric(source, dest)
        val inlineWord = html && metric == TranslationBodyHealth.UnhealthyMetric.SINGLE_CHAR &&
            source.length <= 8 && source.all(Char::isLetter)
        if (metric != null && !inlineWord) return metric.name
        if (TranslationChunkQuality.isTooShortForSource(source, dest)) return "DROPPED_CONTENT"
        if (chinese && (TranslationChunkQuality.isGrosslyOverlong(source, dest) ||
                TranslationChunkQuality.hasRunawayChineseExpansion(source, dest))) return "EXPANSION"
        return null
    }

    suspend fun translate(
        title: String,
        body: String,
        language: String,
        html: Boolean,
        linked: Boolean,
        reject: (CloudTranslationRejection) -> Unit,
        request: suspend (instruction: String, input: String) -> Result<String>,
    ): Result<OnDeviceTranslateOutcome> = runCatchingCancellable {
        val root = if (html) htmlBody(body) else null
        val nodes = root?.let(::visibleNodes)
        val pieces = mutableListOf<CloudTranslationPiece>()
        // 首轮两批并行，回写可能来自不同线程。
        val output = ConcurrentHashMap<Int, String>()
        val chinese = targetLanguageDisplayName(language) == "简体中文"
        val nextId = AtomicInteger(0)
        val rejectGuard = Any()
        fun report(rejection: CloudTranslationRejection) = synchronized(rejectGuard) { reject(rejection) }
        val recoveryLock = Mutex()

        // 每个槽保存原有的边界；只有包含文字的部分送模型，数字脚注和分隔符原样保留。
        fun plan(text: String): () -> String {
            val slots = mutableListOf<Pair<IntRange, Int>>()
            for (line in NonBlankLine.findAll(text)) {
                var offset = line.range.first
                for (part in split(line.value, MAX_WEIGHT)) {
                    if (part.any(Char::isLetter)) {
                        val start = offset + part.indexOfFirst { !it.isWhitespace() }
                        val end = offset + part.indexOfLast { !it.isWhitespace() }
                        val piece = CloudTranslationPiece(nextId.getAndIncrement(), part.trim())
                        slots += (start..end) to piece.id
                        pieces += piece
                    }
                    offset += part.length
                }
            }
            return {
                buildString {
                    var offset = 0
                    for ((range, id) in slots) {
                        append(text, offset, range.first)
                        append(output.getValue(id))
                        offset = range.last + 1
                    }
                    append(text, offset, text.length)
                }
            }
        }
        val translatedTitle = plan(title)
        val translated = nodes?.map { plan(it.wholeText) } ?: listOf(plan(body))

        suspend fun runBatch(batch: List<CloudTranslationPiece>, depth: Int) {
            currentCoroutineContext().ensureActive()
            val instruction = cloudTranslationInstruction(language, depth > 0)
            val input = cloudTranslationInput(batch)
            // 恢复重试逐个请求，不和别的批次的恢复同时打到云端。
            val raw = (if (depth == 0) request(instruction, input) else recoveryLock.withLock { request(instruction, input) })
                .getOrElse { error ->
                    // 引擎用失败表示空包；网络错误、取消和鉴权错误不可当作译文重试。
                    if (error is CloudEmptyResponseException) "" else throw error
                }
            currentCoroutineContext().ensureActive()
            val rows = decodeCloudTranslation(batch, raw)
            val failed = mutableListOf<CloudTranslationPiece>()
            for (piece in batch) {
                val value = rows?.get(piece.id)?.trim().orEmpty()
                val problem = when {
                    raw.isBlank() -> "EMPTY_RESPONSE"
                    rows == null -> "INVALID_BATCH"
                    piece.id !in rows -> "MISSING_ITEM"
                    else -> pieceProblem(piece.text, value, chinese, html)
                }
                val clean = if (problem == null) TranslationPostProcessor.polishCloudPiece(piece.text, value, chinese) else value
                val reason = if (clean == value) problem else pieceProblem(piece.text, clean, chinese, html)
                if (reason == null) {
                    output[piece.id] = clean
                } else {
                    failed += piece
                    if (rows != null || piece == batch.first()) {
                        report(
                            CloudTranslationRejection(
                                firstId = piece.id,
                                count = if (rows == null) batch.size else 1,
                                depth = depth,
                                metric = reason,
                                sourceLen = if (rows == null) batch.sumOf { it.text.length } else piece.text.length,
                                outputLen = if (rows == null) raw.length else value.length,
                            ),
                        )
                    }
                }
            }
            if (failed.isEmpty()) return
            check(depth < MAX_RECOVERY_DEPTH) { "翻译内容异常" }
            if (failed.size > 1) {
                for (smaller in failed.chunked((failed.size + 1) / 2)) runBatch(smaller, depth + 1)
            } else if (batch.size > 1) {
                runBatch(failed, depth + 1)
            } else {
                val piece = failed.single()
                val size = piece.text.sumOf(::weight)
                if (size < 240) {
                    // 极短片段只允许一次改指令的独立重译，不原样循环。
                    check(depth == 0) { "翻译内容异常" }
                    runBatch(failed, depth + 1)
                } else {
                    val parts = split(piece.text, (size + 1) / 2)
                    val children = parts.map { CloudTranslationPiece(nextId.getAndIncrement(), it.trim()) }
                    for (child in children) {
                        if (child.text.any(Char::isLetter)) runBatch(listOf(child), depth + 1)
                        else output[child.id] = child.text
                    }
                    val joined = buildString {
                        children.forEachIndexed { i, child ->
                            val part = parts[i]
                            append(part.takeWhile(Char::isWhitespace))
                            append(output.getValue(child.id))
                            if (child.text.isNotEmpty()) append(part.takeLastWhile(Char::isWhitespace))
                        }
                    }
                    val reason = pieceProblem(piece.text, joined, chinese, html)
                    if (reason != null) {
                        report(CloudTranslationRejection(piece.id, 1, depth, reason, piece.text.length, joined.length))
                        error("翻译内容异常")
                    }
                    output[piece.id] = joined
                }
            }
        }
        PerfTrace.asyncSection("CloudTranslation.translate") {
            // 跨协程抛出时异常可能被复制；调用方按原异常区分网络、鉴权与取消。
            val firstFailure = AtomicReference<Throwable?>(null)
            try {
                coroutineScope {
                    val slots = Semaphore(FIRST_ROUND_PARALLELISM)
                    batches(pieces).map { batch ->
                        async {
                            try {
                                slots.withPermit { runBatch(batch, 0) }
                            } catch (e: Throwable) {
                                firstFailure.compareAndSet(null, e)
                                throw e
                            }
                        }
                    }.awaitAll()
                }
            } catch (e: Throwable) {
                throw firstFailure.get() ?: e
            }
        }
        val result = if (root != null && nodes != null) {
            nodes.forEachIndexed { index, node -> node.text(translated[index]()) }
            root.html()
        } else translated.single()()
        val metric = TranslationBodyHealth.evaluateCloudBody(body, result, html, linked)
        if (metric != null) {
            reject(CloudTranslationRejection(0, pieces.size, 0, metric.name, body.length, result.length))
            error("翻译内容异常")
        }
        OnDeviceTranslateOutcome(translatedTitle(), result, partialSuccess = false, isHtml = html, bodyHealthChecked = true)
    }
}
