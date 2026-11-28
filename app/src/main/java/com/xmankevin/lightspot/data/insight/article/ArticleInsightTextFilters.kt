package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.json.asArrayOrNull
import com.xmankevin.lightspot.data.json.asPrimitiveOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.insight.store.isNearDuplicateInsightText
/**
 * 首页资讯卡等**合并预览**的长度上限（按 [String.length] 计），用于 [truncateInsightTextToMaxChars]（可带「…」以适配列表宽度）。
 */
const val INSIGHT_DISPLAY_MAX_NON_TAG_CHARS = 100

/**
 * 文章页 AI 速览「速览正文」[ArticleInsight.narrativeBody] 的**生成目标字数**（按 [String.length] 计，含标点）。
 * **仅**用于写入模型提示词；**不在**客户端对正文做截断、句界裁剪或补「…」——须在目标字数内由生成阶段一次写完。
 * AI 收藏 [FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS] 与之对齐（云/端一致）。
 */
const val ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS = 200

/** AI 收藏一句话 summary 的生成目标字数，与 [ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS] 一致。 */
const val FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS = ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS

/** 写入 prompt 的底线字数；不足此数仍收下，不拒收。 */
const val FAVORITE_ONE_LINE_SUMMARY_MIN_CHARS = 100

/**
 * 端侧「收藏 summary+tags」JSON 的 max_new_tokens（须容纳 [FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS] 与 tags 结构；
 * 过小易截断在未闭合 `}`）。
 */
const val FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS = 320

/**
 * AI 速览 JSON 输出 max_new_tokens（云/端一致；须容纳 narrativeBody≤[ARTICLE_INSIGHT_NARRATIVE_MAX_CHARS] 与其余字段）。
 */
const val ARTICLE_INSIGHT_JSON_MAX_NEW_TOKENS = 384
/**
 * 首页/列表「速览结论」[ArticleInsight.quickConclusion] 的**生成目标字数**（按 [String.length] 计，含标点）。
 * 云/端 AI 速览 prompt 与标题回退、去重替代句均引用本常量。
 */
const val ARTICLE_INSIGHT_QUICK_CONCLUSION_MAX_CHARS = 50
/**
 * 将一段速览合并预览截断至不超过 [maxChars]（超出时末尾加「…」）。用于 [buildFeedAiPreviewPlainText] 等列表场景，不用于文章页完整卡片。
 */
fun truncateInsightTextToMaxChars(text: String, maxChars: Int = INSIGHT_DISPLAY_MAX_NON_TAG_CHARS): String {
    val t = text.trim()
    if (t.isEmpty() || maxChars <= 0) return ""
    if (t.length <= maxChars) return t
    return t.take(maxChars - 1).trimEnd() + "⋯"
}
/**
 * 多条分点按顺序累计字符数，总长度不超过 [maxChars]；超出时对当前条截断并加「…」，后续条丢弃。
 * 文章页 AI 速览已改为展示完整分点，不再调用本函数；保留供测试或将来需硬性上限的列表场景。
 */
fun limitInsightTextLinesToMaxChars(lines: List<String>, maxChars: Int = INSIGHT_DISPLAY_MAX_NON_TAG_CHARS): List<String> {
    if (lines.isEmpty() || maxChars <= 0) return emptyList()
    var remaining = maxChars
    val out = mutableListOf<String>()
    for (raw in lines) {
        if (remaining <= 0) break
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.length <= remaining) {
            out.add(line)
            remaining -= line.length
        } else {
            val takeLen = (remaining - 1).coerceAtLeast(0)
            if (takeLen == 0) break
            val cut = line.take(takeLen).trimEnd()
            out.add(if (cut.isEmpty()) "⋯" else "$cut⋯")
            break
        }
    }
    return out
}
/**
 * 将模型在 JSON 内误用弯引号、BOM 等归一成可解析的 ASCII 引号（仅用于 [sanitizeInsightNarrativeForDisplay] 的救回路径）。
 */
