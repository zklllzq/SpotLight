package com.xmankevin.lightspot.data.article.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.xmankevin.lightspot.data.article.PdfPageExpansion
import com.xmankevin.lightspot.util.perf.PerfTrace
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal object PdfTranslationRenderEngine {
    /** [onPageWritten] 逐页报告 MediaBox 点尺寸；文件、尺寸及零起源页映射只在正常返回后发布。 */
    suspend fun write(
        context: Context,
        sourceUri: Uri,
        source: PdfTextSource,
        translations: List<List<String>>,
        output: File,
        onPageReflow: (List<PdfPageExpansion>) -> Unit = {},
        onPageWritten: (width: Int, height: Int) -> Unit = { _, _ -> },
    ): List<Int> = PerfTrace.asyncSection("PdfTranslationRender.write") {
        currentCoroutineContext().ensureActive()
        require(source.pages.isNotEmpty() && translations.size == source.pages.size)
        source.pages.forEachIndexed { index, page ->
            require(page.index == index && page.regions.size == translations[index].size)
            require(page.width > 0 && page.height in 1..Int.MAX_VALUE - FOOTER_POINTS)
        }
        return checkNotNull(context.contentResolver.openFileDescriptor(sourceUri, "r")).use { fd ->
            PdfRenderer(fd).use { renderer ->
                require(renderer.pageCount == source.pages.size)
                output.outputStream().buffered().use { stream ->
                    val document = PdfRasterPageStore(stream, onPageWritten)
                    for (page in source.pages) {
                        appendPage(document, page, translations[page.index], onPageReflow) { bitmap, destination ->
                            renderer.openPage(page.index).use { original ->
                                val transform = Matrix().apply {
                                    setScale(
                                        destination.width().toFloat() / original.width,
                                        destination.height().toFloat() / original.height,
                                    )
                                }
                                original.render(bitmap, destination, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    document.finish()
                }
            }
        }
    }

    internal suspend fun appendPage(
        document: PdfRasterPageStore,
        page: PdfSourcePage,
        translations: List<String>,
        onPageReflow: (List<PdfPageExpansion>) -> Unit = {},
        render: (Bitmap, Rect) -> Unit,
    ) {
        // 仅为复杂版面对照预留底图空间。正文扩展在输出时逐带合成，不受此预留高度限制。
        val reserve = if (page.regions.isEmpty()) FOOTER_POINTS else {
            (page.height * .6).toInt().coerceIn(FOOTER_POINTS, minOf(1440, Int.MAX_VALUE - page.height))
        }
        val capacity = page.height + reserve
        var overflow = emptyList<PdfRetainedBlock>()
        withPageBitmap(page.width, capacity) { bitmap ->
            val scale = bitmap.height.toDouble() / capacity
            val bodyHeight = (page.height * scale)
                .roundToInt().coerceIn(1, bitmap.height - 1)
            render(bitmap, Rect(0, 0, bitmap.width, bodyHeight))
            currentCoroutineContext().ensureActive()
            val layout = PdfTranslationLayoutEngine(bitmap, bodyHeight, page)
            // 页脚与补译区接在原页下方，用同一张纸色，避免米色或灰底页下方出现白色色带。
            val paper = layout.flow.paper
            if (paper != Color.WHITE) {
                Canvas(bitmap).drawRect(
                    0f, bodyHeight.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat(),
                    Paint().apply { color = paper },
                )
            }
            val retained = layout.replace(translations)
            onPageReflow(layout.flow.expansions)
            Log.i("ArticleContentEngine", "pdf reflow page=${page.index + 1} regions=${page.regions.size} " +
                "extraPx=${layout.flow.extraPixels} retained=${retained.size} reasons=${layout.diagnostics}")
            if (retained.isEmpty() && page.regions.isNotEmpty()) {
                layout.flow.append(document, page, page.height, bodyHeight)
                return@withPageBitmap
            }
            layout.drawMarkers(retained)
            val notes = retained.filter { it.needsNote }
            val footerEnd = (bodyHeight + (FOOTER_POINTS * scale).roundToInt().coerceAtLeast(1))
                .coerceAtMost(bitmap.height)
            val end = if (notes.isNotEmpty()) {
                drawSupplementIfFits(bitmap, scale.toFloat(), footerEnd, notes)
            } else null
            if (end == null) overflow = notes
            val missing = retained.count { it.translation == null }
            val footer = buildList {
                when (missing) {
                    page.regions.size -> add("未译 · 保留原页")
                    0 -> Unit
                    else -> add("$missing 段未译")
                }
                if (notes.isNotEmpty()) {
                    val kind = if (notes.any { it.translation != null }) "补译" else "未译段落"
                    add(if (end == null) "${kind}见下页" else "下方为$kind")
                }
            }.joinToString(" · ")
            drawLabel(bitmap, bodyHeight, footerEnd, "原第 ${page.index + 1} 页 · $footer")
            val height = if (end == null) page.height + FOOTER_POINTS else ceil(end / scale).toInt()
            layout.flow.append(document, page, height, end ?: footerEnd)
        }
        if (overflow.isNotEmpty()) appendContinuations(document, page, overflow)
    }

    /** 先量后画，容不下整组就整体换页，不在正文下面留下半段。 */
    private suspend fun drawSupplementIfFits(
        bitmap: Bitmap,
        scale: Float,
        top: Int,
        notes: List<PdfRetainedBlock>,
    ): Int? {
        // 即使票据或海报缩放到极端比例，仍须能清晰排出编号及至少一行字。
        val margin = minOf((16 * scale).roundToInt(), bitmap.width / 10)
        val textWidth = bitmap.width - 2 * margin
        if (NOTE_POINTS * scale < 8f || textWidth < 6 * NOTE_POINTS * scale) return null
        val gap = (5 * scale).roundToInt()
        var y = top
        val paragraphs = notes.map { note ->
            currentCoroutineContext().ensureActive()
            val text = pdfTextLayout(note.note(), NOTE_POINTS * scale, textWidth)
            if (text.fittingEnd(0, bitmap.height - y - margin) != text.lineCount) return null
            y += text.height + gap
            text
        }
        val canvas = Canvas(bitmap)
        y = top
        for (text in paragraphs) {
            text.drawLines(canvas, margin, y, 0, text.lineCount)
            y += text.height + gap
        }
        return y - gap + margin
    }

    private suspend fun appendContinuations(
        document: PdfRasterPageStore,
        page: PdfSourcePage,
        overflow: List<PdfRetainedBlock>,
    ) {
        // 极窄的票据和超长卷页也要有足够的续页正文区。
        val width = page.width.coerceIn(240, 1440)
        val height = page.height.coerceIn(240, 1440)
        withPageBitmap(width, height) { bitmap ->
            val scale = bitmap.width.toFloat() / width
            val margin = (16 * scale).roundToInt()
            val gap = (5 * scale).roundToInt()
            val top = margin * 2 + gap
            val canvas = Canvas(bitmap)
            var number = 1
            var y = top
            var continued = ""
            suspend fun flush() {
                currentCoroutineContext().ensureActive()
                drawLabel(bitmap, margin, margin * 2, "原第 ${page.index + 1} 页 · 对照续页 ${number++}$continued")
                val bottom = y - gap + margin
                val used = ceil(height * (bottom.toDouble() / bitmap.height)).toInt()
                document.append(bitmap, page.index, width, used, bottom)
                bitmap.eraseColor(Color.WHITE)
                y = top
                continued = ""
            }
            for (note in overflow) {
                currentCoroutineContext().ensureActive()
                val text = pdfTextLayout(note.note(), NOTE_POINTS * scale, bitmap.width - 2 * margin)
                // 一页能放下的段落不拆；只有单段超过整页才按完整行分页，避免孤行。
                if (y > top && text.height > bitmap.height - y - margin) flush()
                var line = 0
                while (line < text.lineCount) {
                    var end = text.fittingEnd(line, bitmap.height - y - margin)
                    check(end > line) { "PDF continuation cannot fit a complete line" }
                    if (end == text.lineCount - 1 && end - line >= 3) end--
                    text.drawLines(canvas, margin, y, line, end)
                    y += text.getLineBottom(end - 1) - text.getLineTop(line) + gap
                    line = end
                    if (line < text.lineCount) {
                        flush()
                        continued = " · ${note.label} 续"
                    }
                }
            }
            if (y > top) flush()
        }
    }

    private fun drawLabel(bitmap: Bitmap, top: Int, bottom: Int, label: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = (bottom - top) * 0.55f
            textAlign = Paint.Align.CENTER
            textSize *= (bitmap.width * 0.95f / measureText(label)).coerceAtMost(1f)
        }
        val baseline = (top + bottom - paint.ascent() - paint.descent()) / 2f
        Canvas(bitmap).apply {
            clipRect(0, top, bitmap.width, bottom)
            drawText(label, bitmap.width / 2f, baseline, paint)
        }
    }

    private suspend fun PdfRasterPageStore.append(
        bitmap: Bitmap,
        sourcePage: Int,
        width: Int,
        height: Int,
        pixelHeight: Int,
    ) = appendPage(sourcePage, width, height, bitmap.width, pixelHeight) { y, row ->
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
    }

    /** 常规页 216 dpi，大页按像素预算等比缩放。任何时候只有一张最多约 16 MiB 的 ARGB 底图。 */
    private suspend inline fun withPageBitmap(width: Int, height: Int, draw: (Bitmap) -> Unit) {
        currentCoroutineContext().ensureActive()
        val scale = minOf(3.0, 4096.0 / maxOf(width, height), sqrt(4_194_304.0 / width / height))
        val bitmap = Bitmap.createBitmap(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(2),
            Bitmap.Config.ARGB_8888,
        )
        try {
            bitmap.eraseColor(Color.WHITE)
            draw(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private const val FOOTER_POINTS = 18
    private const val NOTE_POINTS = 11f
}
