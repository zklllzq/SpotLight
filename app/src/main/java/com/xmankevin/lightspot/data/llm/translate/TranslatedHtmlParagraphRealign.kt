package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.internal.StringUtil
import org.jsoup.nodes.CDataNode
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/** 对齐 Jsoup [Element.text]，为单 `<p>` rich 译文按共享段界切开并保存行内标记。 */
internal object TranslatedHtmlParagraphRealign {

    internal data class PlainHalfOpen(val startInclusive: Int, val endExclusive: Int)

    internal fun proportionalPlainHalfOpenRanges(
        plain: String,
        segmentLengths: List<Int>,
    ): List<PlainHalfOpen>? {
        val total = segmentLengths.sum()
        if (total <= 0 || plain.isEmpty()) return null
        if (segmentLengths.size <= 1) return null
        val n = plain.length
        var acc = 0
        var from = 0
        val out = mutableListOf<PlainHalfOpen>()
        val totalD = total.toDouble()
        for (i in 0 until segmentLengths.size - 1) {
            acc += segmentLengths[i]
            val rawEnd = ((acc / totalD) * n).toInt()
            val end = TranslatedHtmlParagraphBoundary.snapBreakIndex(plain, from, rawEnd, n)
            if (end == null) continue
            out.add(PlainHalfOpen(from, end))
            from = end
        }
        if (from < n) out.add(PlainHalfOpen(from, n))
        return out.takeIf { it.size >= 2 }
    }

    internal fun normalizedParagraphPlain(p: Element): String =
        p.text().replace('\u00A0', ' ').trim()

    private fun nbspToSpace(seq: CharSequence): String =
        seq.toString().replace('\u00A0', ' ')

    private fun lastCharIsJsoupTrailingSpace(sb: StringBuilder): Boolean =
        sb.isNotEmpty() && sb[sb.length - 1] == ' '

    /**
     * 与 [org.jsoup.nodes.Element.preserveWhitespace] 一致（自 [Node] 起沿父链最多 6 层），
     * 保证 [buildTape] 与 [Element.text] 使用同一套空白与 pre 判定。
     */
    private fun preserveWhitespaceLikeJsoup(node: Node?): Boolean {
        var el: Element? = node as? Element ?: return false
        repeat(6) {
            if (el?.tag()?.preserveWhitespace() == true) return true
            el = el?.parent()
        }
        return false
    }

    /**
     * 与 [org.jsoup.nodes.Element.TextAccumulator] + [appendNormalisedText] 一致，
     * 解决此前与 [Element.text] 的微差导致 [buildTape] 返回 null、被迫走粗粒度而失去行内标记的问题。
     */
    private fun appendNormalisedTextLikeJsoup(sb: StringBuilder, textNode: TextNode) {
        val text = textNode.wholeText
        if (preserveWhitespaceLikeJsoup(textNode.parentNode()) || textNode is CDataNode) {
            sb.append(text)
        } else {
            StringUtil.appendNormalisedWhitespace(
                sb,
                text,
                lastCharIsJsoupTrailingSpace(sb),
            )
        }
    }

    internal fun paragraphSubtreeUnsafe(paragraphRoot: Element): Boolean {
        for (el in paragraphRoot.select("*")) {
            val n = el.normalName()
            when (n) {
                "script", "style", "noscript", "iframe", "object", "embed" -> return true
                "blockquote", "div", "section", "article", "p", "ul", "ol", "li", "dl", "dt", "dd",
                "table", "thead", "tbody", "tfoot", "tr", "td", "th", "pre", "form", "hr",
                -> if (el !== paragraphRoot) return true

                else -> Unit
            }
        }
        return false
    }

    private sealed interface TapeBuildKind {
        data class GapPiece(val htmlSnippet: String) : TapeBuildKind

        /** Text visit 增加的 jsoup 明文增量（用于校验）；canonicalLen 另行计算 */
        data class TxtPiece(val leaf: TextNode, val deltaJsoup: String) : TapeBuildKind
    }

    internal sealed class CanonAtom(val plainRangeExclusiveEnd: kotlin.ranges.IntRange) {

        internal val start: Int get() = plainRangeExclusiveEnd.first
        internal val endExclusive: Int get() = plainRangeExclusiveEnd.last + 1
    }

    /** 单字符 canonical 空格，对应 `<br>` 或块级分界产生的分隔。 */
    internal class GapAtom(
        val htmlPiece: String,
        range: kotlin.ranges.IntRange,
    ) : CanonAtom(range)

    internal enum class ParagraphSliceBehavior {
        /** 依 TextAccumulator 展开的细粒度 Tape，尽量保留 strong/a/em */
        FineGrainedPreserveInline,

