package com.xmankevin.lightspot.data.llm.translate

/**
 * 单段译文落库门：生成侧「是否重试」与提交侧「是否落下」共用这一道，禁止两门分裂
 * （历史上 log 说 done、落库却是空，即生成门与提交门判定不一致所致）。
 *
 * 四道顺序判定：
 * 1. 结构门（仅 HTML）：假标签（`<Eguchi>`）、空标签 artifact、`<p>` 不闭合判废；
 *    缺开/闭 `<p>`、空标签 `<>`、段尾词表 span 串可修复。
 * 2. 质量门：沿用 [TranslationChunkQuality.isUnusable] + [TranslationOutputGuard]。
 * 3. 照抄门：译文可见文本整段含原文（英文照抄），HTML 路径也拦。
 * 4. 覆盖门：译文可见字数 < 原文 × [LATIN_SOURCE_COVERAGE_FLOOR]（拉丁源）判废；
 *    但句数覆盖完整且以句读收尾的凝练全译不误杀。
 *
 * 空白段（`<p></p>`、纯空白）结构保留：直接落下原文，不占失败格、不送模型。
 */
object OnDeviceTranslateUnitGate {

    enum class FailReason { EMPTY, STRUCTURE, QUALITY, COPY, COVERAGE, LANGUAGE }

    data class Verdict(
        val committed: Boolean,
        val text: String,
        val reason: FailReason? = null,
        /** QUALITY 阶段的子原因（哪个检查拦的），仅用于 log 诊断。 */
        val detail: String? = null,
    )

    /** 覆盖门阈值：拉丁源译文可见字数 / 原文可见字数 下限（用户定 0.35）。 */
    const val LATIN_SOURCE_COVERAGE_FLOOR = 0.35

    /** CJK 源信息密度相近，译文不应显著短于原文。 */
    const val CJK_SOURCE_COVERAGE_FLOOR = 0.6

    private const val COVERAGE_MIN_SOURCE_VISIBLE = 24
    private const val COPY_MIN_SOURCE_VISIBLE = 24
    private const val LANGUAGE_MIN_VISIBLE = 48

