package com.xmankevin.lightspot.data.article.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.StaticLayout
import com.xmankevin.lightspot.data.article.PdfPageExpansion
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.ceil

/** 已验证可清底，但原框放不下的完整段落。这里的坐标与字体全部是最终栅格像素。 */
internal data class PdfFlowParagraph(
    val index: Int,
    val box: Rect,
    val layout: StaticLayout,
    val paper: Int,
) {
    val extra get() = layout.height - box.height()
}

private data class PdfFlowSlice(val source: Rect, val top: Int)

/** 纸面噪点容差：再放宽会把浅灰底纹当成空白切开。 */
private const val PAPER_NOISE = 16

private fun nearColor(a: Int, b: Int) =
    kotlin.math.abs(Color.red(a) - Color.red(b)) <= PAPER_NOISE &&
        kotlin.math.abs(Color.green(a) - Color.green(b)) <= PAPER_NOISE &&
        kotlin.math.abs(Color.blue(a) - Color.blue(b)) <= PAPER_NOISE
private data class PdfFlowText(val paragraph: PdfFlowParagraph, val top: Int)

/**
 * 仅沿空白行、栏沟分割原图。上下一段接一段；左右栏各自排，跨栏部分从较高一栏的末尾接起。
 * 原图中未识别的图表、图片、页眉页脚也参与占位，不依赖 OCR 能否识别这些内容。
 */
