package com.xmankevin.lightspot.data.article.pdf

import android.graphics.RectF
import kotlin.math.abs

/** 只在原始行数不匹配时合并同一基线相邻的字形框，不跨栏猜测。 */
internal fun pdfLineBoxes(bounds: List<RectF>, count: Int, width: Int, height: Int): List<RectF> {
    val boxes = bounds.mapNotNull {
        if (!it.left.isFinite() || !it.top.isFinite() || !it.right.isFinite() || !it.bottom.isFinite()) {
            return@mapNotNull null
        }
        RectF(it).takeIf { box ->
            !box.isEmpty && box.intersect(0f, 0f, width.toFloat(), height.toFloat())
        }
    }
    if (boxes.size <= count) return boxes
    val rows = mutableListOf<RectF>()
    for (box in boxes) {
        val last = rows.lastOrNull()
        if (last != null && abs(last.centerY() - box.centerY()) < minOf(last.height(), box.height()) * .45f &&
            maxOf(last.left - box.right, box.left - last.right) <= last.height()
        ) {
            last.union(box)
        } else {
            rows += box
        }
    }
    return rows
}

/** 中文模型有些版本不报告置信度（返回 0）；此时仍须通过语种、版面和句子筛选。 */
internal fun pdfOcrLine(text: String, box: RectF, confidence: Float, angle: Float): PdfTextRegion? {
    if (!angle.isFinite() || abs(angle) > 8f || (confidence != 0f && confidence !in .65f..1f)) return null
    if (box.isEmpty || box.width() < 1.5f * box.height()) return null
    val trimmed = text.trim()
    if (trimmed.any { it.isLetter() && !it.isHan() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }) {
        return null
    }
    return PdfTextRegion(trimmed, RectF(box), true)
}

private fun Char.isHan() = Character.UnicodeScript.of(code) == Character.UnicodeScript.HAN

private val paragraphMarker = Regex(
    """^(?:[•▪●◆*†‡⁎¹²³⁴-]|\[\d{1,3}]|\d{1,3}(?:[)、]|\.\s|\s+\p{Lu})|(?:fig(?:ure)?\.?|table|chart|图|表)\s*\d|(?:note|source|注|来源)\s*[:：])""",
    RegexOption.IGNORE_CASE,
)

/** 绘制框合并和跨框翻译都不能吞掉独立标题、列表项、图注或脚注。 */
internal fun String.isPdfBlockStart(): Boolean {
    if (paragraphMarker.containsMatchIn(this)) return true
    if (length !in 2..72 || last() in "。！？.!?,，;；-\u00ad") return false
    val terms = split(' ').filter { it.isNotEmpty() }
    return terms.size in 1..7 && terms.all { it.first().isUpperCase() || it.first().isDigit() }
}

internal fun StringBuilder.appendPdfLine(line: String) {
    val previous = lastOrNull()
    val next = line.firstOrNull() ?: return
    if (previous != null) {
        when {
            previous == '\u00ad' || (previous == '-' && next.isLowerCase() &&
                getOrNull(length - 2)?.isLetter() == true) -> setLength(length - 1)
            !previous.isHan() && !next.isHan() && previous !in "（《【“‘(" && next !in "，。；：！？、）》】”’.,;:!?)" ->
                append(' ')
        }
    }
    append(line)
}

private val formula = Regex("""[∑∫√≈≠≤≥∏∞∂∇∝±=]|(?:^|\s)[A-Za-z0-9_()^]{1,3}\s*[+*/^]\s*[\w(]""")
private val words = Regex("""\p{L}+""")

private fun PdfTextRegion.isProse(): Boolean {
    if (bounds.width() < bounds.height() || text.any { it == '\uFFFD' } || formula.containsMatchIn(text)) return false
    val letters = text.count(Char::isLetter)
    if (letters < 2 || letters < text.count { !it.isWhitespace() } * .5f) return false
    return text.any { it.isHan() } || words.findAll(text).any { it.value.length >= 2 }
}

private fun RectF.coversSameLine(other: RectF): Boolean {
    val h = minOf(bottom, other.bottom) - maxOf(top, other.top)
    val w = minOf(right, other.right) - maxOf(left, other.left)
    return h > .4f * minOf(height(), other.height()) && w > .35f * minOf(width(), other.width())
}