        /**
         * 整块 `<p>` 仅映射到 [.normalizedParagraphPlain] 一串坐标；切段时对子区间仅用纯文本拆分（会失去行内标记，但能恢复多 `<p>` 与原文段落数对齐）。
         * 用于细粒度 Tape 无法与 [.text()] 校验一致时的保底。
         */
        WholeParagraphPlainSegmentsOnly,
    }

    internal class TextAtom(
        val canonLen: Int,
        /** 该 Head(Text) visit 对应整叶子行的 HTML（保持 strong/a/em 等外层） */
        val outerMarkup: String,
        range: kotlin.ranges.IntRange,
        val backingTextLeaf: TextNode,
        /** 若为 [ParagraphSliceBehavior.WholeParagraphPlainSegmentsOnly]，[innerHtmlSlice] 仅用 [Tape.plain] 子串，不套用 [outerMarkup] */
        val sliceBehavior: ParagraphSliceBehavior = ParagraphSliceBehavior.FineGrainedPreserveInline,
    ) : CanonAtom(range)

    internal data class Tape(val plain: String, val atoms: List<CanonAtom>)

    internal fun buildTape(paragraph: Element): Tape? {
        if (paragraphSubtreeUnsafe(paragraph)) return null

        val jsoupAccum = StringBuilder()
        val tmp = mutableListOf<Pair<Int, TapeBuildKind>>()

        NodeTraversor.traverse(
            object : NodeVisitor {

                override fun head(node: Node, depth: Int) {
                    when (node) {
                        is TextNode -> {
                            val before = jsoupAccum.length
                            appendNormalisedTextLikeJsoup(jsoupAccum, node)
                            val delta = jsoupAccum.substring(before)
                            tmp.add(Pair(nbspToSpace(delta).length, TapeBuildKind.TxtPiece(node, delta)))
                        }

                        is Element -> {
                            // Jsoup TextAccumulator.head：块级或 br 前补空格。
                            if (jsoupAccum.isNotEmpty() &&
                                (node.isBlock || node.normalName().equals("br", true)) &&
                                !lastCharIsJsoupTrailingSpace(jsoupAccum)
                            ) {
                                jsoupAccum.append(' ')
                                val htmlSnippet =
                                    if (node.normalName().equals("br", true))
                                        "<br>"
                                    else
                                        " "
                                tmp.add(Pair(1, TapeBuildKind.GapPiece(htmlSnippet)))
                            }
                        }

                        else -> Unit
                    }
                }

                override fun tail(node: Node, depth: Int) {
                    // Jsoup TextAccumulator.tail：块级结束且下一兄弟为文本或行内元素时补空格。
                    if (node !is Element) return
                    if (!node.isBlock) return
                    val next = node.nextSibling()
                    val eligible =
                        next is TextNode ||
                            (next is Element && !next.isBlock)
                    if (!eligible) return
                    if (jsoupAccum.isEmpty() || lastCharIsJsoupTrailingSpace(jsoupAccum)) return
                    jsoupAccum.append(' ')
                    tmp.add(Pair(1, TapeBuildKind.GapPiece(" ")))
                }
            },
            paragraph,
        )

        val expectedPlain = normalizedParagraphPlain(paragraph)
        val tapePlain = nbspToSpace(jsoupAccum.toString()).trim()
        if (tapePlain.length != expectedPlain.length || tapePlain != expectedPlain) {
            return null
        }

        var offset = 0
        val atoms = mutableListOf<CanonAtom>()
        for ((canonChunkLen, tk) in tmp) {
            if (canonChunkLen <= 0) continue
            val range =
                kotlin.ranges.IntRange(offset, offset + canonChunkLen - 1)
            when (tk) {
                is TapeBuildKind.GapPiece ->
                    atoms.add(GapAtom(tk.htmlSnippet, range))

                is TapeBuildKind.TxtPiece -> {
                    val markup =
                        buildMarkupForWholeTextLeaf(tk.leaf, paragraph)

                    atoms.add(
                        TextAtom(
                            canonChunkLen,
                            markup,
                            range,
                            tk.leaf,
                        ),
                    )
                }
            }
            offset += canonChunkLen
        }

        if (offset != tapePlain.length) return null

        return Tape(expectedPlain, atoms)
    }

    /**
     * 先尝试与 Jsoup [.text] 逐项一致的 Tape；失败时用「整段 p 纯文本一串」切片，避免因 DOM 边角与 TextAccumulator 微差而放弃拆段，
     * 导致含 `<a>` 时 [ArticleHtmlBuilder.realignLightSpotTranslatedHtmlToSourceBlocksIfNeeded] 仍整段单 `<p>`。
     */
    internal fun buildTapeOrCoarseParagraphPlain(paragraph: Element): Tape? {
        buildTape(paragraph)?.let { return it }
        return buildCoarseWholeParagraphPlainTape(paragraph)
    }

