package com.xmankevin.lightspot.data.llm.translate

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class PdfPiece(val id: Int, val page: Int, val region: Int, val text: String)

internal const val CloudBatchChars = 1600

/** 对还原后的段落切片；先找完整句，再找分句、词界。保留全部空白，游标永远沿原文前进。 */
internal fun pdfPieces(
    pages: List<List<String>>,
    onDevice: Boolean = true,
    context: CoroutineContext = EmptyCoroutineContext,
): List<PdfPiece> = buildList {
    val cap = if (onDevice) 720 else CloudBatchChars
    pages.forEachIndexed { page, regions ->
        regions.forEachIndexed { region, text ->
            var start = 0
            while (start < text.length) {
                context.ensureActive()
                var end = start + minOf(cap, text.length - start)
                if (end < text.length) {
                    var best = 0
                    for (i in end downTo start + 1) {
                        val rank = pdfBreakRank(text, i)
                        if (rank <= best || rank == 1 && i - start < cap / 2) continue
                        end = i
                        best = rank
                        if (best == 3) break
                    }
                    if (text[end - 1].isHighSurrogate()) end--
                }
                add(PdfPiece(size, page, region, text.substring(start, end)))
                start = end
            }
        }
    }
}

internal fun List<PdfPiece>.cloudItems() = map { CloudTranslationPiece(it.id, it.text) }

internal fun decodePdfBatch(batch: List<PdfPiece>, raw: String): Map<Int, String> {
    val translations = requireNotNull(decodeCloudTranslation(batch.cloudItems(), raw))
    require(translations.size == batch.size && translations.values.none { it.isBlank() })
    return translations.mapValues { it.value.trim() }
}

private fun Char.needsWordSpace() = code < 128 && !isWhitespace()

internal fun assemblePdfRegions(
    pages: List<List<String>>,
    pieces: List<PdfPiece>,
    output: Map<Int, String>,
): List<List<String>> {
    val dest = pages.map { page -> page.map { StringBuilder() } }
    var previousUnchanged = false
    pieces.forEach { piece ->
        val value = output.getValue(piece.id)
        val unchanged = piece.text.trim() == value.trim()
        val next = if (unchanged) piece.text else value
        val buffer = dest[piece.page][piece.region]
        if (!(unchanged && previousUnchanged) && buffer.isNotEmpty() && buffer.last().needsWordSpace() &&
            next.firstOrNull()?.needsWordSpace() == true && next.first() !in ".,;:!?)]" && buffer.last() !in "([-"
        ) {
            buffer.append(' ')
        }
        buffer.append(next)
        previousUnchanged = unchanged
    }
    return dest.map { page -> page.map { it.toString() } }
}