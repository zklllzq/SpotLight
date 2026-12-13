package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.article.pdf.PdfSourcePage
import com.xmankevin.lightspot.data.article.pdf.PdfTextRegion
import com.xmankevin.lightspot.data.article.pdf.PdfTextSource
import com.xmankevin.lightspot.data.article.pdf.appendPdfLine
import com.xmankevin.lightspot.data.article.pdf.isPdfBlockStart
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private data class Frame(val page: Int, val index: Int, val region: PdfTextRegion) {
    val text get() = region.text
    val box get() = region.bounds
}

private val marginNote = Regex(
    """^(?:[†‡*¹²³⁴]|\[?\d{1,3}[\].)]?\s|(?:page|note|source|注|来源)\b)""",
    RegexOption.IGNORE_CASE,
)
private val incompletePhrase = Regex("""\b(?:a|an|the|of|in|at|by|to|from|and|or|for|with|as|between|including)$""")
private const val Closing = "\"'”’」』】）》)]"

/** 同栏只跨紧邻行；换栏须回到右栏上方；换页须从页底到紧邻页的页首。 */
private fun continues(a: Frame, b: Frame, pages: List<PdfSourcePage>): Boolean {
    if (b.page - a.page !in 0..1 || a.text.isPdfBlockStart() || b.text.isPdfBlockStart()) return false
    val end = a.text.lastOrNull { it !in Closing && !it.isWhitespace() } ?: return false
    val first = b.text.firstOrNull() ?: return false
    if (end in ".!?。！？:：" || !a.text.any(Char::isLetter) || !b.text.any(Char::isLetter)) return false
    if ((!first.isLetter() || first.isUpperCase()) && end !in ",，、;；（(" &&
        !incompletePhrase.containsMatchIn(a.text.takeLast(16))) return false
    val left = a.box
    val right = b.box
    if (left.isEmpty || right.isEmpty) return left.isEmpty && right.isEmpty && a.page == b.page
    val p = pages[a.page]
    val q = pages[b.page]
    // 一框可能已包含多行，不能拿整框高度当成单行间距。
    val h = minOf(left.height(), right.height(), minOf(p.width, q.width) * .027f)
    if (h <= 0f) return false
    // 短单行字号突变多为标题或脚注；已聚成多行的正文框不按总高做字号比较。
    if (a.text.length < 40 && b.text.length < 40 && maxOf(left.height(), right.height()) < 2f * h &&
        left.height() / right.height() !in .78f..1.28f) return false
    if (a.page == b.page && right.top >= left.bottom - h * .12f) {
        return right.top - left.bottom <= h * .95f && (right.left - left.left) / h in -1.6f..0.65f
    }
    val minimum = if (end in '\u4e00'..'\u9fff') 4 else 8
    if (a.text.length < minimum && end !in "-\u00ad,，" && !incompletePhrase.containsMatchIn(a.text)) return false
    if (a.page == b.page) {
        return left.right <= p.width * .5f && right.left >= p.width * .5f &&
            left.bottom - right.top > h * 2 && left.width() >= p.width * .23f
    }
    return q.index == p.index + 1 && left.bottom >= p.height * .72f && right.top <= q.height * .28f &&
        left.width() >= p.width * .23f && right.left <= q.width * .28f
}

private fun Frame.marginKey(page: PdfSourcePage): String? {
    if (box.isEmpty || text.length > 96 || (box.bottom > page.height * .09f && box.top < page.height * .91f)) return null
    return text.filterNot(Char::isDigit).trim()
}

/**
 * 语义段挂在首框所在页，坐标和原页不变。页眉、脚注单独送译，不能阻断正文的跨页续句。
 * 同一个原框只属于一个段；模型返回的换行和 JSON 顺序均不用于推断框号。
 */
