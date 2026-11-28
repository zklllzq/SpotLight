package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.DisplayCopyFormatter
import com.xmankevin.lightspot.util.display.DisplayTextKind
/** emoji 与后续正文之间的统一间隔（普通空格）。 */
internal const val ARTICLE_EMOJI_HEADLINE_GAP = " "

/**
 * 方案 A：相邻 [SpanSegment.TextSpan] 合并 → CJK 格式化 → 按原字符 offset 拆回，
 * 避免 HTML 边界拆词（如 `Light` + `Spot阅读`）导致 CJK 间距错误。
 */
object DisplayCopySpanCoalescer {

    fun formatSpansForDisplay(spans: List<SpanSegment>, kind: DisplayTextKind): List<SpanSegment> {
        if (spans.isEmpty()) return spans
        val coalesced = formatCoalescedOnly(spans, kind)
        return applyEmojiInlineTypographyRules(coalesced)
    }

    private fun formatCoalescedOnly(spans: List<SpanSegment>, kind: DisplayTextKind): List<SpanSegment> {
        val out = ArrayList<SpanSegment>(spans.size)
        var index = 0
        while (index < spans.size) {
            val span = spans[index]
            if (span !is SpanSegment.TextSpan || span.code) {
                out.add(span)
                index++
                continue
            }
            val run = mutableListOf<SpanSegment.TextSpan>()
            var cursor = index
            while (cursor < spans.size) {
                val candidate = spans[cursor]
                if (candidate is SpanSegment.TextSpan && !candidate.code) {
                    run.add(candidate)
                    cursor++
                } else {
                    break
                }
            }
            out.addAll(formatCoalescedTextSpanRun(run, kind))
            index = cursor
        }
        return out
    }

    internal fun applyEmojiInlineTypographyRules(spans: List<SpanSegment>): List<SpanSegment> {
        if (spans.size <= 1) return spans
        val out = mutableListOf<SpanSegment>()
        for (span in spans) {
            when (span) {
                is SpanSegment.TextSpan -> {
                    val prev = out.lastOrNull()
                    val needsGap = prev != null && shouldInsertEmojiHeadlineGap(prev, span)
                    val text = when {
                        needsGap && span.text.isNotEmpty() && !span.text.first().isWhitespace() ->
                            ARTICLE_EMOJI_HEADLINE_GAP + span.text
                        else -> span.text
                    }
                    if (text.isNotEmpty()) {
                        out.add(span.copy(text = text))
                    }
                }
                is SpanSegment.InlineImageSpan -> out.add(span)
                is SpanSegment.LinkDecorationSpan -> out.add(span)
            }
        }
        return out
    }

    private fun formatCoalescedTextSpanRun(
        run: List<SpanSegment.TextSpan>,
        kind: DisplayTextKind,
    ): List<SpanSegment.TextSpan> {
        if (run.isEmpty()) return emptyList()
        if (kind == DisplayTextKind.Raw || kind == DisplayTextKind.Code) return run
        val merged = run.joinToString(separator = "") { it.text }
        if (merged.isEmpty()) return run
        var offset = 0
        return run.map { span ->
            val start = offset
            offset += span.text.length
            val formattedSlice = sliceFormattedSegment(merged, kind, start, offset)
            span.copy(text = formattedSlice)
        }
    }

    /** 按 merged 原文字符区间映射格式化结果（prefix-stable 切片）。 */
    internal fun sliceFormattedSegment(
        mergedOriginal: String,
        kind: DisplayTextKind,
        start: Int,
        end: Int,
    ): String {
        if (start >= end) return ""
        val prefixEnd = DisplayCopyFormatter.formatForDisplayUncached(
            mergedOriginal.substring(0, end),
            kind,
        )
        if (start == 0) return prefixEnd
        val prefixStart = DisplayCopyFormatter.formatForDisplayUncached(
            mergedOriginal.substring(0, start),
            kind,
        )
        return if (prefixEnd.startsWith(prefixStart)) {
            prefixEnd.substring(prefixStart.length)
        } else {
            DisplayCopyFormatter.formatForDisplayUncached(
                mergedOriginal.substring(start, end),
                kind,
            )
        }
    }

    private fun shouldInsertEmojiHeadlineGap(prev: SpanSegment, next: SpanSegment.TextSpan): Boolean =
        when (prev) {
            is SpanSegment.TextSpan -> isEmojiOnlyText(prev.text)
            is SpanSegment.InlineImageSpan -> true
            is SpanSegment.LinkDecorationSpan -> false
        }

    internal fun isEmojiOnlyText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank() || trimmed.length > 6) return false
        return !trimmed.any { it.isLetterOrDigit() }
    }
}