/** 先原生后 OCR，按空间去重；同一句在其它位置出现仍保留。 */
internal fun pdfParagraphs(
    native: List<PdfTextRegion>,
    scanned: List<PdfTextRegion>,
    width: Int,
): List<PdfTextRegion> {
    val (unplaced, located) = native.filter { it.isProse() }.partition { it.bounds.isEmpty }
    val lines = located.distinctBy { it.bounds }.toMutableList()
    // 无坐标的文本层不能遮罩。仅当 OCR 全行一致时借用其位置，按出现次数配对。
    fun key(text: String) = text.filterNot(Char::isWhitespace).lowercase()
    val pending = unplaced.indices.groupBy { key(unplaced[it].text) }.mapValues { ArrayDeque(it.value) }
    val matched = BooleanArray(unplaced.size)
    for (line in scanned) {
        if (!line.isProse() || native.any { !it.bounds.isEmpty && it.bounds.coversSameLine(line.bounds) } ||
            lines.any { it.bounds.coversSameLine(line.bounds) }
        ) continue
        val index = if (pending.isEmpty()) null else pending[key(line.text)]?.removeFirstOrNull()
        if (index == null) lines += line else {
            matched[index] = true
            lines += unplaced[index].copy(bounds = line.bounds)
        }
    }
    val paragraphs = mutableListOf<PdfTextRegion>()
    val ordered = readingOrder(lines, width)
    var start = 0
    while (start < ordered.size) {
        val first = ordered[start]
        val box = RectF(first.bounds)
        val text = StringBuilder(first.text)
        var end = start + 1
        while (end < ordered.size) {
            val next = ordered[end]
            if (!ordered[end - 1].continuesWith(next)) break
            val combined = RectF(box).apply { union(next.bounds) }
            // 禁止把跨栏、绕图文字或上短下长的阶梯合成大片空白遮罩。
            if (combined.width() > box.width() * 1.25f || next.bounds.width() < box.width() * .65f) break
            text.appendPdfLine(next.text)
            box.set(combined)
            end++
        }
        // 图表刻度、短标签等孤立 OCR 片段不应被当成段落白底重绘。
        val shortTail = start > 0 && ordered[start - 1].continuesWith(first) &&
            ordered[start - 1].text.last() !in ".!?。！？" && text.last() in ".!?。！？"
        if (!first.ocr || shortTail || text.count { it.isHan() } >= 6 ||
            (text.count(Char::isLetter) >= 7 && words.findAll(text).take(3).count() >= 3) ||
            (end > start + 1 && text.count(Char::isLetter) >= 16)
        ) {
            paragraphs += PdfTextRegion(text.toString(), box, first.ocr)
        }
        start = end
    }
    unplaced.filterIndexedTo(paragraphs) { index, _ -> !matched[index] }
    return paragraphs
}

private fun PdfTextRegion.continuesWith(next: PdfTextRegion): Boolean {
    val a = bounds
    val b = next.bounds
    val h = a.height()
    if (text.last() in ".!?。！？" && (b.top - a.bottom > h * .4f || a.width() < b.width() * .88f)) return false
    return ocr == next.ocr && b.height() / h in 0.8f..1.22f &&
        (b.top - a.bottom) / h in -0.12f..0.75f && (b.left - a.left) / h in -1.4f..0.65f &&
        !text.isPdfBlockStart() && !next.text.isPdfBlockStart()
}

/** 跨栏标题、脚注把页面切成若干区；只有左右两列纵向重叠时才以列为先。 */
private fun readingOrder(lines: List<PdfTextRegion>, width: Int): List<PdfTextRegion> {
    val sorted = lines.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
    val center = width / 2f
    val left = mutableListOf<PdfTextRegion>()
    val right = mutableListOf<PdfTextRegion>()
    val result = mutableListOf<PdfTextRegion>()
    var start = 0
    fun flush(until: Int) {
        if (left.size >= 2 && right.size >= 2 &&
            left.last().bounds.bottom > right.first().bounds.top &&
            right.last().bounds.bottom > left.first().bounds.top
        ) {
            result += left
            result += right
        } else {
            result += sorted.subList(start, until)
        }
        left.clear()
        right.clear()
    }
    sorted.forEachIndexed { i, line ->
        when {
            line.bounds.right <= center -> left += line
            line.bounds.left >= center -> right += line
            else -> {
                flush(i)
                result += line
                start = i + 1
            }
        }
    }
    flush(sorted.size)
    return result
}