    /** 单行内「整 `<p>`」→ 单个 TextAtom，`sliceBehavior`=PlainSegmentsOnly。 */
    internal fun buildCoarseWholeParagraphPlainTape(paragraph: Element): Tape? {
        val plain = normalizedParagraphPlain(paragraph)
        if (plain.isEmpty()) return null
        val range = kotlin.ranges.IntRange(0, plain.length - 1)
        val stubLeaf =
            paragraph.textNodes().firstOrNull()?.takeIf { it.parent() != null }
                ?: TextNode(plain.take(1))
        return Tape(
            plain,
            listOf(
                TextAtom(
                    canonLen = plain.length,
                    outerMarkup = "",
                    range = range,
                    backingTextLeaf = stubLeaf,
                    sliceBehavior = ParagraphSliceBehavior.WholeParagraphPlainSegmentsOnly,
                ),
            ),
        )
    }

    private fun cloneTagShell(tagSource: Element): Element {
        val neo = Element(tagSource.tag(), tagSource.baseUri())
        neo.attributes().addAll(tagSource.attributes())
        return neo
    }

    /**
     * 自底向上克隆行内根的 outerHtml：**整段** TextAccumulator 针对该叶子 visit（整条 wholeText）。
     */
    private fun buildMarkupForWholeTextLeaf(leaf: TextNode, paragraph: Element): String {
        val chain = mutableListOf<Element>()
        var ancestor = leaf.parent()
        while (ancestor != null && ancestor !== paragraph) {
            chain.add(ancestor)
            ancestor = ancestor.parent()
        }
        chain.reverse()

        var inner: Node = TextNode(leaf.wholeText)
        for (wrapper in chain) {
            val shell = cloneTagShell(wrapper)
            shell.appendChild(inner)
            inner = shell
        }
        return inner.outerHtml()
    }

    /**
     * 与译稿 realign 配合：粗粒度单段 ([ParagraphSliceBehavior.WholeParagraphPlainSegmentsOnly]) 时
     * 若 [buildTape] 因历史实现曾失败而走了粗 tape，可再按 [paragraph] 补建细粒度 tape，以在同 plain 坐标下切段并保留 `<a>/<strong>`。
     * 若仍为细粒度或未补建成功，退回 [innerHtmlSlice]。
     */
    internal fun innerHtmlSliceForParagraph(
        paragraph: Element,
        tape: Tape,
        startInclusive: Int,
        endExclusive: Int,
    ): String? {
        val coarse =
            tape.atoms.singleOrNull() as? TextAtom
                ?: return innerHtmlSlice(tape, startInclusive, endExclusive)
        if (coarse.sliceBehavior != ParagraphSliceBehavior.WholeParagraphPlainSegmentsOnly) {
            return innerHtmlSlice(tape, startInclusive, endExclusive)
        }
        buildTape(paragraph)?.let { fine ->
            if (fine.plain == tape.plain) {
                return innerHtmlSlice(fine, startInclusive, endExclusive)
            }
        }
        return innerHtmlSlice(tape, startInclusive, endExclusive)
    }

    /**
     * 将 **[start, endExclusive)** 映射到 **Tape.plain** 坐标的拼接 inner HTML；
     * 任一 **TextAtom 被半程切开则失败**（避免粗切 `<strong>`）。
     */
    internal fun innerHtmlSlice(tape: Tape, startInclusive: Int, endExclusive: Int): String? {
        if (startInclusive < 0 || endExclusive > tape.plain.length || startInclusive > endExclusive) return null

        if (startInclusive == endExclusive) return ""

        val out = StringBuilder()
        tape.atoms.forEach { atom ->
            val a0 = kotlin.math.max(startInclusive, atom.start)
            val a1 = kotlin.math.min(endExclusive, atom.endExclusive)
            if (a1 <= a0) return@forEach

            when (atom) {
                is GapAtom -> out.append(atom.htmlPiece)

                is TextAtom -> {
                    val lo = kotlin.math.max(a0, atom.start)
                    val hi = kotlin.math.min(a1, atom.endExclusive)
                    if (lo >= hi) return@forEach

                    if (atom.sliceBehavior == ParagraphSliceBehavior.WholeParagraphPlainSegmentsOnly) {
                        val frag = tape.plain.substring(lo, hi)
                        out.append(TextNode(frag).outerHtml())
                    } else {
                        if (lo == atom.start && hi == atom.endExclusive) {
                            out.append(atom.outerMarkup)
                        } else {
                            val frag = tape.plain.substring(lo, hi)
                            out.append(TextNode(frag).outerHtml())
                        }
                    }
                }
            }
        }

        return out.toString()
    }
}
