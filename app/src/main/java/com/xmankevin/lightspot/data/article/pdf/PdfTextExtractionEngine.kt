package com.xmankevin.lightspot.data.article.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import android.util.Log
import android.util.Size
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.content.PdfPageTextContent
import com.google.mlkit.vision.text.Text
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

internal data class PdfTextSource(val pages: List<PdfSourcePage>)

/** 零起页码。尺寸、区域坐标均为 PDF 点，原点在左上角；无可用文字也保留该页。 */
internal data class PdfSourcePage(
    val index: Int,
    val width: Int,
    val height: Int,
    val regions: List<PdfTextRegion>,
)

/** 空框仅表示原生文字无法定位：可供推理，译文只排在续页。 */
internal data class PdfTextRegion(val text: String, val bounds: RectF, val ocr: Boolean)

/** 在调用方的后台协程内逐页读取。经仓库另开沙箱，不持有阅读器的文档或 OCR 引擎。 */
@OptIn(ExperimentalPdfApi::class)
internal object PdfTextExtractionEngine {
    suspend fun extract(context: Context, uri: Uri): PdfTextSource = PerfTrace.asyncSection("PdfText.extract") {
        currentCoroutineContext().ensureActive()
        val document = checkNotNull(ArticlePdfDocumentStore.openDocument(context.applicationContext, uri)) {
            "Cannot open PDF for text extraction"
        }
        return extractDocument(document)
    }

    internal suspend fun extractDocument(
        document: PdfDocument,
        engine: BundledChineseLatinOcrEngine = BundledChineseLatinOcrEngine(),
    ): PdfTextSource =
        document.use {
            engine.use {
                PdfTextSource(List(document.pageCount) { index ->
                    currentCoroutineContext().ensureActive()
                    val info = document.getPageInfo(index)
                    val native = document.readTextLayer(index, info.width, info.height)
                    val scanned = pageAttempt(index, "ocr") {
                        document.scanUncovered(index, info.width, info.height, native, engine)
                    }.orEmpty()
                    currentCoroutineContext().ensureActive()
                    PdfSourcePage(index, info.width, info.height, pdfParagraphs(native, scanned, info.width))
                })
            }
        }