private fun normalizeJsonLikeQuotes(s: String): String =
    s.replace('\uFEFF', ' ')
        .replace('\u201c', '"')
        .replace('\u201d', '"')
        .replace('\u2018', '\'')
        .replace('\u2019', '\'')
private fun Char.isJsonHexChar(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
/**
 * 从可能非严格 JSON 的文本中，按 `"key": "` 后扫描转义，读出字符串值（用于 narrativeBody 救回）。
 */
private fun extractJsonStringValueForKeyLoose(text: String, key: String): String? {
    val needle = Regex("\"$key\"\\s*:\\s*\"")
    val m = needle.find(text) ?: return null
    var i = m.range.last + 1
    val sb = StringBuilder()
    var escape = false
    while (i < text.length) {
        val c = text[i]
        if (escape) {
            when (c) {
                'n' -> sb.append('\n')
                'r' -> sb.append('\r')
                't' -> sb.append('\t')
                'b' -> sb.append('\b')
                'u' -> {
                    if (i + 4 < text.length) {
                        val hex = text.substring(i + 1, i + 5)
                        if (hex.length == 4 && hex.all { it.isJsonHexChar() }) {
                            sb.append(hex.toInt(16).toChar())
                            i += 5
                            escape = false
                            continue
                        }
                    }
                    sb.append('u')
                }
                else -> sb.append(c)
            }
            escape = false
            i++
            continue
        }
        if (c == '\\') {
            escape = true
            i++
            continue
        }
        if (c == '"') {
            return sb.toString()
        }
        sb.append(c)
        i++
    }
    return null
}
/**
 * 模型偶发把 markdown 代码围栏或整段 JSON 写进 [ArticleInsight.narrativeBody]；展示前剥离并尽量恢复 `narrativeBody` 字段内的纯文本。
 */
fun sanitizeInsightNarrativeForDisplay(raw: String): String {
    var t = raw.trim()
    if (t.isBlank()) return ""
    t = t.replace(Regex("^```(?:json|JSON)?\\s*"), "").trim()
    t = t.replace(Regex("\\s*```\\s*$"), "").trim()
    if (t.startsWith("{") && t.contains("narrativeBody")) {
        val normalized = normalizeJsonLikeQuotes(t)
        val recoveredObj = runCatching {
            parseJsonObjectOrNull(normalized)?.get("narrativeBody").asStringOrNull()?.trim()
        }.getOrNull()
        if (!recoveredObj.isNullOrBlank()) {
            t = recoveredObj
        } else {
            val fromLoose = extractJsonStringValueForKeyLoose(normalized, "narrativeBody")?.trim()
            if (!fromLoose.isNullOrBlank()) {
                t = fromLoose
            }
        }
        // 若 narrative 字段里又套了一层 JSON 字符串
        if (t.startsWith("{") && t.contains("narrativeBody")) {
            val inner = runCatching {
                parseJsonObjectOrNull(normalizeJsonLikeQuotes(t))?.get("narrativeBody").asStringOrNull()?.trim()
            }.getOrNull()
                ?: extractJsonStringValueForKeyLoose(normalizeJsonLikeQuotes(t), "narrativeBody")?.trim()
            if (!inner.isNullOrBlank()) t = inner
        }
    }
    // 整段被当成正文且仍带 JSON 尾巴时，剥掉 , "estimatedReadMinutes" 等残留
    if (t.length > 20 && t.contains("estimatedReadMinutes") && t.contains("narrativeBody")) {
        val cut = t.indexOf(",\"estimatedReadMinutes\"")
        if (cut > 0) t = t.substring(0, cut)
        else {
            val cut2 = t.indexOf(", \"estimatedReadMinutes\"")
            if (cut2 > 0) t = t.substring(0, cut2)
        }
    }
    return t.replace(Regex("[\r\n]+"), " ").replace(Regex("\\s+"), " ").trim()
}
/**
 * 判断是否为 AI 速览 JSON/markdown 泄漏行（不应作为要点或一句话展示）。
 * 用于 [com.xmankevin.lightspot.data.llm.articleinsight.ArticleInsightRunner.generateArticleInsight] 在解析失败时过滤 [normalizeLines] 回退。
 */
fun isInsightArtifactLine(line: String): Boolean {
    val t = line.trim().trimEnd('。', '．', '.', '；', ';', '…')
    if (t.isEmpty()) return true
    if (t.startsWith("```")) return true
    if (t in setOf("{", "}", "[", "]", ",")) return true
    if (Regex("""^"[^"]+"\s*:\s*""").containsMatchIn(t)) return true
    if (Regex("""^[a-zA-Z_][a-zA-Z0-9_]*\s*:\s*""").containsMatchIn(t)) return true
    // 整段是合法 JSON 但**只有** contentLength / estimated 等元字段、无有效 narrative/quick/keyPoints 时，勿当一句话/要点。
    if (t.startsWith("{") && t.length < 500) {
        val obj = parseJsonObjectOrNull(t)
        if (obj != null) {
            val nb = obj["narrativeBody"].asStringOrNull()?.trim().orEmpty()
            val qc = obj["quickConclusion"].asStringOrNull()?.trim().orEmpty()
            val kps = obj["keyPoints"].asArrayOrNull()
            val hasKp = kps != null && kps.any { e -> e.asPrimitiveOrNull()?.content?.trim()?.isNotBlank() == true }
            if (nb.isEmpty() && qc.isEmpty() && !hasKp) {
                return true
            }
        }
    }
    return false
}
/**
 * 弯引号与 ASCII 直引号混用时的不成对；用于 [isLowQualityInsightKeyPointLine]（端侧常漏闭引号）。
 */
internal fun hasUnbalancedInsightLineQuotes(s: String): Boolean {
    val t = s.trim()
    if (t.count { it == '"' } % 2 != 0) return true
    val o = t.count { it == '\u201c' }
    val c = t.count { it == '\u201d' }
    if (o != c) return true
    return false
}
/**
 * 全英文、以英文句末标点（. ! ?）收束、词数与字母占比正常时视为「完整可用要点」，不当作截断碎片丢弃。
 * 可带句末闭合直引号/弯引号。仍须由 [isLowQualityInsightKeyPointLine] 在 [ContentOutputGuard.looksLikeGarbageText] 之后调用。
 */
internal fun looksLikePlausibleCompleteEnglishKeyPoint(s: String): Boolean {
    val full = s.trim()
    if (full.length < 12) return false
    if (full.any { it in '\u4e00'..'\u9fff' }) return false
    var t = full
    // `... said "done."` — strip closing quotes so the terminal is . ! or ?
    while (t.isNotEmpty() && (t.last() == '"' || t.last() == '\u201d' || t.last() == '\u201c')) {
        t = t.dropLast(1).trimEnd()
    }
    if (t.isEmpty() || t.last() !in ".!?") return false
    val body = t.dropLast(1).trim()
    if (body.isEmpty()) return false
    val words = body
        .split(Regex("""\s+"""))
        .map { w -> w.trim { c -> c == '\'' || c == '’' || c == '"' } }
        .filter { w -> w.any { c -> c.isLetter() } }
    if (words.size < 3) return false
    val letters = full.count { it.isLetter() }
    if (letters * 2 < full.length) return false
    if (!full.any { c -> c.lowercaseChar() in "aeiouy" }) return false
    if (full.count { c -> c in '0'..'9' } * 2 > full.length) return false
    return true
}

/**
 * 端侧 JSON 被截断或混排英文时，要点行常为半句/异常短行；入库存及展示前过滤，避免 `•` 下列出无意义碎片。
 */
fun isLowQualityInsightKeyPointLine(line: String): Boolean {
    val t = line.trim().trimStart('•', '-', '–', '—', '·', '*', '＊').trim()
    if (t.isEmpty() || t.length < 2) return true
    if (ContentOutputGuard.looksLikeGarbageText(t)) return true
    if (isInsightArtifactLine(t)) return true
    if (hasUnbalancedInsightLineQuotes(t)) return true
    if (looksLikePlausibleCompleteEnglishKeyPoint(t)) return false
    val cjkCount = t.count { it in '\u4e00'..'\u9fff' }
    if (2 * cjkCount < t.length && cjkCount < 2) {
        if (t.length in 4..64 && t.last().isLetterOrDigit()) {
            return true
        }
    }
    // 拉丁文为主却以中文「。」收尾（长句原 max 80 会漏网，如 "nest` + 。)
    if (t.endsWith('。') && t.length in 4..400) {
        val body = t.dropLast(1)
        if (body.isNotEmpty() && body.count { it in '\u4e00'..'\u9fff' } == 0 && body.any { it.isLetter() }) {
            return true
        }
    }
    return false
}

/**
 * 判断 AI 速览中单句是否属于「无新信息 / 无实质变化」类表述，用于合并叙述与首页预览时不再展示。
 */
fun shouldSuppressInsightSentence(text: String): Boolean {
    val t = text.trim()
    if (t.isBlank()) return true
    // 端侧推理异常时常见整句刷屏感叹号，避免当正文展示
    if (t.length >= 4 && t.count { it == '!' } * 4 >= t.length) return true
    val compact = t.lowercase()
        .replace(Regex("[\\s，,。！？!?:：；;、“”\"'‘’（）()【】]"), "")
    val patterns = listOf(
        "暂无显著", "暂无明显", "暂无变化", "暂无实质", "暂无冲突", "暂无新信", "暂无重要",
        "无显著变化", "无明显变化", "无实质变化", "无重要变化", "无新信息", "无新变化",
        "基本一致", "基本不变", "变化不大", "变化有限", "变化不明显",
        "相较近期同源报道暂无", "相较近期暂无", "相较近期无", "同源报道暂无",
        "暂无显著冲突", "无显著冲突", "冲突不明显",
        "信息基本一致", "口径基本一致", "结论基本一致",
        "暂无显著差异", "差异不明显", "与近期相比暂无"
    )
    if (patterns.any { t.contains(it) }) return true
    if (Regex("暂无[^。！？]{0,8}[变化冲突差异]").containsMatchIn(t)) return true
    if (compact == "暂无" || compact.startsWith("暂无。")) return true
    // 模型或兜底套用了「相较列表…补充『signal』」，但 signal 为导语碎片/短技术词等
    if ((t.contains("相较列表") || t.contains("相较已收藏")) && t.contains("补充「")) {
        val inner = Regex("""补充「([^」]+)」""").find(t)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (inner.isNotBlank() && isChangeSummaryQuotedFragmentGarbage(inner)) return true
    }
    return false
}

/**
 * AI 速览「相对列表/收藏」增量句：模型常把无关稿硬比；整句抑制时与 [shouldSuppressInsightSentence] 联用。
 */
fun shouldSuppressChangeSummaryLine(text: String): Boolean {
    val t = text.trim()
    if (t.isBlank()) return true
    if (shouldSuppressInsightSentence(t)) return true
    if (Regex("""《《""").containsMatchIn(t)) return true
    return false
}

/** AI 速览「为什么现在看」中的无信息套话（与真实关注数据无关），展示与合并时丢弃。 */
fun shouldSuppressGenericRelevanceReason(text: String): Boolean {
    val t = text.trim()
    if (t.isBlank()) return true
    if (t.contains("阅读轨迹")) return true
    if (t.contains("结合你当前关注") && t.contains("标签")) return true
    if (t.contains("可结合你在关注")) return true
    if (t.contains("关注主题与标签下")) return true
    if (t.contains("判断优先级") && (t.contains("轨迹") || t.contains("结合"))) return true
    // 模型/兜底曾输出的「配置匹配」内部说明，对用户无阅读价值
    if (t.contains("未命中") && (t.contains("主题") || t.contains("标签") || t.contains("配置"))) return true
    if (t.contains("标题与摘要") && t.contains("未命中")) return true
    if (t.contains("关注的主题相关") || t.contains("关注的标签相关")) return true
    if (t.contains("命中你关注")) return true
    if (t.contains("阅读兴趣") && (t.contains("符合") || t.contains("契合"))) return true
    return false
}

/**
 * 模型输出的「弱相关」套话：宁可整句不展示，也不要在 AI 速览里凑一条弱相关。
 */
fun shouldSuppressWeakRelevanceReason(text: String): Boolean {
    val t = text.trim()
    if (t.isBlank()) return true
    val weakFragments = listOf(
        "弱相关", "弱联系", "弱关联", "稍弱", "相关性弱", "相关性较弱", "相关性一般", "相关性有限",
        "不强相关", "非强相关", "非直接相关", "间接相关",
        "可能相关", "或许相关", "也许相关", "未必相关", "不一定相关",
        "难说", "不好说", "说不准", "略有交集", "略有涉及", "一定程度上", "某种程度",
        "大体上相关", "大致相关", "表面相关", "看似相关", "貌似相关", "似乎相关",
        "从阅读价值", "仍可一读", "亦可作为", "泛化", "不够直接", "不够强", "关联模糊",
        "聊胜于无", "待验证", "若说相关", "若论相关性", "不太相关", "不算强相关",
        "谈不上强", "难称强相关", "难以称为强相关", "参考意义有限", "价值有限",
        "弱于", "弱耦合", "稍有关联", "些许关联", "轻微相关", "勉强相关",
        "关系不大", "关联不强", "关联有限", "偏弱",
    )
    if (weakFragments.any { t.contains(it) }) return true
    if (Regex("""弱[、，,与和或]""").containsMatchIn(t)) return true
    return false
}

/**
 * 相关性句须**字面包含**读者已配置的某一标签或主题名（非泛词或 ≥4 字），否则视为无法核验的弱相关。
 */
fun isStrongArticleInsightRelevanceReason(
    text: String,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
): Boolean {
    val t = text.trim()
    if (t.isBlank()) return false
    val anchors = buildList {
        addAll(tagToTopic.keys.map { it.trim() }.filter { it.length >= 2 })
        addAll(tagToTopic.values.map { it.trim() }.filter { it.length >= 2 })
        addAll(customTopics.map { it.trim() }.filter { it.length >= 2 })
    }.distinct().sortedByDescending { it.length }
    if (anchors.isEmpty()) return false
    for (a in anchors) {
        val asciiLetters = a.any { it in 'A'..'Z' || it in 'a'..'z' }
        val hit = if (asciiLetters) {
            t.contains(a, ignoreCase = true)
        } else {
            t.contains(a)
        }
        if (!hit) continue
        if (isLowSpecificityInsightTerm(a) && a.length < 4) continue
        return true
    }
    return false
}

/**
 * AI 速览是否展示「为什么现在看」相关性句：须同时通过弱相关/空话过滤，且含用户配置锚点原词。
 */
fun shouldDisplayArticleInsightRelevanceReason(
    text: String,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
): Boolean {
    val t = text.trim()
    if (t.isBlank()) return false
    if (shouldSuppressInsightSentence(t)) return false
    if (shouldSuppressGenericRelevanceReason(t)) return false
    if (shouldSuppressWeakRelevanceReason(t)) return false
    if (tagToTopic.isEmpty() && customTopics.isEmpty()) return false
    return isStrongArticleInsightRelevanceReason(t, tagToTopic, customTopics)
}

private fun stripInsightTerminalPunctuation(text: String): String =
    text.trim().trimEnd('。', '！', '？', '；', ';', '…')

private fun ensureInsightTerminalPunctuation(text: String): String {
    val t = text.trim()
    if (t.isBlank()) return ""
    return when {
        t.endsWith("。") || t.endsWith("！") || t.endsWith("？") || t.endsWith("…") || t.endsWith("⋯") -> t
        else -> "$t。"
    }
}

private fun addInsightPreviewClause(clauses: MutableList<String>, text: String) {
    val trimmed = text.trim()
    if (trimmed.isBlank()) return
    if (clauses.any { isNearDuplicateInsightText(it, trimmed) }) return
    clauses += stripInsightTerminalPunctuation(trimmed)
}

private fun buildFeedInsightReadingCostClause(
    estimatedReadMinutes: Int?,
    suitableFor: String?,
): String {
    val readMinutes = (estimatedReadMinutes ?: 0).coerceAtLeast(0)
    val suitable = suitableFor?.trim().orEmpty()
    if (readMinutes <= 0 && suitable.isBlank()) return ""
    return when {
        readMinutes > 0 && suitable.isNotBlank() -> "预计需要${readMinutes}分钟，更适合$suitable"
        readMinutes > 0 -> "预计需要${readMinutes}分钟"
        else -> "更适合$suitable"
    }
}

fun buildFusedInsightNarrative(
    narrativeBody: String?,
    quickConclusion: String?,
    relevanceReason: String?,
    changeSummary: String?,
    estimatedReadMinutes: Int?,
    suitableFor: String?,
    /** 用于核验相关性句是否含用户配置主题/标签原词；均为空时不展示相关性句。 */
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
): String {
    val primary = narrativeBody?.trim()
        ?.takeIf { it.isNotBlank() && !shouldSuppressInsightSentence(it) }
        ?.let(::sanitizeInsightNarrativeForDisplay)
        .orEmpty()
        .ifBlank { quickConclusion?.trim().orEmpty() }
    val relevance = relevanceReason?.trim().orEmpty().takeIf {
        shouldDisplayArticleInsightRelevanceReason(it, relevanceAnchorTagToTopic, relevanceAnchorCustomTopics)
    }.orEmpty()
    val change = changeSummary?.trim().orEmpty().takeIf { !shouldSuppressChangeSummaryLine(it) }.orEmpty()
    val readingCost = buildFeedInsightReadingCostClause(estimatedReadMinutes, suitableFor)
    val clauses = mutableListOf<String>()
    if (primary.isNotBlank()) addInsightPreviewClause(clauses, primary)
    if (relevance.isNotBlank()) {
        val relevanceClause = when {
            clauses.isEmpty() -> relevance
            relevance.startsWith("延续") || relevance.startsWith("呼应") || relevance.startsWith("对应") -> "这也$relevance"
            else -> relevance
        }
        addInsightPreviewClause(clauses, relevanceClause)
    }
    if (change.isNotBlank()) addInsightPreviewClause(clauses, change)
    if (readingCost.isNotBlank()) addInsightPreviewClause(clauses, readingCost)
    if (clauses.isEmpty()) return ""
    val merged = buildString {
        clauses.forEachIndexed { index, clause ->
            if (index == 0) {
                append(clause)
            } else {
                val separator = when {
                    clause.startsWith("这也") -> "，"
                    clause.startsWith("预计需要") || clause.startsWith("更适合") -> "；"
                    else -> "；"
                }
                append(separator)
                append(clause)
            }
        }
    }
    return ensureInsightTerminalPunctuation(merged)
}

/**
 * 首页资讯卡：将速览结论、相关性、变化融合为一段短预览，并剔除空话。
 * **不**包含预计阅读时间与适读建议（快速浏览/深读等），避免在列表卡片上披露。
 */
fun buildFeedAiPreviewPlainText(
    quickConclusion: String?,
    relevanceReason: String?,
    changeSummary: String?,
    relevanceAnchorTagToTopic: Map<String, String> = emptyMap(),
    relevanceAnchorCustomTopics: Set<String> = emptySet(),
): String {
    val merged = buildFusedInsightNarrative(
        narrativeBody = null,
        quickConclusion = quickConclusion,
        relevanceReason = relevanceReason,
        changeSummary = changeSummary,
        estimatedReadMinutes = null,
        suitableFor = null,
        relevanceAnchorTagToTopic = relevanceAnchorTagToTopic,
        relevanceAnchorCustomTopics = relevanceAnchorCustomTopics,
    )
    return truncateInsightTextToMaxChars(merged, INSIGHT_DISPLAY_MAX_NON_TAG_CHARS)
}
