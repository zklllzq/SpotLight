package com.xmankevin.lightspot.data.article.pdf

import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.ocr.OcrProvider
import androidx.pdf.ocr.OcrResult
import androidx.pdf.ocr.OcrText
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.tasks.await

/**
 * Bundled ML Kit 中文+拉丁 OCR（模型打进 APK，免 Play 服务下载）。
 * 覆盖中文与拉丁文（含英/法/西等）；不含阿语/俄语（产品选项 1）。
 *
 * 空间查询结构对齐 AndroidX [androidx.pdf.ocr.playservices.MlKitOcrProvider]（Apache-2.0）。
 */
@OptIn(ExperimentalPdfApi::class)
class BundledChineseLatinOcrEngine : OcrProvider {
    private val recognizerDelegate = lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    private val recognizer by recognizerDelegate

    override suspend fun recognizeText(image: Bitmap): OcrResult? {
        return recognize(image)?.let(::MlKitOcrResult)
    }

    /**
     * 提取方独占的位图交给 ML Kit，保留行框、角度和置信度。协程取消只会停止 await，
     * 不会停止底层识别，因此等 Task 完成再回收；阅读器传入的位图仍由阅读器管理。
     */
    internal suspend fun recognizeOwnedPage(image: Bitmap): List<Text.Line> {
        var submitted = false
        return try {
            recognize(image) { task ->
                task.addOnCompleteListener({ it.run() }) { image.recycle() }
                submitted = true
            }?.textBlocks.orEmpty().flatMap { it.lines }
        } finally {
            if (!submitted) image.recycle()
        }
    }

    private suspend fun recognize(
        image: Bitmap,
        onSubmitted: (Task<Text>) -> Unit = {},
    ): Text? {
        require(!image.isRecycled) { "Cannot process a recycled bitmap." }
        require(image.width >= MIN_IMAGE_WIDTH && image.height >= MIN_IMAGE_HEIGHT) {
            "Bitmap width and height should be at least 32!"
        }
        return try {
            val result = PerfTrace.asyncSection("PdfOcr.recognize") {
                recognizer.process(InputImage.fromBitmap(image, /*rotationDegrees*/ 0))
                    .also(onSubmitted).await()
            }
            result.takeIf { it.text.isNotBlank() }
        } catch (e: MlKitException) {
            when (e.errorCode) {
                MlKitException.UNAVAILABLE,
                MlKitException.NETWORK_ISSUE,
                MlKitException.INTERNAL -> null
                else -> throw e
            }
        }
    }

    override fun close() {
        if (recognizerDelegate.isInitialized()) {
            recognizer.close()
        }
    }

    private companion object {
        const val MIN_IMAGE_WIDTH = 32
        const val MIN_IMAGE_HEIGHT = 32
    }

    private class MlKitOcrResult(private val text: Text) : OcrResult {
        private sealed class OcrItem {
            abstract val text: String

            data class Symbol(val symbol: Text.Symbol) : OcrItem() {
                override val text: String get() = symbol.text
            }

            data object Space : OcrItem() {
                override val text: String = " "
            }

            data object Newline : OcrItem() {
                override val text: String = "\n"
            }
        }

        private data class SearchData(val text: String, val charToItemIndices: IntArray) {
            override fun equals(other: Any?): Boolean {
                if (this === other) return true
                if (other !is SearchData) return false
                return text == other.text && charToItemIndices.contentEquals(other.charToItemIndices)
            }

            override fun hashCode(): Int {
                var result = text.hashCode()
                result = 31 * result + charToItemIndices.contentHashCode()
                return result
            }
        }

        private val allItems: List<OcrItem> by lazy {
            val list = mutableListOf<OcrItem>()
            for (block in text.textBlocks) {
                for (line in block.lines) {
                    for (elementIndex in line.elements.indices) {
                        val element = line.elements[elementIndex]
                        for (symbol in element.symbols) {
                            list.add(OcrItem.Symbol(symbol))
                        }
                        if (elementIndex < line.elements.size - 1) {
                            list.add(OcrItem.Space)
                        }
                    }
                    list.add(OcrItem.Newline)
                }
            }
            list
        }

