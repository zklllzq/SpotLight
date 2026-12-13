package com.xmankevin.lightspot.data.article.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.StaticLayout
import android.text.TextPaint
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 源页和续页都以最终输出像素量字。只在完整行边界拆分，不按字符数截断译文。 */
internal fun pdfTextLayout(text: String, size: Float, width: Int): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.BLACK
        textSize = size
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setIncludePad(false)
        .setUseLineSpacingFromFallbacks(true)
        .build()
}

internal fun StaticLayout.fittingEnd(start: Int, available: Int): Int {
    val bottom = getLineTop(start) + available
    var end = start
    while (end < lineCount && getLineBottom(end) <= bottom && getLineMax(end) <= width) end++
    return end
}

internal fun StaticLayout.drawLines(canvas: Canvas, left: Int, top: Int, start: Int, end: Int) {
    val y = getLineTop(start)
    val save = canvas.save()
    try {
        canvas.translate(left.toFloat(), (top - y).toFloat())
        canvas.clipRect(0, y, width, getLineBottom(end - 1))
        draw(canvas)
    } finally {
        canvas.restoreToCount(save)
    }
}

/** 编号始终取原页阅读序；原文旁没有安全空白时，改在对照区引用原文，不猜位置。 */
internal data class PdfRetainedBlock(
    val number: Int,
    val original: String,
    val translation: String?,
    val marker: Rect?,
) {
    val label: String get() = pdfBlockLabel(number, translation)
    val needsNote: Boolean get() = marker == null || translation != null

    fun note(): String = buildString {
        append("〔$label〕")
        if (marker == null) {
            val end = original.offsetByCodePoints(0, minOf(18, original.codePointCount(0, original.length)))
            append("原文「").append(original.substring(0, end).replace('\n', ' '))
            if (end < original.length) append('…')
            append("」")
            if (translation != null) append(" → ")
        }
        if (translation != null) append(translation)
    }
}

private fun pdfBlockLabel(number: Int, translation: String?) =
    if (translation == null) "未译 $number" else "补译 $number"

