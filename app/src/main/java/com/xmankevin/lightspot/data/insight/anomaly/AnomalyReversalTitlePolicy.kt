package com.xmankevin.lightspot.data.insight.anomaly

/**
 * 辟谣看的是这篇有没有指出某一条具体说法不实。
 * 「辟谣」两个字修饰机构、栏目、能力时，后面没有被否定的说法，就不算辟谣。
 * 同一条说法才进同一组。联网只检索这条说法，结果自己也要在辟谣这条说法。
 */
object AnomalyReversalTitlePolicy {
    /** 同一条说法（辟谣）或同一件事（反转）的资讯下标。 */
    data class ClaimCluster(
        val claim: String,
        val indices: List<Int>,
    )

    fun claimOf(text: String): String? = claimsOf(text).firstOrNull()

    fun isSubstantiveDebunk(title: String): Boolean = claimOf(title) != null

    fun isReversalOrDebunk(title: String): Boolean {
        if (isSubstantiveDebunk(title)) return true
        return matterOf(title) != null
    }

    /**
     * 这篇反转是在说哪件事。辟谣已经抽成说法的，不再算反转。抽不出事情就不单独成组。
     * 只取紧挨关键词的那一个分句：「撤回对腾龙的收购提案，原计划…」只要「对腾龙的收购提案」。
     */
    fun matterOf(title: String): String? {
        if (title.isBlank() || isSubstantiveDebunk(title)) return null
        val scope = reversalScope(title) ?: return null
        val keyword = REVERSAL_ACTS.firstOrNull { scope.contains(it) } ?: return null
        val at = scope.indexOf(keyword)
        val before = nearestMatter(AnomalyTitlePunctuationPolicy.splitOutside(scope.substring(0, at), CLAUSE_BREAKS).asReversed())
        val after = nearestMatter(AnomalyTitlePunctuationPolicy.splitOutside(scope.substring(at + keyword.length), CLAUSE_BREAKS))
        val cleaned = listOfNotNull(before, after).maxByOrNull { sideWeight(it) } ?: return null
        return AnomalyTitlePunctuationPolicy.takeBalanced(cleaned, MaxCoreChars)
    }

    /**
     * 早报、晚报把多条新闻用斜线或竖线拼在同一标题里。
     * 反转只看带着反转说法的那一条，不把旁边的年终奖、专利算进去。
     */
    internal fun reversalScope(title: String): String? {
        val text = title.trim()
        if (text.isEmpty()) return null
        val parts = text.split(*DIGEST_SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size <= 1) return text
        return parts.firstOrNull { part -> REVERSAL_ACTS.any(part::contains) }
    }

    private fun nearestMatter(clauses: List<String>): String? =
        clauses.asSequence().map(::trimMatter).firstOrNull { it.length >= 4 }

    fun searchQuery(claim: String): String = "${claim.trim()}$DEBUNK_QUERY_SUFFIX"

    /** [searchQuery] 的反向：从辟谣组检索词里取回说法。 */
    fun claimOfSearchQuery(query: String): String = query.removeSuffix(DEBUNK_QUERY_SUFFIX).trim()

    fun sameClaim(left: String, right: String): Boolean {
        val a = left.trim()
        val b = right.trim()
        if (a.length < 4 || b.length < 4) return false
        if (a == b) return true
        val short = if (a.length <= b.length) a else b
        val long = if (a.length <= b.length) b else a
        return short.length >= 6 && long.contains(short)
    }

    fun clusterByClaim(items: List<Pair<Int, String>>): List<ClaimCluster> {
        val clusters = mutableListOf<MutableList<Pair<Int, String>>>()
        for (item in items) {
            val hit = clusters.firstOrNull { sameClaim(it.first().second, item.second) }
            if (hit == null) clusters += mutableListOf(item) else hit += item
        }
        return clusters.map { group ->
            ClaimCluster(
                claim = group.maxBy { it.second.length }.second,
                indices = group.map { it.first },
            )
        }
    }

    fun claimsOf(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val found = LinkedHashSet<String>()
        for (match in LABELED.findAll(text)) {
            if (negated(text, match.range.first)) continue
            normalizeClaim(match.groupValues[1])?.let(found::add)
        }
        for (match in PIYAO.findAll(text)) {
            if (negated(text, match.range.first)) continue
            val after = text.substring(match.range.last + 1).trimStart { it in LEAD_PUNCT }
            if (after.isEmpty() || MODIFIER_HEAD.containsMatchIn(after)) continue
            normalizeClaim(after)?.let(found::add)
        }
        for (match in CIRCULATING.findAll(text)) {
            normalizeClaim(match.groupValues[1])?.let(found::add)
        }
        return found.toList()
    }

    /** 说法只取第一个够长的分句，后面的分句是评论或补充，不是被辟谣的那条说法。引号里面的逗号不断句。 */
    fun normalizeClaim(raw: String): String? =
        AnomalyTitlePunctuationPolicy.splitOutside(raw.trim().replace(CLAIM_LEAD_PUNCT, ""), CLAUSE_BREAKS)
            .asSequence()
            .mapNotNull(::normalizeClaimClause)
            .firstOrNull()

