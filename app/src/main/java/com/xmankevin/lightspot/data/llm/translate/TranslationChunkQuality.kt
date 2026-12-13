package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.CODE_TOKEN
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.FAMOUS_BRANDS
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.LATIN_CJK_BRAND_PAIRS
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.LATIN_STOP
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.YEAR_TOKEN
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.distinctiveSourceOrgs
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.frequentLatinEvidence
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.latinProperNounTranslated
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.levenshtein
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.midSentenceProperNouns
import com.xmankevin.lightspot.data.llm.translate.TranslationBrandLexicon.repairTargetProperNoun

/**
 * 单段译文可用性：对照该段原文判断，禁止灌水、英文跑飞、译注、明显超长续写拼进整篇。
 */
object TranslationChunkQuality {

    fun isCharRepeatGarbage(text: String): Boolean {
        val s = text.replace(Regex("\\s+"), "")
        if (s.isEmpty()) return false
        val top = s.groupBy { it }.maxByOrNull { it.value.size } ?: return false
        if (top.key.code !in 0x4E00..0x9FFF) return false
        val ratio = top.value.size.toDouble() / s.length.toDouble()
        return if (s.length <= 8) ratio >= 0.75 else ratio >= 0.72
    }

    fun visibleContentCount(text: String): Int {
        val plain = text.replace(Regex("<[^>]+>"), " ")
        return plain.count { ch ->
            ch.isLetterOrDigit() || ch.code in 0x4E00..0x9FFF
        }
    }

    fun isTooShortForSource(source: String, dest: String): Boolean {
        val src = visibleContentCount(source)
        val dst = visibleContentCount(dest)
        if (src < 24) return dst == 0
        return dst < maxOf(4, (src * 0.18).toInt())
    }

    private val EnglishRun = Regex("""[A-Za-z][A-Za-z0-9'%,.\- ]{48,}[.!?]?\s*""")
    private val EvidenceWord = Regex("""[\p{L}\p{N}]+""")

    private fun englishEvidence(text: String): String =
        EvidenceWord.findAll(text)
            .joinToString(" ", prefix = " ", postfix = " ") { it.value.lowercase() }

    /** 中文译文里又接上大段无原文依据的英文。无原文时仍用严格检查。 */
    fun hasRunawayEnglishContinuation(dest: String, source: String = ""): Boolean {
        val cjk = dest.count { it.code in 0x4E00..0x9FFF }
        if (cjk < 12) return false
        // 仅同段连续原词序列可作为证据，且一次出现只能解释一次引用。
        var evidence: String? = null
        for (m in EnglishRun.findAll(dest)) {
            val t = m.value.trim()
            val words = t.split(Regex("\\s+")).filter { it.any { c -> c.isLetter() } }
            if (words.size < 8) continue
            if (source.isBlank()) return true
            val available = evidence ?: englishEvidence(source)
            val quoted = englishEvidence(t)
            val start = available.indexOf(quoted)
            if (start < 0) return true
            evidence = available.replaceRange(start, start + quoted.length, " | ")
        }
        return false
    }

    /**
     * 英文句数（按 .!? 切）。
     * 缩略语（Mr. / U.S. / e.g. 等）的句点不是句界——不切，否则句数虚高，
     * [hasLikelyDroppedContent] 会把「凝练但完整」的译文误判成漏句。
     */
    private val SOURCE_SENTENCE_SPLIT = Regex(
        """(?<!\bMr\.)(?<!\bMs\.)(?<!\bMrs\.)(?<!\bDr\.)(?<!\bProf\.)(?<!\bSr\.)(?<!\bJr\.)(?<!\bSt\.)(?<!\bvs\.)(?<!\betc\.)(?<!\bInc\.)(?<!\bLtd\.)(?<!\bNo\.)(?<!\bFig\.)(?<!\bU\.S\.)(?<!\bU\.K\.)(?<!\be\.g\.)(?<!\bi\.e\.)(?<=[.!?])\s+""",
    )

    fun countSourceSentences(source: String): Int {
        val plain = source.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        if (plain.isEmpty()) return 0
        return plain.split(SOURCE_SENTENCE_SPLIT).count { it.isNotBlank() }.coerceAtLeast(1)
    }

    /** 中文句/段数（。！？ 与空行）。 */
    fun countDestSentences(dest: String): Int {
        val plain = dest.replace(Regex("<[^>]+>"), " ").trim()
        if (plain.isEmpty()) return 0
        val byStop = plain.indices.count { i -> i > 0 && plain[i] in "。！？" && plain[i - 1] !in "。！？" }
        val byPara = plain.split(Regex("""\n{2,}""")).count { it.isNotBlank() }
        return maxOf(byStop, byPara, 1)
    }