    private val AllowedTags = setOf(
        "p", "br", "strong", "b", "em", "i", "u", "a", "span",
        "blockquote", "ul", "ol", "li", "code", "pre",
        "h1", "h2", "h3", "h4", "h5", "h6", "div", "sub", "sup",
    )
    private val TagFind = Regex("""</?([A-Za-z][A-Za-z0-9]*)[^>]*>""")
    private val POpen = Regex("""<p\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val PClose = Regex("""</p\s*>""", RegexOption.IGNORE_CASE)
    private val TrailingSpanRun = Regex("""(?:\s*<span[^>]*>[^<]*</span>)+\s*$""", RegexOption.IGNORE_CASE)
    private val EmptyParagraph = Regex("""<p(?:\s[^>]*)?>\s*</p>""", RegexOption.IGNORE_CASE)
    private val NonPBlockStart = Regex("""^<(h[1-6]|blockquote|ul|ol|pre|table|div)\b""", RegexOption.IGNORE_CASE)
    private val TagStrip = Regex("""<[^>]+>""")
    private val Whitespace = Regex("""\s+""")
    private val TerminalPunct = Regex("""[。！？!?…\.：:]["'”’）)\]』」]*$""")

    fun visibleText(raw: String): String =
        raw.replace(TagStrip, " ")
            .replace("&nbsp;", " ")
            .replace('\u00A0', ' ')
            .replace("&amp;", "&")
            .replace(Whitespace, " ")
            .trim()

    /** 空白段：可见内容为空（`<p></p>`、纯空白块）。 */
    fun isBlankSource(source: String): Boolean = visibleText(source).isBlank()

    fun evaluate(source: String, dest: String, isHtml: Boolean): Verdict {
        if (isBlankSource(source)) return Verdict(committed = true, text = source)
        val trimmed = dest.trim()
        if (trimmed.isEmpty()) return Verdict(false, "", FailReason.EMPTY)
        val text = if (isHtml) {
            sanitizeUnitHtml(trimmed) ?: return Verdict(false, "", FailReason.STRUCTURE)
        } else {
            trimmed
        }
        qualityFailDetail(source, text, isHtml)?.let { sub ->
            return Verdict(false, "", FailReason.QUALITY, detail = sub)
        }
        if (isVerbatimCopy(source, text)) return Verdict(false, "", FailReason.COPY)
        if (isUntranslatedLatinEcho(source, text)) return Verdict(false, "", FailReason.LANGUAGE)
        if (belowCoverage(source, text)) return Verdict(false, "", FailReason.COVERAGE)
        return Verdict(committed = true, text = text)
    }

    /**
     * 质量门子项：与 [TranslationChunkQuality.isUnusable] 同一组检查，但返回具体谁拦的，
     * 供 log 定位（否则「QUALITY」无法区分是漏译、串台还是品牌误伤）。
     */
    private fun qualityFailDetail(source: String, text: String, isHtml: Boolean): String? {
        val q = TranslationChunkQuality
        if (q.isCharRepeatGarbage(text)) return "charRepeat"
        if (q.isTooShortForSource(source, text)) return "tooShort"
        if (com.xmankevin.lightspot.data.llm.translate.TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(text)) return "promptLeak"
        if (q.hasRunawayEnglishContinuation(text)) return "runawayEn"
        if (q.hasRunawayChineseExpansion(source, text)) return "runawayZh"
        if (q.hasLikelyDroppedContent(source, text)) return "dropped"
        if (q.hasMissingSourceEvidence(source, text)) return "missingEvidence"
        if (q.hasIntrusiveCodeSubject(source, text)) return "intrusiveCode"
        if (q.introducesAbsentFamousBrand(source, text)) return "absentBrand"
        if (q.isGrosslyOverlong(source, text)) return "overlong"
        if (q.bodyContainsUnusableParagraph(text)) return "unusableParagraph"
        val guardOk = if (isHtml) {
            TranslationOutputGuard.sanitizeAndValidateHtmlTranslation(text, source) != null
        } else {
            TranslationOutputGuard.sanitizeAndValidatePlainTranslation(text, source) != null
        }
        if (!guardOk) return "outputGuard"
        return null
    }

    /**
     * 单段 HTML 修复：只修「不丢文字」的伤（空标签、缺 `<p>` 开闭、段尾词表 span 串）；
     * 假标签/不平衡一律判废，禁止剥标签把垃圾前缀留进正文。
     */
    fun sanitizeUnitHtml(dest: String): String? {
        var d = dest.trim()
        if (d.isEmpty()) return null
        d = d.replace("<>", "").replace("</>", "")
        d = d.replace(TrailingSpanRun, "").trim()
        // 单元=单段：模型偶发多输出空 <p></p>（结构回声），剥掉；剥完为空则废
        d = d.replace(EmptyParagraph, "").trim()
        if (d.isEmpty()) return null
        for (m in TagFind.findAll(d)) {
            val name = m.groupValues[1].lowercase()
            if (name !in AllowedTags) return null
        }
        // 非 p 块级单元（如 <h3> 标题）：保持原标签，禁止包进 <p>（Jsoup 会把 <p><h3> 拆成
        // 空 p + h3 + 空 p，下游再丢 h3 剩两个空段）。校验其自身标签平衡即可。
        val blockStart = NonPBlockStart.find(d)
        if (blockStart != null) {
            val tag = blockStart.groupValues[1].lowercase()
            val tagOpens = Regex("""<$tag\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(d).count()
            val tagCloses = Regex("""</$tag\s*>""", RegexOption.IGNORE_CASE).findAll(d).count()
            if (tagOpens != tagCloses) return null
            if (POpen.findAll(d).count() != PClose.findAll(d).count()) return null
            return d
        }
        if (!d.startsWith("<p", ignoreCase = true)) d = "<p>$d"
        if (!d.trimEnd().endsWith("</p>", ignoreCase = true)) d = "${d.trimEnd()}</p>"
        val opens = POpen.findAll(d).count()
        val closes = PClose.findAll(d).count()
        if (opens != closes) return null
        return d
    }

    /** 英文照抄：译文可见文本整段包含原文（含仅追加词表 span 的情况）。 */
    fun isVerbatimCopy(source: String, dest: String): Boolean {
        // CJK 源（如译成中文时原文里的中文推广标题）：同文是正确译文，不算照抄
        val srcVisible = visibleText(source)
        if (srcVisible.count { it.code in 0x4E00..0x9FFF } * 2 >= srcVisible.length) return false
        val s = normalizeCopy(source)
        if (s.length < COPY_MIN_SOURCE_VISIBLE) return false
        val d = normalizeCopy(dest)
        if (d.length < COPY_MIN_SOURCE_VISIBLE) return false
        return d == s || d.contains(s)
    }

    /**
     * 语言门：拉丁原文的「译文」仍是拉丁主导（英文复述/缺空格的残破英文回显），
     * 等于没译。逐字照抄由照抄门拦，本门拦改写式英文。
     * 短段（标题/代号）与 CJK 源不触发。
     */
    fun isUntranslatedLatinEcho(source: String, dest: String): Boolean {
        val s = visibleText(source)
        val d = visibleText(dest)
        if (s.length < LANGUAGE_MIN_VISIBLE || d.length < LANGUAGE_MIN_VISIBLE) return false
        fun cjkRatio(t: String): Double =
            t.count { it.code in 0x4E00..0x9FFF }.toDouble() / t.length.coerceAtLeast(1)
        if (cjkRatio(s) >= 0.1) return false
        if (cjkRatio(d) >= 0.1) return false
        // 按拉丁字母占比而非词数：缺空格的残破回显会把多词黏成一个长 token，词数检不出
        val latinLetters = d.count { it in 'A'..'Z' || it in 'a'..'z' }
        return latinLetters.toDouble() / d.length >= 0.6
    }

    /**
     * 覆盖门：译文可见字数低于原文 × 阈值判废。
     * 豁免（凝练但完整的全译不误杀）：以句读收尾 + 句数大致覆盖（英译中允许并句，
     * 1-2 句原文可并成 1 句；多句原文允许并 1 句）+ 字数不低于阈值的 60%。
     * 半截译（结尾无句读像被截断、或字数连 60% 都不到）仍判废。
     */
    fun belowCoverage(source: String, dest: String): Boolean {
        val s = visibleText(source)
        if (s.length < COVERAGE_MIN_SOURCE_VISIBLE) return false
        val d = visibleText(dest)
        if (d.isEmpty()) return true
        val srcCjk = s.count { it.code in 0x4E00..0x9FFF }
        val cjkSource = srcCjk * 2 >= s.length
        val floor = if (cjkSource) CJK_SOURCE_COVERAGE_FLOOR else LATIN_SOURCE_COVERAGE_FLOOR
        if (d.length >= (s.length * floor).toInt()) return false
        if (d.length < (s.length * floor * 0.6).toInt()) return true
        if (!TerminalPunct.containsMatchIn(d)) return true
        // 英文按 .!? 切、中文按 。！？ 切；CJK 源用中文句数器，否则多句原文会被当成一句而误豁免
        val srcSent = if (cjkSource) {
            TranslationChunkQuality.countDestSentences(source)
        } else {
            TranslationChunkQuality.countSourceSentences(source)
        }
        val dstSent = TranslationChunkQuality.countDestSentences(dest)
        val sentenceOk = if (srcSent <= 2) dstSent >= 1 else dstSent >= srcSent - 1
        return !sentenceOk
    }

    private fun normalizeCopy(raw: String): String =
        visibleText(raw).lowercase().filter { it.isLetterOrDigit() }
}