        private val searchData: SearchData by lazy {
            val textBuilder = StringBuilder()
            val itemIndices = mutableListOf<Int>()
            for (itemIndex in allItems.indices) {
                val item = allItems[itemIndex]
                val textToAppend = if (item is OcrItem.Symbol) item.text else " "
                textBuilder.append(textToAppend)
                repeat(textToAppend.length) { itemIndices.add(itemIndex) }
            }
            SearchData(textBuilder.toString(), itemIndices.toIntArray())
        }

        private val _allText: OcrText by lazy {
            if (allItems.isEmpty()) OcrText("", emptyList()) else buildOcrText(0, allItems.lastIndex)
        }

        override fun getAllText(): OcrText = _allText

        override fun getText(startX: Int, startY: Int, endX: Int, endY: Int): OcrText {
            val startIndex = findClosestSymbolIndex(Point(startX, startY))
            val endIndex = findClosestSymbolIndex(Point(endX, endY))
            if (startIndex == -1 || endIndex == -1) return OcrText("", emptyList())
            val (first, last) =
                if (startIndex <= endIndex) startIndex to endIndex else endIndex to startIndex
            return buildOcrText(first, last)
        }

        override fun getWordAt(x: Int, y: Int): OcrText? {
            val block = text.textBlocks.find { it.boundingBox?.contains(x, y) == true }
            val line = block?.lines?.find { it.boundingBox?.contains(x, y) == true }
            val element = line?.elements?.find { it.boundingBox?.contains(x, y) == true }
            return element?.boundingBox?.let { boundingBox ->
                OcrText(element.text, listOf(boundingBox))
            }
        }

        override fun getSearchBounds(searchTerm: String, ignoreCase: Boolean): List<List<Rect>> {
            if (searchTerm.isEmpty()) return emptyList()
            val (searchableText, charToItemIndices) = searchData
            val results = mutableListOf<List<Rect>>()
            var startIndex = 0
            while (startIndex < searchableText.length) {
                val matchIndex = searchableText.indexOf(searchTerm, startIndex, ignoreCase)
                if (matchIndex == -1) break
                val firstItemIndex = charToItemIndices[matchIndex]
                val lastItemIndex = charToItemIndices[matchIndex + searchTerm.length - 1]
                results.add(buildOcrText(firstItemIndex, lastItemIndex).bounds)
                startIndex = matchIndex + searchTerm.length
            }
            return results
        }

        private fun findClosestSymbolIndex(point: Point): Int {
            var minIndex = -1
            var minDistSq = Float.MAX_VALUE
            for (i in allItems.indices) {
                val item = allItems[i]
                if (item is OcrItem.Symbol) {
                    item.symbol.boundingBox?.let { box ->
                        val dist = box.distSq(point)
                        if (dist < minDistSq) {
                            minDistSq = dist
                            minIndex = i
                        }
                    }
                }
            }
            return minIndex
        }

        private fun buildOcrText(first: Int, last: Int): OcrText {
            val resultText = StringBuilder()
            val resultBounds = mutableListOf<Rect>()
            var currentLineRect: Rect? = null
            for (i in first..last) {
                val item = allItems[i]
                resultText.append(item.text)
                when (item) {
                    is OcrItem.Symbol -> {
                        item.symbol.boundingBox?.let { box ->
                            val lineRect = currentLineRect
                            if (lineRect == null) {
                                currentLineRect = Rect(box)
                            } else {
                                lineRect.union(box)
                            }
                        }
                    }
                    is OcrItem.Newline -> {
                        currentLineRect?.let { resultBounds.add(Rect(it)) }
                        currentLineRect = null
                    }
                    else -> Unit
                }
            }
            currentLineRect?.let { resultBounds.add(Rect(it)) }
            return OcrText(resultText.toString(), resultBounds)
        }

        private fun Rect.distSq(point: Point): Float {
            val dx = (centerX() - point.x).toFloat()
            val dy = (centerY() - point.y).toFloat()
            return dx * dx + dy * dy
        }
    }
}