internal class PdfPageReflowEngine(
    private val bitmap: Bitmap,
    private val bodyHeight: Int,
    private val pageHeight: Int,
    private val boxes: List<Rect>,
) {
    private val slices = mutableListOf<PdfFlowSlice>()
    private val text = mutableListOf<PdfFlowText>()
    private val row = IntArray(bitmap.width)
    private val pixelsPerPoint = bodyHeight.toDouble() / pageHeight
    /**
     * 只有原页四角同为浅色纸面时才允许非纯白的栏沟；插入区、标号区、页脚都沿用这张纸的颜色。
     * 扫描件和有损压缩的纸面带细小噪点，四角取平均，判断空白时按同一容差。
     */
    val paper by lazy {
        val corners = listOf(
            bitmap.getPixel(0, 0), bitmap.getPixel(bitmap.width - 1, 0),
            bitmap.getPixel(0, bodyHeight - 1), bitmap.getPixel(bitmap.width - 1, bodyHeight - 1),
        )
        if (corners.all { minOf(Color.red(it), Color.green(it), Color.blue(it)) >= 220 && nearColor(it, corners[0]) }) {
            Color.rgb(
                corners.sumOf { Color.red(it) } / 4, corners.sumOf { Color.green(it) } / 4, corners.sumOf { Color.blue(it) } / 4,
            )
        } else Color.WHITE
    }

    fun isPaper(rgb: Int) = nearColor(rgb, paper)

    // 译页总高（含页脚与补译预留）不超过 PDF 常用的 14400pt 上限。
    private var available = minOf(
        (14_400 * pixelsPerPoint).toInt() - bitmap.height,
        16_777_216 / bitmap.width - bitmap.height,
    ).coerceAtLeast(0)
    var expansions: List<PdfPageExpansion> = emptyList()
        private set
    var extraPixels = 0
        private set

    private data class Growth(val pixels: Int = 0, val segments: List<PdfPageExpansion> = emptyList())

    fun keepsMarkerWithSource(box: Rect, marker: Rect): Boolean {
        if (extraPixels == 0) return true
        val source = slices.firstOrNull { it.source.contains(box) } ?: return false
        return slices.any { it.source.contains(marker) && it.top - it.source.top == source.top - source.source.top }
    }

    suspend fun arrange(paragraphs: List<PdfFlowParagraph>): Set<Int> {
        if (paragraphs.isEmpty()) return emptySet()
        val growth = PerfTrace.asyncSection("PdfReflow.arrange") { place(Rect(0, 0, bitmap.width, bodyHeight), paragraphs, 0, 0) }
        extraPixels = growth.pixels
        expansions = growth.segments
        if (bodyHeight < bitmap.height) {
            slices += PdfFlowSlice(Rect(0, bodyHeight, bitmap.width, bitmap.height), bodyHeight + extraPixels)
        }
        return text.mapTo(mutableSetOf()) { it.paragraph.index }
    }

    private suspend fun place(area: Rect, jobs: List<PdfFlowParagraph>, shift: Int, depth: Int): Growth {
        currentCoroutineContext().ensureActive()
        fun keep(): Growth {
            slices += PdfFlowSlice(area, area.top + shift)
            return Growth()
        }
        if (jobs.isEmpty() || depth >= 8 || available == 0) return keep()
        val (rows, columns) = occupied(area)
        // 段框自身的最后一行以外没有其它笔画时，即便下一行紧贴图片也能在这里插入。
        val cuts = sortedSetOf<Int>()
        for (y in area.top until area.bottom) {
            if (!rows[y - area.top] && y > area.top && rows[y - area.top - 1]) cuts += y
        }
        for (job in jobs) {
            val y = job.box.bottom
            if (y < area.bottom && clearBeside(area, job.box)) cuts += y
        }
        if (cuts.isNotEmpty()) {
            var start = area.top
            var added = 0
            val segments = mutableListOf<PdfPageExpansion>()
            for (end in cuts + area.bottom) {
                val band = Rect(area.left, start, area.right, end)
                val growth = place(band, jobs.filter { it.box.top in start until end }, shift + added, depth + 1)
                added += growth.pixels
                segments += growth.segments
                start = end
            }
            return Growth(added, segments)
        }
        if (jobs.size == 1 && jobs.single().box.bottom == area.bottom) {
            val job = jobs.single()
            if (job.extra !in 1..available) return keep()
            available -= job.extra
            slices += PdfFlowSlice(area, area.top + shift)
            text += PdfFlowText(job, job.box.top + shift)
            fun points(pixels: Int) = (pixels / pixelsPerPoint).toFloat()
            val expansion = PdfPageExpansion(points(job.box.top), points(job.box.bottom), points(job.extra))
            return Growth(job.extra, listOf(expansion))
        }
        // 找最宽的真正空栏沟，避免把图例、单词间空格当成分栏。
        var gap = 0
        var widest = 0
        var split = 0
        val first = columns.indexOfFirst { it }
        for (x in first + 1 until columns.size) {
            if (!columns[x]) {
                gap++
            } else {
                if (gap > widest) {
                    widest = gap
                    split = area.left + x - gap / 2
                }
                gap = 0
            }
        }
        if (widest < ceil(4 * pixelsPerPoint).toInt().coerceAtLeast(2)) return keep()
        val (left, right) = jobs.partition { it.box.right <= split }
        val budget = available
        val a = place(Rect(area.left, area.top, split, area.bottom), left, shift, depth + 1)
        available = budget
        val b = place(Rect(split, area.top, area.right, area.bottom), right, shift, depth + 1)
        available = budget - maxOf(a.pixels, b.pixels)
        // 滑块和阅读线只有一个纵坐标；较高栏决定共同的下一段起点。
        return if (a.pixels >= b.pixels) a else b
    }

    private suspend fun occupied(area: Rect): Pair<BooleanArray, BooleanArray> {
        val rows = BooleanArray(area.height())
        val columns = BooleanArray(area.width())
        for (box in boxes) {
            if (!Rect.intersects(box, area)) continue
            rows.fill(true, maxOf(0, box.top - area.top), minOf(rows.size, box.bottom - area.top))
            columns.fill(true, maxOf(0, box.left - area.left), minOf(columns.size, box.right - area.left))
        }
        val context = currentCoroutineContext()
        for (y in rows.indices) {
            if (y % 32 == 0) context.ensureActive()
            bitmap.getPixels(row, 0, columns.size, area.left, y + area.top, columns.size, 1)
            for (x in columns.indices) {
                if (!isPaper(row[x])) {
                    rows[y] = true
                    columns[x] = true
                }
            }
        }
        return rows to columns
    }

    private fun clearBeside(area: Rect, box: Rect): Boolean {
        val y = box.bottom - 1
        if (boxes.any { it != box && it.top <= y && it.bottom > y && Rect.intersects(it, area) }) return false
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        return (area.left until box.left).all { isPaper(row[it]) } &&
            (box.right until area.right).all { isPaper(row[it]) }
    }

    /** 按带输出：不为加长页分配第二张整页位图。每次只保留最多 128 行，完成或取消均释放。 */
    suspend fun append(document: PdfRasterPageStore, page: PdfSourcePage, points: Int, pixels: Int) {
        val height = points + ceil(expansions.sumOf { it.extra.toDouble() }.toFloat()).toInt()
        val outputRows = pixels + extraPixels
        if (extraPixels == 0) {
            document.appendPage(page.index, page.width, height, bitmap.width, pixels) { y, buffer ->
                bitmap.getPixels(buffer, 0, bitmap.width, 0, y, bitmap.width, 1)
            }
            return
        }
        val strip = Bitmap.createBitmap(bitmap.width, minOf(128, outputRows), Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(strip)
            val paint = Paint()
            val dest = Rect()
            document.appendPage(page.index, page.width, height, bitmap.width, outputRows) { y, buffer ->
                if (y % strip.height == 0) {
                    strip.eraseColor(paper)
                    val end = y + strip.height
                    for ((source, top) in slices) {
                        if (top >= end || top + source.height() <= y) continue
                        dest.set(source)
                        dest.offsetTo(source.left, top - y)
                        canvas.drawBitmap(bitmap, source, dest, null)
                    }
                    for ((paragraph, top) in text) {
                        if (top >= end || top + paragraph.layout.height <= y) continue
                        val left = paragraph.box.left
                        paint.color = paragraph.paper
                        dest.set(left, top - y, paragraph.box.right, top - y + paragraph.layout.height)
                        canvas.drawRect(dest, paint)
                        paragraph.layout.drawLines(canvas, left, top - y, 0, paragraph.layout.lineCount)
                    }
                }
                strip.getPixels(buffer, 0, strip.width, 0, y % strip.height, strip.width, 1)
            }
        } finally {
            strip.recycle()
        }
    }
}