    private suspend fun PdfDocument.readTextLayer(index: Int, width: Int, height: Int): List<PdfTextRegion> {
        // Android 15 或 S 扩展 13 才提供原生文字；更早的设备直接走渲染和本地识别。
        if (Build.VERSION.SDK_INT < 35 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) < 13) {
            return emptyList()
        }
        val content = pageAttempt(index, "text") { getPageContent(index)?.textContents }.orEmpty()
        // Android 常只返回整页无框文字。用公开坐标选区取得行框，先核对是否选全，不能漏掉边角段落。
        val contents = if (content.isEmpty() || content.any { it.bounds.isEmpty() && it.text.isNotBlank() }) {
            val selected = pageAttempt(index, "selection") {
                getSelectionBounds(index, PointF(), PointF(width.toFloat(), height.toFloat()))
                    ?.selectedContents?.filterIsInstance<PdfPageTextContent>()
            }.orEmpty()
            if (content.isEmpty() || selected.fullText() == content.fullText()) selected else content
        } else content
        val lines = mutableListOf<PdfTextRegion>()
        val unlocated = mutableListOf<String>()
        for (content in contents) {
            currentCoroutineContext().ensureActive()
            val text = content.text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            if (text.isEmpty()) continue
            val boxes = pdfLineBoxes(content.bounds, text.size, width, height)
            if (boxes.size == text.size) {
                text.forEachIndexed { i, line -> lines += PdfTextRegion(line, boxes[i], false) }
            } else {
                unlocated += text
            }
        }
        // 行框数量不一致时不猜位置、也不拿整页外接框盖图。限制逐行 IPC，剩余交给位图定位。
        if (unlocated.isNotEmpty()) {
            val remaining = unlocated.groupingBy { it }.eachCount().toMutableMap()
            for ((line, count) in remaining.entries.take(MAX_LINE_SEARCHES)) {
                currentCoroutineContext().ensureActive()
                if (line.length < 2 || line.none(Char::isLetter)) continue
                val matches = pageAttempt(index, "search") { searchDocument(line, index..index)[index] }
                if (matches.orEmpty().size > count) continue
                for (match in matches.orEmpty()) {
                    val box = pdfLineBoxes(match.bounds, 1, width, height).singleOrNull() ?: continue
                    if (lines.any { it.bounds == box }) continue
                    lines += PdfTextRegion(line, box, false)
                    remaining[line] = remaining.getValue(line) - 1
                }
            }
            for (line in unlocated) {
                val count = remaining.getValue(line)
                if (count == 0) continue
                lines += PdfTextRegion(line, RectF(), false)
                remaining[line] = count - 1
            }
        }
        return lines
    }

    private fun List<PdfPageTextContent>.fullText() = joinToString("") { it.text }.filterNot(Char::isWhitespace)

    private suspend fun PdfDocument.scanUncovered(
        index: Int,
        width: Int,
        height: Int,
        native: List<PdfTextRegion>,
        engine: BundledChineseLatinOcrEngine,
    ): List<PdfTextRegion> {
        val size = pdfOcrSize(width, height) ?: return emptyList()
        currentCoroutineContext().ensureActive()
        // imageContents 只含图片替代文字，不能据其为空判定纯文字页。
        getPageBitmapSource(index).use { source ->
            val bitmap = source.getBitmap(size, null)
            var handedOff = false
            try {
                currentCoroutineContext().ensureActive()
                val sx = bitmap.width.toFloat() / width
                val sy = bitmap.height.toFloat() / height
                val nativeBoxes = native.map { it.bounds }.filterNot { it.isEmpty }
                // 连公式、页码等不会送译的原生行也排除，避免二次误识别。可写位图直接遮住；
                // 只读位图不复制第二份，判断剩余笔画时跳过这些框，识别结果再按框过滤。
                val masked = bitmap.isMutable
                if (masked && nativeBoxes.isNotEmpty()) {
                    val paint = Paint().apply { color = Color.WHITE }
                    val canvas = Canvas(bitmap).apply { scale(sx, sy) }
                    for (box in nativeBoxes) canvas.drawRect(box, paint)
                }
                val excluded = if (masked) emptyList() else nativeBoxes.map { box ->
                    Rect((box.left * sx).toInt(), (box.top * sy).toInt(), ceil(box.right * sx).toInt(), ceil(box.bottom * sy).toInt())
                }
                if (!bitmap.hasRemainingInk(excluded)) return emptyList()
                currentCoroutineContext().ensureActive()
                handedOff = true
                return engine.recognizeOwnedPage(bitmap).mapNotNull { it.toRegion(sx, sy, width, height) }
                    .filter { region -> masked || nativeBoxes.none { region.bounds.mostlyInside(it) } }
            } finally {
                if (!handedOff) bitmap.recycle()
            }
        }
    }

    private fun Text.Line.toRegion(sx: Float, sy: Float, width: Int, height: Int): PdfTextRegion? {
        val b = boundingBox ?: return null
        val box = RectF(b.left / sx, b.top / sy, b.right / sx, b.bottom / sy)
        if (!box.intersect(0f, 0f, width.toFloat(), height.toFloat())) return null
        // OCR 偶尔会把相距很远的列或刻度组合成一句，不能给它们画跨栏背景。
        var previousRight: Int? = null
        for (element in elements) {
            val rect = element.boundingBox ?: continue
            if (previousRight != null && rect.left - previousRight > b.height() * 2) return null
            previousRight = rect.right
        }
        return pdfOcrLine(text, box, confidence, angle)
    }

    private inline fun <T> pageAttempt(page: Int, operation: String, block: () -> T): T? =
        runCatchingCancellable(block).onFailure {
            if (it is Error) throw it
            Log.w("ArticleContentEngine", "PDF $operation failed page=$page: ${it.javaClass.simpleName}")
        }.getOrNull()

    private const val MAX_LINE_SEARCHES = 96
}

/** 约 180 dpi；独立限制总像素与最长边，避免海报或细长页按原尺寸分配。 */
internal fun pdfOcrSize(width: Int, height: Int): Size? {
    if (width <= 0 || height <= 0) return null
    val scale = minOf(2.5, 2304.0 / maxOf(width, height), sqrt(3_500_000.0 / width / height))
    val w = (width * scale).toInt()
    val h = (height * scale).toInt()
    return if (minOf(w, h) >= 32) Size(w, h) else null
}

/** 略过空白和仅剩页面边线的位图，纯文字页不启动识别器。 */
/** OCR 行有一半以上落在原生文字框里，就是同一行字被识别了第二遍。 */
private fun RectF.mostlyInside(native: RectF): Boolean {
    val overlap = RectF()
    if (!overlap.setIntersect(this, native)) return false
    return overlap.width() * overlap.height() * 2 >= width() * height()
}

/** [excluded] 内的像素按纸面看待，用于不能就地遮挡原生文字的只读位图。 */
internal suspend fun Bitmap.hasRemainingInk(excluded: List<Rect> = emptyList()): Boolean {
    val row = IntArray(width)
    for (y in 0 until height step 3) {
        currentCoroutineContext().ensureActive()
        getPixels(row, 0, width, 0, y, width, 1)
        for (box in excluded) {
            if (y < box.top || y >= box.bottom) continue
            val from = box.left.coerceIn(0, width)
            val to = box.right.coerceIn(from, width)
            val fill = if (from > 0) row[from - 1] else if (to < width) row[to] else row[0]
            row.fill(fill, from, to)
        }
        var transitions = 0
        var last = row[0]
        for (x in 1 until width) {
            val next = row[x]
            if (next == last) continue
            if (abs(Color.green(next) - Color.green(last)) < 48 &&
                abs(Color.red(next) - Color.red(last)) < 48 &&
                abs(Color.blue(next) - Color.blue(last)) < 48
            ) continue
            if (++transitions >= 6) return true
            last = next
        }
    }
    return false
}