    private fun normalizeClaimClause(raw: String): String? {
        var text = raw.trim()
        text = text.replace(CLAIM_LEAD_PUNCT, "")
        text = text.replace(CLAIM_HEARSAY_HEAD, "")
        text = text.replace(TRAILING_VERDICT, "")
        text = AnomalyTitlePunctuationPolicy.trimEdges(text) { it in LEAD_PUNCT || it == '的' }
        text = text.replace(CLAIM_TAIL, "")
        text = AnomalyTitlePunctuationPolicy.trimEdges(text) { it in LEAD_PUNCT || it == '的' }
        if (text.length < 4) return null
        text = AnomalyTitlePunctuationPolicy.takeBalanced(text, MaxCoreChars)
        if (text.length < 4) return null
        return text
    }

    /** 检索词本身只是反转/辟谣关键词，或只是「辟谣联盟」这类名字，不能单独当命中。 */
    fun isKeywordOnlyNeedle(token: String): Boolean {
        val text = token.trim()
        if (text.isEmpty()) return true
        if (text in AnomalyStatsEngine.REVERSAL_KEYWORDS) return true
        return MODIFIER_ONLY.matches(text)
    }

    private fun negated(text: String, at: Int): Boolean {
        val prefix = text.substring((at - 4).coerceAtLeast(0), at)
        return prefix.contains("尚未") ||
            prefix.contains("还未") ||
            prefix.contains("仍未") ||
            prefix.contains("暂未") ||
            prefix.contains("并未") ||
            prefix.contains("没有") ||
            prefix.contains("不予") ||
            prefix.contains("暂不") ||
            prefix.endsWith("未")
    }

    /** 分句边界。不含空格：「OpenAI 与 Anthropic」里的空格不是断句。 */
    internal val CLAUSE_BREAKS = charArrayOf('，', ',', '。', '！', '!', '？', '?', '；', ';', '：', ':')

    /** 早报标题里并列新闻的分隔。 */
    private val DIGEST_SEPARATORS = arrayOf("/", "／", "｜", "|")

    /** 说法、事情最多留这么多个字。 */
    private const val MaxCoreChars = 24
    private const val DEBUNK_QUERY_SUFFIX = " 辟谣"
    private val CLAIM_LEAD_PUNCT = Regex("^[：:|｜\\s，,、]+")
    private val CLAIM_HEARSAY_HEAD = Regex("^(?:网传|谣传|传闻|传言|有消息称|网友称|所谓)")
    /** 说法后面的「消息、传言」是在指这条说法，不是说法本身：「“200亿欠款”消息不实」的说法是「200亿欠款」。 */
    private val CLAIM_TAIL = Regex("(?:说法|消息|传言|传闻|一事|事件)$")
    private val MATTER_HEAD_FILLER = Regex("^(?:并|被|遭|受|已经|已被|出现|大|严重)+")
    private val MATTER_TAIL_FILLER = Regex("(?:了|的|出现|大|严重|并|被|遭|受)+$")

    private val LEAD_PUNCT = charArrayOf('，', ',', '、', '：', ':', '|', '｜', ' ', '！', '!')

    private val LABELED = Regex("辟谣\\s*[:：|｜]\\s*([^。？?]{4,})")
    private val PIYAO = Regex("辟谣")
    private val CIRCULATING = Regex(
        "(?:网传|谣传|传闻|传言)([^。？?]{4,24}?)(?:并不实|纯属谣言|系谣言|是谣言|是假消息|系假消息|系捏造|不实|假的)",
    )
    private val TRAILING_VERDICT = Regex("(?:并|都|均)?(?:纯属谣言|系谣言|是谣言|是假消息|系假消息|系捏造|不实|假的)$")
    private val MODIFIER_HEAD = Regex(
        "^(?:的)?(?:联盟|平台|中心|栏目|专区|矩阵|工作室|账号|机制|基地|渠道|网站|客户端|公众号|工作站|专班|小组|宣传|活动|行动|能力|技巧|方法|课程|课堂|培训|工作|信息|新闻|报道|文章|视频|师|员|官)",
    )
    private val REVERSAL_ACTS = listOf("误读", "澄清", "更正", "撤回", "否认", "反转", "实为", "并非")
    private val MATTER_PUNCT = charArrayOf('，', ',', '。', '！', '？', '：', ':', '、', '；', ';', ' ')

    private fun sideWeight(side: String): Int {
        val cjk = side.count { it.code in 0x4E00..0x9FFF }
        return if (cjk > 0) cjk else side.count { it.isLetterOrDigit() }
    }

    private fun trimMatter(raw: String): String {
        var text = AnomalyTitlePunctuationPolicy.trimEdges(raw) { it in MATTER_PUNCT }
        repeat(6) {
            val next = AnomalyTitlePunctuationPolicy.trimEdges(
                text.replace(MATTER_HEAD_FILLER, "").replace(MATTER_TAIL_FILLER, ""),
            ) { it in MATTER_PUNCT }
            if (next == text) return text
            text = next
        }
        return text
    }

    private val MODIFIER_ONLY = Regex(
        "辟谣(?:联盟|平台|中心|栏目|专区|矩阵|工作室|账号|机制|基地|渠道|网站|客户端|公众号|工作站|专班|小组|宣传|活动|行动|能力|技巧|方法|课程|课堂|培训|工作)",
    )
}