internal class PdfTranslationLayoutEngine(
    private val bitmap: Bitmap,
    private val bodyHeight: Int,
    private val page: PdfSourcePage,
) {
    private val sx = bitmap.width.toFloat() / page.width
    private val sy = bodyHeight.toFloat() / page.height
    private val scale = minOf(sx, sy)
    private val canvas = Canvas(bitmap)
    private val row = IntArray(bitmap.width)
    private val columns = IntArray(bitmap.width)
    private val paint = Paint()
    private val boxes = page.regions.map { pixelBox(it.bounds) }
    val flow = PdfPageReflowEngine(bitmap, bodyHeight, page.height, boxes.filterNotNull())
    private val refusals = mutableMapOf<String, Int>()
    val diagnostics get() = refusals.toMap()

    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 8f * scale
        isFakeBoldText = true
    }

    /** 先量完整段落，再统一求行带与栏沟。只有无法安全重排的区域才需要原文对照。 */
    suspend fun replace(translations: List<String>): List<PdfRetainedBlock> = PerfTrace.asyncSection("PdfLayout.replace") {
        require(translations.size == page.regions.size)
        val overflow = mutableListOf<PdfFlowParagraph>()
        val pending = mutableMapOf<Int, Pair<String?, String>>()
        val context = currentCoroutineContext()
        val estimates = boxes.mapIndexed { i, rect ->
            context.ensureActive()
            rect?.let { estimateFont(page.regions[i].text, it) }
        }
        val bodySizes = estimates.filterNotNull().filter { it <= 14f * scale }.sorted()
        val bodySize = bodySizes.getOrNull(bodySizes.size / 2) ?: 10f * scale
        for ((index, region) in page.regions.withIndex()) {
            context.ensureActive()
            val translated = translations[index].trim().takeUnless { it.isEmpty() || it == region.text.trim() }
            val rect = boxes[index]
            val estimate = estimates[index] ?: bodySize
            val preferred = if (estimate / bodySize in .8f..1.2f) bodySize else estimate
            val reason = when {
                translated == null -> "unchanged"
                rect == null -> "bounds"
                else -> replaceRegion(index, rect, translated, preferred, overflow)
            }
            if (reason != null) pending[index] = translated to reason
        }
        val expanded = flow.arrange(overflow)
        val retained = mutableListOf<PdfRetainedBlock>()
        for ((index, entry) in pending) {
            if (index in expanded) continue
            val (translated, reason) = entry
            refusals[reason] = (refusals[reason] ?: 0) + 1
            val region = page.regions[index]
            val label = pdfBlockLabel(index + 1, translated)
            val marker = boxes[index]?.let { markerSlot(it, label, retained) }
            retained += PdfRetainedBlock(index + 1, region.text.trim(), translated, marker)
        }
        return retained
    }

    private fun pixelBox(box: RectF): Rect? {
        if (box.isEmpty || !(box.left >= 0 && box.top >= 0 && box.right <= page.width && box.bottom <= page.height)) {
            return null
        }
        val rect = Rect(
            ceil(box.left * sx).toInt(), ceil(box.top * sy).toInt(),
            floor(box.right * sx).toInt(), floor(box.bottom * sy).toInt(),
        )
        return rect.takeIf { it.width() >= 7 && it.height() >= 7 && it.right <= bitmap.width && it.bottom <= bodyHeight }
    }

    private suspend fun replaceRegion(
        index: Int, rect: Rect, translated: String, preferred: Float, overflow: MutableList<PdfFlowParagraph>,
    ): String? {
        val region = page.regions[index]
        if (page.regions.indices.any { it != index && RectF.intersects(region.bounds, page.regions[it].bounds) }) return "overlap"
        if (region.text.any { it in "∫∬∑∏√≠≈≤≥∂∇∞∝±=" }) return "formula"
        val background = paperColor(rect, region.ocr) ?: return "artwork"
        val normal = pdfTextLayout(translated, preferred, rect.width())
        val layout = if (normal.fittingEnd(0, rect.height()) == normal.lineCount) normal else {
            val smaller = maxOf(preferred * .88f, 7f * scale)
            val compact = if (smaller < preferred) pdfTextLayout(translated, smaller, rect.width()) else normal
            if (compact.fittingEnd(0, rect.height()) == compact.lineCount) compact else {
                // 一行也不能被横向裁掉。增高时恢复正文常用字号，而不是继续压小。
                val full = if (normal.fittingEnd(0, normal.height) == normal.lineCount) normal else compact
                if (full.fittingEnd(0, full.height) != full.lineCount) return "width"
                overflow += PdfFlowParagraph(index, rect, full, background)
                return "noSafeFlow"
            }
        }
        paint.color = background
        canvas.drawRect(rect, paint)
        val top = if (layout.lineCount == 1) rect.top + (rect.height() - layout.height) / 2 else rect.top
        layout.drawLines(canvas, rect.left, top, 0, layout.lineCount)
        return null
    }

    /** 标号只能画在相邻、无文字框、无图像像素的空白。标号也要相互避让。 */
    private fun markerSlot(rect: Rect, label: String, retained: List<PdfRetainedBlock>): Rect? {
        if (markerPaint.textSize < 5f) return null
        val gap = ceil(1.5f * scale).toInt()
        val w = ceil(markerPaint.measureText(label)).toInt() + 2 * gap
        val h = ceil(markerPaint.descent() - markerPaint.ascent()).toInt() + 2 * gap
        val top = rect.top.coerceAtMost(bodyHeight - h)
        val left = rect.left.coerceAtMost(bitmap.width - w)
        val candidates = listOf(
            Rect(rect.left - gap - w, top, rect.left - gap, top + h),
            Rect(rect.right + gap, top, rect.right + gap + w, top + h),
            Rect(left, rect.top - gap - h, left + w, rect.top - gap),
            Rect(left, rect.bottom + gap, left + w, rect.bottom + gap + h),
        )
        return candidates.firstOrNull { slot ->
            if (slot.left < 0 || slot.top < 0 || slot.right > bitmap.width || slot.bottom > bodyHeight) return@firstOrNull false
            if (!flow.keepsMarkerWithSource(rect, slot)) return@firstOrNull false
            val box = RectF(slot.left / sx, slot.top / sy, slot.right / sx, slot.bottom / sy)
            if (page.regions.any { RectF.intersects(it.bounds, box) } ||
                retained.any { it.marker?.intersects(slot.left, slot.top, slot.right, slot.bottom) == true }
            ) return@firstOrNull false
            (slot.top until slot.bottom).all { y ->
                bitmap.getPixels(row, 0, w, slot.left, y, w, 1)
                (0 until w).all { flow.isPaper(row[it]) }
            }
        }
    }

    fun drawMarkers(retained: List<PdfRetainedBlock>) {
        for (block in retained) {
            val slot = block.marker ?: continue
            markerPaint.color = if (block.translation == null) Color.rgb(143, 58, 12) else Color.rgb(17, 71, 135)
            val baseline = slot.exactCenterY() - (markerPaint.ascent() + markerPaint.descent()) / 2f
            val save = canvas.save()
            canvas.clipRect(slot)
            canvas.drawText(block.label, slot.left + 1.5f * scale, baseline, markerPaint)
            canvas.restoreToCount(save)
        }
    }

    /** 由原文实际字宽和段框估计行数；大标题不降成正文字号，密集段落保留可读下限。 */
    private fun estimateFont(original: String, rect: Rect): Float {
        paint.textSize = 32f
        val ems = maxOf(1f, paint.measureText(original) / paint.textSize)
        val lineHeight = rect.height().toFloat() / (original.count { it == '\n' } + 1)
        val fromArea = sqrt(rect.width().toFloat() * rect.height() / (ems * 1.2f))
        val points = (minOf(lineHeight * .82f, fromArea) / scale).coerceIn(7f, 36f)
        return (points * 2).roundToInt() * .5f * scale
    }

    /**
     * 框内须以浅色纸面为主；照片、彩色图表和穿过段框的连续表格线不做整块擦除。
     * 只检查实际要覆盖的像素，复用两条扫描线，避免为每个 OCR 框复制位图。
     */
    private suspend fun paperColor(rect: Rect, ocr: Boolean): Int? {
        val context = currentCoroutineContext()
        val width = rect.width()
        val height = rect.height()
        val area = width * height
        val horizontal = maxOf(16f * scale, minOf(width * 0.8f, 40f * scale))
        val vertical = maxOf(16f * scale, minOf(height * 0.9f, 40f * scale))
        columns.fill(0, 0, width)
        var paper = 0
        var red = 0
        var green = 0
        var blue = 0
        var saturated = 0
        var coloredRuns = 0
        var maxStroke = 0
        var channels = 0
        for (y in rect.top until rect.bottom) {
            if (y % 32 == 0) context.ensureActive()
            bitmap.getPixels(row, 0, width, rect.left, y, width, 1)
            var run = 0
            var stroke = 0
            for (x in 0 until width) {
                val rgb = row[x]
                val r = Color.red(rgb)
                val g = Color.green(rgb)
                val b = Color.blue(rgb)
                val min = minOf(r, g, b)
                val max = maxOf(r, g, b)
                if (max - min > 48) {
                    if (++saturated > area / 5) return null
                    channels = channels or when (max) { r -> 1; g -> 2; else -> 4 }
                    if (stroke++ == 0) coloredRuns++
                    maxStroke = maxOf(maxStroke, stroke)
                } else stroke = 0
                if (min >= 220) {
                    paper++
                    red += r
                    green += g
                    blue += b
                }
                if (min < 210) {
                    if (++run >= horizontal || ++columns[x] >= vertical) return null
                } else {
                    run = 0
                    columns[x] = 0
                }
            }
        }
        // 彩色超链接也是原生文字。仅放行单一主色、离散细笔画；扫描图、实心色块仍保留原貌。
        if (saturated > area / 100 && (ocr || Integer.bitCount(channels) != 1 ||
                maxStroke > 8f * scale || saturated > coloredRuns * 3.5f * scale)
        ) return null
        val required = if (ocr) 0.64f else 0.54f
        if (paper < required * area) return null
        return Color.rgb(red / paper, green / paper, blue / paper)
    }
}