internal suspend fun translatePdfParagraphs(
    source: PdfTextSource,
    translate: suspend (List<List<String>>) -> List<List<String>>,
): List<List<String>> {
    val context = currentCoroutineContext()
    val pages = source.pages
    val frames = pages.mapIndexed { i, page ->
        context.ensureActive()
        page.regions.mapIndexed { j, region -> Frame(i, j, region) }
    }
    val repeated = frames.flatMap { page -> page.mapNotNull { it.marginKey(pages[it.page]) }.distinct() }
        .groupingBy { it }.eachCount()
    val groups = pages.map { mutableListOf<MutableList<Frame>>() }
    var previous: MutableList<Frame>? = null
    for (page in frames) {
        context.ensureActive()
        for (frame in page) {
            val margin = frame.marginKey(pages[frame.page])
            val separate = margin != null && (repeated.getValue(margin) > 1 || marginNote.containsMatchIn(frame.text))
            val last = previous
            if (!separate && last != null && continues(last.last(), frame, pages)) {
                last += frame
            } else {
                val group = mutableListOf(frame)
                groups[frame.page].add(group)
                if (!separate) previous = group
            }
        }
    }
    val paragraphs = groups.map { page ->
        page.map { group ->
            if (group.size == 1) group.first().text else buildString { group.forEach { appendPdfLine(it.text) } }
        }
    }
    context.ensureActive()
    val translated = translate(paragraphs)
    val result = frames.map { page -> MutableList(page.size) { "" } }
    val retry = mutableListOf<Frame>()
    groups.forEachIndexed { p, page ->
        context.ensureActive()
        page.forEachIndexed { i, group ->
            val text = translated[p][i]
            val parts = when {
                group.size == 1 -> listOf(text)
                text.trim() == paragraphs[p][i].trim() -> group.map { it.text }
                else -> distribute(text, group)
            }
            if (parts == null) retry.addAll(group)
            else group.forEachIndexed { j, frame -> result[frame.page][frame.index] = parts[j] }
        }
    }
    // 极短译文（如多个框缩成一个词）无法安全切开。只复译这组原框，整组替换，不叠加两份。
    if (retry.isNotEmpty()) {
        context.ensureActive()
        val replacements = translate(listOf(retry.map { it.text })).single()
        retry.forEachIndexed { i, frame -> result[frame.page][frame.index] = replacements[i] }
    }
    context.ensureActive()
    return result
}

/** 分片、回填共用句读；小数点、缩写内部的句点和千分位逗号不是分界。 */
internal fun pdfBreakRank(text: String, end: Int): Int {
    var i = end - 1
    val next = text.getOrNull(end)
    if (next != null && next in Closing) return 0
    while (i >= 0 && text[i] in Closing) i--
    if (i < 0) return 0
    val c = text[i]
    return when {
        c in "。！？!?\n" || (c == '.' && (next == null || next.isWhitespace())) -> 3
        c in "，；：、;:" || c == ',' && next?.isDigit() != true -> 2
        c.isWhitespace() -> 1
        else -> 0
    }
}

/**
 * 按原框的累计文字量找邻近句读，其次词界，最后才在无空格文字间切。只切相邻的半开区间，
 * 每个剩余框预留一个有效词或字，不把代理对、组合字、标点单独分给下一框。
 */
private fun distribute(text: String, group: List<Frame>): List<String>? {
    val words = BreakIterator.getLineInstance(Locale.ROOT).apply { setText(text) }
    val cuts = mutableListOf<Int>()
    var start = words.first()
    var end = words.next()
    while (end != BreakIterator.DONE) {
        if ((start until end).any { text[it].isLetterOrDigit() }) cuts += start
        start = end
        end = words.next()
    }
    if (cuts.size < group.size) return null
    val total = group.sumOf { it.text.length.toLong() }
    var weight = 0L
    var last = 0
    var previous = 0
    return group.mapIndexed { index, frame ->
        weight += frame.text.length
        val limit = cuts.size - (group.lastIndex - index)
        val boundary = if (index == group.lastIndex) text.length else {
            val target = (weight.toDouble() * text.length / total).roundToInt()
            val nearest = cuts.binarySearch(target).let { if (it >= 0) it else -it - 1 }.coerceIn(last + 1, limit)
            val radius = ((target - previous) / 4).coerceIn(3, 48)
            // radius 是字符距离；换算成落在目标前后 radius 个字符内的切点序号，最近的两个切点总在候选里。
            fun cutAt(position: Int) = cuts.binarySearch(position).let { if (it >= 0) it else -it - 1 }
            val low = minOf(nearest - 1, cutAt(target - radius)).coerceIn(last + 1, limit)
            val high = maxOf(nearest, cutAt(target + radius + 1) - 1).coerceIn(low, limit)
            last = (low..high).minBy { j ->
                var at = cuts[j]
                while (at > previous && text[at - 1].isWhitespace()) at--
                val rank = pdfBreakRank(text, at)
                abs(cuts[j] - target) - when (rank) {
                    3 -> radius.toFloat()
                    2 -> radius * .8f
                    else -> 0f
                }
            }
            cuts[last]
        }
        text.substring(previous, boundary).also { previous = boundary }
    }
}