    /**
     * 单段译文相对原文句数/段数暴涨（中文灌水续写）。CJK 密度高时字符超长阈值也更紧。
     */
    fun hasRunawayChineseExpansion(source: String, dest: String): Boolean {
        if (dest.isBlank() || source.isBlank()) return false
        val srcSent = countSourceSentences(source)
        val dstSent = countDestSentences(dest)
        if (dstSent > srcSent * 2 + 1) return true
        val srcParas = source.split(Regex("""\n{2,}""")).count { it.isNotBlank() }.coerceAtLeast(1)
        val dstParas = dest.split(Regex("""\n{2,}""")).count { it.isNotBlank() }
        // 单段原文被拆成多段中文时：第二段起常是灌水/自我修正；≥2 段且后续够长即拦
        if (srcParas <= 1 && dstParas >= 2) {
            val parts = dest.split(Regex("""\n{2,}""")).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2 && visibleContentCount(parts.drop(1).joinToString("\n")) >= 20) {
                return true
            }
        }
        return false
    }

    /** 译文相对原文异常膨胀（续写/译注/跑飞）。英→中通常不应显著长于原文。 */
    fun isGrosslyOverlong(source: String, dest: String): Boolean {
        val src = source.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().length
        val dst = dest.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().length
        if (src < 40) {
            // 短标题/代号（LMDh）被写成拒译长文
            return dst > maxOf(src * 4, 28)
        }
        val cjk = dest.count { it.code in 0x4E00..0x9FFF }
        val cjkRatio = cjk.toDouble() / dst.coerceAtLeast(1)
        // 中文信息密度更高：高 CJK 占比时用更紧阈值，避免「字数差不多但多出好几句」漏网
        val limit = if (cjkRatio >= 0.35) {
            (src * 1.15).toInt() + 24
        } else {
            (src * 1.45).toInt() + 40
        }
        return dst > limit
    }

    /** 原文是短标题/代号：译文灌水或拒译后回退原文（LMDh 保持 LMDh）。 */
    fun fallbackTinyHeadingIfBloated(source: String, dest: String): String {
        val src = source.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
        if (src.isEmpty() || visibleContentCount(src) > 12) return dest
        if (src.any { it == '。' || it == '.' || it == '!' || it == '?' }) return dest
        val leak = TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(dest)
        val lostHeading = !dest.contains(src, ignoreCase = true)
        if (dest.isBlank() || isGrosslyOverlong(src, dest) || leak || lostHeading) {
            return src
        }
        return dest
    }

    /**
     * 译文以原文没有的品类代码当主语（Ford 段起手写成 LMH）。
     * 多段时按「最匹配原文段」判断，避免整篇原文后文合法出现同代号而漏检。
     */
    fun hasIntrusiveCodeSubject(source: String, dest: String): Boolean {
        if (visibleContentCount(source) < 48) return false
        val destTrim = dest.trim()
        if (destTrim.isEmpty()) return false
        val srcParas = splitTranslationParagraphs(source)
        val dstParas = splitTranslationParagraphs(destTrim)
        if (srcParas.isEmpty()) return hasIntrusiveCodeSubjectInScope(source, destTrim)
        if (dstParas.size > 1) {
            return dstParas.any { dPara ->
                val scope = bestMatchingSourceParagraph(srcParas, dPara)
                    ?: bestSourceParagraphLackingDestCodes(srcParas, dPara)
                    ?: srcParas.first()
                hasIntrusiveCodeSubjectInScope(scope, dPara)
            }
        }
        val scope = bestMatchingSourceParagraph(srcParas, destTrim)
            ?: bestSourceParagraphLackingDestCodes(srcParas, destTrim)
            ?: srcParas.first()
        return hasIntrusiveCodeSubjectInScope(scope, destTrim)
    }

    private fun hasIntrusiveCodeSubjectInScope(source: String, dest: String): Boolean {
        val destTrim = dest.trim()
        if (destTrim.isEmpty()) return false
        val first = Regex("""^[A-Za-z][A-Za-z0-9-]{1,11}""").find(destTrim)?.value ?: return false
        val isCode = CODE_TOKEN.containsMatchIn(first) ||
            first.equals("LMH", ignoreCase = true) ||
            first.equals("LMDh", ignoreCase = true)
        if (!isCode) return false
        if (source.contains(first, ignoreCase = true)) return false
        val frequent = frequentLatinEvidence(source)
        if (frequent.isNotEmpty()) {
            return frequent.none { dest.contains(it, ignoreCase = true) }
        }
        return distinctiveSourceOrgs(source).take(2).none { dest.contains(it, ignoreCase = true) }
    }

    /**
     * 单段译文相对原文句数偏少且可见内容明显偏短（漏译末句/整段砍半）。
     * 与 [hasRunawayChineseExpansion] 对偶；须同时看句数与字数，降低合法并句误伤。
     *
     * [coverageFloor] 默认 0.55。生成未顶满、明显早停时可略抬高（见 [hasEarlyStopDroppedSentence]），
     * 以免前几句写满、末句被 EOS 砍掉时字数比刚好卡在阈值上。
     */
    fun hasLikelyDroppedContent(
        source: String,
        dest: String,
        coverageFloor: Double = DroppedContentDefaultCoverageFloor,
    ): Boolean {
        if (dest.isBlank() || source.isBlank()) return false
        val srcSent = countSourceSentences(source)
        val dstSent = countDestSentences(dest)
        if (srcSent < 3) return false
        if (dstSent >= srcSent) return false
        val srcV = visibleContentCount(source)
        val dstV = visibleContentCount(dest)
        val floor = coverageFloor.coerceIn(0.40, 0.80)
        return dstSent <= srcSent - 1 && dstV < maxOf(24, (srcV * floor).toInt())
    }

    /**
     * 未顶满 cap、decode 远短于预算，且少句、覆盖不足：EOS 早停漏译。
     * 不把缺专名/串台算进来。
     */
    fun hasEarlyStopDroppedSentence(
        source: String,
        dest: String,
        genLen: Int,
        pieceCap: Int,
        hitCap: Boolean,
    ): Boolean {
        if (hitCap) return false
        if (pieceCap < 96 || genLen < 8) return false
        if (genLen > pieceCap / 3) return false
        return hasLikelyDroppedContent(
            source,
            dest,
            coverageFloor = DroppedContentEarlyStopCoverageFloor,
        )
    }

    const val DroppedContentDefaultCoverageFloor = 0.55
    const val DroppedContentEarlyStopCoverageFloor = 0.62

    /**
     * 句数/字数尚可，但关键事实锚点丢失或被换掉（同年句数胡编、早停丢专名）。
     * 只看年份、段内高频拉丁专名、赛车/品类代码类 token——不绑定单篇文章。
     */
    fun hasMissingSourceEvidence(source: String, dest: String): Boolean {
        if (dest.isBlank() || source.isBlank()) return false
        if (visibleContentCount(source) < 48) return false
        val destLower = dest.lowercase()
        val years = YEAR_TOKEN.findAll(source).map { it.value }.distinct().toList()
        if (years.isNotEmpty()) {
            val hit = years.count { dest.contains(it) }
            // 两个年份都要保住；三个及以上至少约 2/3
            val need = if (years.size <= 2) years.size else (years.size * 2 + 2) / 3
            if (hit < need) return true
        }
        val frequent = frequentLatinEvidence(source)
        if (frequent.isNotEmpty() && frequent.none { destLower.contains(it.lowercase()) }) {
            val cjk = dest.count { it.code in 0x4E00..0x9FFF }
            val cjkRatio = cjk.toDouble() / dest.length.coerceAtLeast(1)
            if (cjkRatio < 0.35) {
                // 译文仍以拉丁为主却丢掉高频专名
                return true
            }
            // 中文为主：若仍保留段内其它拉丁专名（如 Hypercar）却丢掉高频主语（Ford）→ 主语被偷换。
            // 但国家/公司/品牌名在中文译文中本应译出（China→中国、Microsoft→微软），有对应中文即不算丢。
            val top = frequent.first()
            if (!latinProperNounTranslated(top, dest)) {
                val otherSourceLatin = distinctiveSourceOrgs(source)
                    .filter { !it.equals(top, ignoreCase = true) }
                if (otherSourceLatin.any { dest.contains(it, ignoreCase = true) }) {
                    return true
                }
            }
        }
        val codeHits = CODE_TOKEN.findAll(source).map { it.value }.toList()
        if (codeHits.size >= 2) {
            val distinctCodes = codeHits.distinctBy { it.lowercase() }
            if (distinctCodes.none { code ->
                    dest.contains(code, ignoreCase = true) ||
                        dest.contains(code.replace("-", " "), ignoreCase = true) ||
                        dest.contains(code.replace("-", ""), ignoreCase = true)
                }
            ) {
                return true
            }
        }
        if (hasFabricatedAbsentEvidence(source, dest)) return true
        if (hasIntrusiveCodeSubject(source, dest)) return true
        return false
    }

    /**
     * 译文塞进原文没有的拉丁专名/底盘代号，同时丢掉多个原文专名（末段胡编「另一种底盘」）。
     */
    fun hasFabricatedAbsentEvidence(source: String, dest: String): Boolean {
        if (dest.isBlank() || source.isBlank()) return false
        if (visibleContentCount(source) < 80) return false
        val sourceLower = source.lowercase()
        val destLatin = Regex("""\b[A-Z][A-Za-z0-9]{2,}\b""").findAll(dest)
            .map { it.value }
            .distinctBy { it.lowercase() }
            .toList()
        val foreign = destLatin.filter { token ->
            token !in LATIN_STOP &&
                !sourceLower.contains(token.lowercase()) &&
                CODE_TOKEN.find(token) == null // 纯代码另计
        }
        val foreignCodes = CODE_TOKEN.findAll(dest).map { it.value }.distinctBy { it.lowercase() }
            .filter { code ->
                !source.contains(code, ignoreCase = true) &&
                    !source.contains(code.replace("-", " "), ignoreCase = true)
            }
            .toList()
        val fabricated = (foreign + foreignCodes).distinctBy { it.lowercase() }.toList()
        if (fabricated.size < 2) return false
        val sourceAnchors = (
            distinctiveSourceOrgs(source) +
                CODE_TOKEN.findAll(source).map { it.value }.toList() +
                YEAR_TOKEN.findAll(source).map { it.value }.toList()
            ).distinctBy { it.lowercase() }
        val missing = sourceAnchors.count { anchor ->
            !dest.contains(anchor, ignoreCase = true) &&
                !dest.contains(anchor.replace("-", " "), ignoreCase = true)
        }
        return missing >= 2
    }

    fun isUnusable(source: String, dest: String): Boolean {
        val t = dest.trim()
        if (t.isEmpty()) return true
        if (isCharRepeatGarbage(t)) return true
        if (isTooShortForSource(source, t)) return true
        if (TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(t)) return true
        if (hasRunawayEnglishContinuation(t)) return true
        if (hasRunawayChineseExpansion(source, t)) return true
        if (hasLikelyDroppedContent(source, t)) return true
        if (hasMissingSourceEvidence(source, t)) return true
        if (hasIntrusiveCodeSubject(source, t)) return true
        if (introducesAbsentFamousBrand(source, t)) return true
        if (isGrosslyOverlong(source, t)) return true
        return false
    }

    /** 选稿：越小越好。不可用段给大分。 */
    fun selectionBadness(source: String, dest: String): Int {
        if (dest.isBlank()) return 10_000
        if (isCharRepeatGarbage(dest)) return 9_000
        if (TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(dest)) return 8_000
        if (hasRunawayEnglishContinuation(dest)) return 7_500
        if (hasRunawayChineseExpansion(source, dest)) return 7_200
        if (hasLikelyDroppedContent(source, dest)) return 7_100
        if (hasMissingSourceEvidence(source, dest)) return 7_050
        if (hasIntrusiveCodeSubject(source, dest)) return 7_045
        if (hasFabricatedAbsentEvidence(source, dest)) return 7_040
        if (introducesAbsentFamousBrand(source, dest)) return 7_030
        if (isGrosslyOverlong(source, dest)) return 7_000
        if (isTooShortForSource(source, dest)) return 6_000
        var score = 0
        val srcLen = source.replace(Regex("\\s+"), " ").trim().length.coerceAtLeast(1)
        val expected = (srcLen * 0.72).toInt().coerceAtLeast(8)
        score += kotlin.math.abs(dest.length - expected) / 4
        // 句数越接近原文越好
        score += kotlin.math.abs(countDestSentences(dest) - countSourceSentences(source)) * 40
        return score
    }

    /**
     * 灌水续写时按原文句数预算截断，只留前几句（不重试也能止血）。
     */
    fun clipDestToSourceSentenceBudget(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        if (!hasRunawayChineseExpansion(source, dest) && !isGrosslyOverlong(source, dest)) return dest
        val budget = when {
            hasRunawayChineseExpansion(source, dest) -> countSourceSentences(source).coerceAtLeast(1)
            else -> (countSourceSentences(source) + 1).coerceAtLeast(1)
        }
        val units = Regex("""[^。！？\n]+[。！？]?|[^\n]*\n""").findAll(dest).map { it.value }.toList()
        if (units.isEmpty()) return dest
        val kept = ArrayList<String>()
        var sentences = 0
        for (u in units) {
            kept.add(u)
            if (u.contains('。') || u.contains('！') || u.contains('？')) sentences++
            if (sentences >= budget) break
        }
        return kept.joinToString("").trim().ifBlank { dest }
    }

    /**
     * 译文引入了原文没有的知名公司/平台名（小模型常见的串台）。
     * softRepair 会尽量收回；若仍残留则 [isUnusable] 判废重试。
     */
    fun introducesAbsentFamousBrand(source: String, dest: String): Boolean {
        if (dest.isBlank()) return false
        return FAMOUS_BRANDS.any { brand ->
            brand.destHit.containsMatchIn(dest) && brand.sourceAllow.none { needle ->
                source.contains(needle, ignoreCase = true)
            }
        }
    }

    /**
     * 不重试、不改 prompt：把串台名 / 「X 公司」占位尽量收回原文里尚未出现在译文中的拉丁专名。
     * 多专名并列表格段：按与串台名的编辑距离选最近的缺失原文品牌（避免一律收成句首 Ford）。
     */
    fun softRepairAbsentBrandsAndPlaceholders(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        var s = dest
        for (brand in FAMOUS_BRANDS) {
            if (brand.destHit.containsMatchIn(s) &&
                brand.sourceAllow.none { source.contains(it, ignoreCase = true) }
            ) {
                val replacement = bestMissingSourceBrand(source, s, brand.latinHint)
                    ?: repairTargetProperNoun(source)
                    ?: continue
                s = brand.destHit.replace(s, replacement)
            }
        }
        if (PLACEHOLDER_ORG.containsMatchIn(s)) {
            val org = orgForPlaceholder(source, s)
            if (org != null) {
                s = PLACEHOLDER_ORG.replace(s, org)
            }
        }
        s = softRepairUniversalAsCosmos(source, s)
        s = softRepairIntrusiveCodesNotInSource(source, s)
        s = softRepairNearMissLatinProperNouns(source, s)
        s = softRepairLowercaseSourceProperNouns(source, s)
        s = softRepairHypercarMistranslation(source, s)
        s = softRepairPreferCjkBrandWhenAlreadyUsed(source, s)
        s = softRepairStutteredSubject(s)
        s = unifyMixedLatinAndCjkBrandMentions(source, s)
        return s
    }

    /** 「福特 在 福特 在…」类主语口吃：收成单次。 */
    fun softRepairStutteredSubject(dest: String): String {
        if (dest.isBlank()) return dest
        return Regex("""([A-Za-z\u4E00-\u9FFF]{1,16}) 在 \1 在""").replace(dest, "$1 在")
    }

    /**
     * 中文为主的译文里已出现常用中文品牌名时，把残留拉丁形统一成该中文名（Ford/福特 混用）。
     * 仅当两种写法同时出现才改，避免把「刻意保留拉丁专名」的段强行汉化。
     */
    fun softRepairPreferCjkBrandWhenAlreadyUsed(source: String, dest: String): String {
        if (dest.count { it.code in 0x4E00..0x9FFF } < 12) return dest
        var s = dest
        for ((latin, cjk) in LATIN_CJK_BRAND_PAIRS) {
            if (!source.contains(latin, ignoreCase = true) && !source.contains(cjk)) continue
            if (!s.contains(cjk)) continue
            if (!Regex("""\b${Regex.escape(latin)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(s)) continue
            s = Regex("""\b${Regex.escape(latin)}\b""", RegexOption.IGNORE_CASE).replace(s, cjk)
        }
        return s
    }

    /** Hypercar 被译成「超硬车」等近音错字时收回。 */
    fun softRepairHypercarMistranslation(source: String, dest: String): String {
        if (!source.contains("Hypercar", ignoreCase = true) && !source.contains("hypercar")) return dest
        if (!dest.contains("超硬车")) return dest
        return dest.replace("超硬车", "超级跑车")
    }

    /**
     * 译文里夹着原文专名的小写形（「这 hypercar」）：收回原文大小写，避免中英夹杂小写残词。
     * 仅改「全文小写且原文有对应大写专名」的 token，不动本来就全小写的普通英文。
     */
    fun softRepairLowercaseSourceProperNouns(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        if (dest.count { it.code in 0x4E00..0x9FFF } < 2) return dest
        val proper = Regex("""\b[A-Z][A-Za-z0-9]{3,}\b""").findAll(source).map { it.value }.distinct()
        var s = dest
        for (noun in proper) {
            val lower = noun.lowercase()
            if (noun == lower) continue
            if (!s.contains(lower)) continue
            s = Regex("""(?<![A-Za-z0-9])${Regex.escape(lower)}(?![A-Za-z0-9])""")
                .replace(s, noun)
        }
        return s
    }

    /**
     * 译文里残留的原文小写功能词（privately / entered），中文段内删掉。
     */
    fun stripLeftoverLowercaseSourceWords(source: String, dest: String): String {
        if (dest.count { it.code in 0x4E00..0x9FFF } < 12) return dest
        var s = dest
        val leftovers = Regex("""\b[a-z]{4,}\b""").findAll(dest).map { it.value }.distinct()
        for (w in leftovers) {
            if (!source.contains(w)) continue
            s = Regex("""\b${Regex.escape(w)}\b""").replace(s, "")
        }
        return s.replace(Regex("""[ \t]{2,}"""), " ").replace(Regex("""\s+([，。；、])"""), "$1").trim()
    }

    /** 段首孤儿序号（如「2 在 2016」），且该数字不是原文独立数字。 */
    fun stripLeadingOrphanListIndex(source: String, dest: String): String {
        val m = Regex("""^(\d{1,2})\s+""").find(dest) ?: return dest
        val n = m.groupValues[1]
        val sourceNums = Regex("""\b\d+(?:\.\d+)?\b""").findAll(source).map { it.value }.toSet()
        if (n in sourceNums) return dest
        return dest.removeRange(m.range)
    }

    /**
     * 近形数字串台（917→911）：同位数且编辑距离为 1 时收回原文数字。
     * 四位年代同样适用（1969 误成 1968）。
     */
    fun softRepairNearMissNumbers(source: String, dest: String): String {
        val srcNums = Regex("""\b\d{2,4}\b""").findAll(source).map { it.value }.distinct().toList()
        if (srcNums.isEmpty()) return dest
        var s = dest
        val destNums = Regex("""\b\d{2,4}\b""").findAll(s).map { it.value }.distinct().toList()
        for (d in destNums) {
            if (srcNums.any { it == d }) continue
            val best = srcNums
                .filter { it.length == d.length }
                .map { it to levenshtein(it, d) }
                .filter { it.second == 1 }
                .minByOrNull { it.second }
                ?: continue
            s = Regex("""(?<![0-9])${Regex.escape(d)}(?![0-9])""").replace(s, best.first)
        }
        return s
    }

    /**
     * 段内原文没有的品类代码（如把后文 LMH 塞进 Ford 段当主语）：收回当前段缺失的高频专名。
     *
     * **按段对齐**：落库前 [TranslationHelper] 会对整篇正文再 polish；若用整篇原文判断，
     * 后文合法出现的 LMH 会让前文 Ford 段的侵入主语漏修。故对多段译文逐段、对照最匹配的原文段修复。
     * **禁止**在匹配失败时回退「整篇原文」——整篇常含后文合法代号，会导致侵入主语漏修。
     */
    private fun softRepairIntrusiveCodesNotInSource(source: String, dest: String): String {
        val srcParas = splitTranslationParagraphs(source)
        val dstParas = splitTranslationParagraphs(dest)
        if (srcParas.isEmpty()) return dest
        // 替换词池：不含品类代号定义/短标题的原文段，避免从 GTE-Pro 段把侵入 LMH 收成 GTE
        val replacementPool = srcParas
            .filter { sp ->
                val trimmed = sp.trim()
                if (trimmed.length <= 8 && CODE_TOKEN.containsMatchIn(trimmed)) return@filter false
                CODE_TOKEN.findAll(sp).none { m ->
                    looksLikeCategoryCodeDefinitionParagraph(sp, m.value)
                }
            }
            .joinToString("\n")
            .ifBlank { source }
        fun repairPara(dPara: String): String {
            val codes = CODE_TOKEN.findAll(dPara).map { it.value }.distinctBy { it.lowercase() }.toList()
            if (codes.isEmpty()) return dPara
            val preserve = codes.filter { code ->
                looksLikeCategoryCodeDefinitionParagraph(dPara, code) ||
                    isPreservedCodeHeading(dPara, code, srcParas)
            }.map { it.lowercase() }.toSet()
            val scope = bestMatchingSourceParagraph(srcParas, dPara)
                ?: bestSourceParagraphLackingDestCodes(srcParas, dPara)
                ?: srcParas.first()
            return softRepairIntrusiveCodesAgainstSourceScope(
                evidenceScope = scope,
                dest = dPara,
                replacementPool = replacementPool,
                preserveCodesLower = preserve,
            )
        }
        return if (dstParas.size <= 1) repairPara(dest) else dstParas.joinToString("\n") { repairPara(it) }
    }

    /**
     * 品类代号的「定义/规则」段（称为 LMH、LMH 规则允许…）：应对照含该代号的原文段，
     * 不能按「缺代号」对齐到 Ford 段把合法 LMH 收成 Ford。
     */
    private fun looksLikeCategoryCodeDefinitionParagraph(destPara: String, code: String): Boolean {
        val escaped = Regex.escape(code)
        if (Regex("""称为\s*["「]?$escaped|叫作\s*["「]?$escaped|referred to as\s+$escaped""", RegexOption.IGNORE_CASE)
                .containsMatchIn(destPara)
        ) {
            return true
        }
        if (Regex("""(?i)$escaped\s*规则|(?i)rules?\s+(?:allow|permit)|(?i)the\s+$escaped\s+rules""")
                .containsMatchIn(destPara)
        ) {
            return true
        }
        return false
    }

    /** 原文有独立短标题「LMDh」时，译文段首同名标题保留，勿收成车企名。 */
    private fun isPreservedCodeHeading(destPara: String, code: String, srcParas: List<String>): Boolean {
        val hasSrcHeading = srcParas.any { it.trim().equals(code, ignoreCase = true) }
        if (!hasSrcHeading) return false
        val trimmed = destPara.trim()
        if (trimmed.equals(code, ignoreCase = true)) return true
        return trimmed.startsWith(code, ignoreCase = true) &&
            (trimmed.length == code.length || trimmed[code.length].isWhitespace())
    }

    /**
     * @param evidenceScope 判断代号是否「侵入」（该段原文证据里没有才修）
     * @param replacementPool 替换词只从非定义段取（通常是车企主语段），禁止从 GTE/Hypercar 段取
     * @param preserveCodesLower 段内合法定义/标题代号，不替换
     */
    private fun softRepairIntrusiveCodesAgainstSourceScope(
        evidenceScope: String,
        dest: String,
        replacementPool: String,
        preserveCodesLower: Set<String> = emptySet(),
    ): String {
        val intrusive = CODE_TOKEN.findAll(dest).map { it.value }.distinctBy { it.lowercase() }
            .filter { code ->
                code.lowercase() !in preserveCodesLower &&
                    !evidenceScope.contains(code, ignoreCase = true) &&
                    !evidenceScope.contains(code.replace("-", " "), ignoreCase = true)
            }
            .toList()
        if (intrusive.isEmpty()) return dest
        val frequentMissing = frequentLatinEvidence(replacementPool)
            .filter { !dest.contains(it, ignoreCase = true) }
        val replacement = frequentMissing.firstOrNull()
            ?: bestMissingSourceBrand(replacementPool, dest, null)
            ?: repairTargetProperNoun(replacementPool)
            ?: return dest
        var s = dest
        for (code in intrusive) {
            s = Regex("""(?<![A-Za-z0-9])${Regex.escape(code)}(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
                .replace(s, replacement)
        }
        return s
    }

    private fun splitTranslationParagraphs(text: String): List<String> =
        text.split(Regex("""\n+""")).map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * 用年份/数字/共有代号给译文段找最像的原文段（整篇 polish 时避免串段证据）。
     */
    private fun bestMatchingSourceParagraph(srcParas: List<String>, destPara: String): String? {
        if (srcParas.size == 1) return srcParas[0]
        val destNums = Regex("""\b\d{2,4}\b""").findAll(destPara).map { it.value }.toSet()
        // 注意：不要用「共有品类代号」加分。译文把 Ford 段写成 LMH 主语时，会错误对齐到后文
        // 合法含 LMH 的段落，导致侵入代号漏修。
        var best: String? = null
        var bestScore = 0
        for (sp in srcParas) {
            var score = 0
            for (n in destNums) {
                if (sp.contains(n)) score += 4
            }
            val srcV = visibleContentCount(sp).coerceAtLeast(1)
            val dstV = visibleContentCount(destPara).coerceAtLeast(1)
            val ratio = dstV.toDouble() / srcV.toDouble()
            if (ratio in 0.35..2.8) score += 1
            if (score > bestScore) {
                bestScore = score
                best = sp
            }
        }
        val need = if (destNums.isNotEmpty()) 4 else 1
        return if (bestScore >= need) best else null
    }

    /**
     * 匹配失败时：优先选「不含译文侵入代号」的原文段，避免整篇后文合法 LMH 毒化 Ford 段。
     */
    private fun bestSourceParagraphLackingDestCodes(srcParas: List<String>, destPara: String): String? {
        val destCodes = CODE_TOKEN.findAll(destPara).map { it.value }.distinctBy { it.lowercase() }.toList()
        if (destCodes.isEmpty()) return null
        val candidates = srcParas.filter { sp ->
            destCodes.none { code ->
                sp.contains(code, ignoreCase = true) ||
                    sp.contains(code.replace("-", " "), ignoreCase = true)
            }
        }
        if (candidates.isEmpty()) return null
        return bestMatchingSourceParagraph(candidates, destPara)
            ?: candidates.maxByOrNull { visibleContentCount(it) }
    }

    /**
     * 品类代号被截短（GTE-Pro → GT 组别）时收回原文代号，便于链接几何回填命中。
     */
    fun softRepairTruncatedCategoryCodes(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        var s = dest
        val srcCodes = CODE_TOKEN.findAll(source).map { it.value }.distinctBy { it.lowercase() }
        for (code in srcCodes) {
            if (s.contains(code, ignoreCase = true)) continue
            if (s.contains(code.replace("-", " "), ignoreCase = true)) continue
            if (s.contains(code.replace("-", ""), ignoreCase = true)) continue
            // GTE-Pro / GTEPro → 译文只剩 GT + 组别/类别
            val compact = code.replace("-", "")
            if (compact.length >= 4 && compact.startsWith("GT", ignoreCase = true)) {
                val shortStem = compact.take(2) // GT
                if (Regex("""(?i)\b${Regex.escape(shortStem)}\b\s*(组别|类别|组|級別|級)""")
                        .containsMatchIn(s) &&
                    !s.contains("GTE", ignoreCase = true)
                ) {
                    s = Regex("""(?i)\b${Regex.escape(shortStem)}\b(?=\s*(组别|类别|组|級別|級))""")
                        .replace(s, code)
                }
            }
        }
        return s
    }

    /**
     * 「50 years」译成「五周年」漏掉「十」：有原文 50/fifty 时收回「五十周年」。
     */
    fun softRepairFiftyYearsAsFifthAnniversary(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        val hasFifty = Regex("""\b50\s*years?\b|\bfifty\s*years?\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(source)
        if (!hasFifty) return dest
        if (!dest.contains("五周年") || dest.contains("五十周年")) return dest
        return dest.replace("五周年", "五十周年")
    }

    /**
     * 译文出现原文没有的近形拉丁专名（Valkyrie→Valhalla）：收回原文形。
     * 要求同前缀且编辑距离可控，避免误伤无关专名。
     */
    private fun softRepairNearMissLatinProperNouns(source: String, dest: String): String {
        val sourceNouns = Regex("""\b[A-Z][A-Za-z]{5,}\b""").findAll(source).map { it.value }.distinct().toList()
        if (sourceNouns.isEmpty()) return dest
        var s = dest
        val destNouns = Regex("""\b[A-Z][A-Za-z]{5,}\b""").findAll(s).map { it.value }.distinct().toList()
        for (d in destNouns) {
            if (sourceNouns.any { it.equals(d, ignoreCase = true) }) continue
            if (d in LATIN_STOP) continue
            val best = sourceNouns
                .filter { it.take(3).equals(d.take(3), ignoreCase = true) }
                .map { it to levenshtein(it.lowercase(), d.lowercase()) }
                .filter { (src, dist) ->
                    val maxLen = maxOf(src.length, d.length)
                    dist in 1..maxOf(4, (maxLen + 2) / 2)
                }
                .minByOrNull { it.second }
                ?: continue
            s = Regex("""\b${Regex.escape(d)}\b""").replace(s, best.first)
        }
        return s
    }

    private fun bestMissingSourceBrand(source: String, dest: String, latinHint: String?): String? {
        val missing = distinctiveSourceOrgs(source).filter { org ->
            !dest.contains(org, ignoreCase = true)
        }
        if (missing.isEmpty()) return null
        if (latinHint.isNullOrBlank()) return missing.first()
        val ranked = missing.map { it to levenshtein(it.lowercase(), latinHint.lowercase()) }
        val best = ranked.minByOrNull { it.second } ?: return missing.first()
        // 距离过大时回退段内最高频缺失专名（避免 Blockbuster→Comcast）
        val threshold = maxOf(6, (latinHint.length + 1) / 2)
        return if (best.second <= threshold) best.first else missing.first()
    }

    private val PLACEHOLDER_ORG = Regex("""X\s*公司|某(?:家)?公司""")

    /**
     * 机构名里的 Universal 被译成「宇宙」（与 universe 无关）。按原文 *Universal 收回，不绑定某一家公司。
     */
    private fun softRepairUniversalAsCosmos(source: String, dest: String): String {
        if (!dest.contains("宇宙")) return dest
        if (Regex("""\b(universe|cosmos|astronomy|galaxy)\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
            return dest
        }
        val sourced = Regex("""\b([A-Z][A-Za-z]{1,24})Universal\b|\b([A-Z][A-Za-z]{1,24})\s+Universal\b""")
            .findAll(source)
            .map { it.groupValues[1].ifBlank { it.groupValues[2] } + "Universal" }
            .distinct()
            .toList()
        if (sourced.isEmpty()) return dest
        var s = dest
        val gloss = Regex("""([A-Z]{2,}|[A-Z][a-z]+)\s*(?:环球\s*)?宇宙""")
        s = gloss.replace(s) { m ->
            val prefix = m.groupValues[1]
            sourced.firstOrNull { it.startsWith(prefix, ignoreCase = true) } ?: m.value
        }
        return s
    }

    /**
     * 原文高频拉丁专名已在译文出现时：把专名槽里的低频中文异写统一回该拉丁形。
     * 不维护某品牌中文别名表。译文完全没用拉丁形（纯中文译法）则不改。
     * 原文还有别的专名在译文里只剩中文写法（人名特特、黄仁勋）时，专名槽里的中文分不清归谁，不改。
     */
    private fun unifyMixedLatinAndCjkBrandMentions(source: String, dest: String): String {
        val latin = distinctiveSourceOrgs(source).firstOrNull { brand ->
            Regex("""\b${Regex.escape(brand)}\b""").findAll(source).count() >= 2 &&
                dest.contains(brand, ignoreCase = true)
        } ?: return dest
        val othersRenderedInCjk = midSentenceProperNouns(source).any { noun ->
            !noun.equals(latin, ignoreCase = true) &&
                !dest.contains(noun, ignoreCase = true) &&
                !latinProperNounTranslated(noun, dest)
        }
        if (othersRenderedInCjk) return dest
        var s = dest
        for (alias in cjkEntityAliasesCompetingWith(s)) {
            if (!alias.equals(latin, ignoreCase = true)) {
                s = s.replace(alias, latin)
            }
        }
        return s
    }

    /** 句首 / 因果 / 「在X在」等专名槽上的 2–4 字中文。 */
    private val CJK_ENTITY_SLOT = Regex(
        """(?:^|[。！？\n]|因为)([\u4E00-\u9FFF]{2,4})(?=在|还|也|必须|此前|现在|的上一|的前|（|\(|集团|影业|影视|的盈利)""" +
            """|在([\u4E00-\u9FFF]{2,4})(?=在)""",
    )

    private val CJK_NEWS_STOP = setOf(
        "流媒体", "订阅", "用户", "广告", "价格", "套餐", "计划", "季度", "投资者",
        "公司", "协议", "比赛", "内容", "节目", "盈利", "收入", "增长", "服务",
        "调整", "直播", "通话", "纪要", "记录", "标准", "高级", "选择", "目前",
        "现在", "此前", "去年", "今年", "每月", "每年", "该服", "该公", "此外",
        "然而", "但是", "第二", "第一", "第三", "第四", "大型", "持续",
    )

    private fun cjkEntityAliasesCompetingWith(dest: String): List<String> =
        CJK_ENTITY_SLOT.findAll(dest)
            .mapNotNull { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() } }
            .filter { it !in CJK_NEWS_STOP }
            .distinct()
            .toList()

    private fun orgForPlaceholder(source: String, dest: String): String? {
        if (Regex("""首席财务|CFO""").containsMatchIn(dest)) {
            Regex("""([A-Z][A-Za-z]{2,})\s+CFO""", RegexOption.IGNORE_CASE)
                .find(source)?.groupValues?.get(1)?.let { return it }
        }
        if (Regex("""首席执行|联席|CEO""").containsMatchIn(dest)) {
            Regex("""([A-Z][A-Za-z]{2,})\s+co-CEO|([A-Z][A-Za-z]{2,})\s+CEO""", RegexOption.IGNORE_CASE)
                .find(source)?.let { m ->
                    return m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { null }
                }
        }
        val product = repairTargetProperNoun(source)
        return distinctiveSourceOrgs(source).firstOrNull { it != product }
            ?: product
    }

    fun bodyContainsUnusableParagraph(sanitizedBody: String): Boolean {
        val parts = sanitizedBody.split(Regex("(?:\\r?\\n){1,}")).map { it.trim() }.filter { it.isNotEmpty() }
        return parts.any { p ->
            isCharRepeatGarbage(p) ||
                hasRunawayEnglishContinuation(p) ||
                TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(p)
        }
    }
}
