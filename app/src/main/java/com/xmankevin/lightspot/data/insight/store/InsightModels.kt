package com.xmankevin.lightspot.data.insight.store

import kotlinx.serialization.Serializable
import java.lang.Character.UnicodeScript

import com.xmankevin.lightspot.data.insight.article.estimateRssPlainTextLengthForInsightThreshold
import com.xmankevin.lightspot.data.insight.article.rssPlainTextForInsightThreshold
/** AI 速览生成时正文来源（写入 [InsightStatusMeta.insightInputKind]）。 */
object InsightInputKind {
    const val RSS = "rss"
    const val FULL_BODY = "full_body"
}

@Serializable
data class InsightStatusMeta(
    val generatedAt: Long = 0L,
    val sourceWindow: String = "",
    val inputSignature: String = "",
    val confidence: Float = 0f,
    val needsRefresh: Boolean = false,
    val stalenessHint: String = "",
    /**
     * 本次「模型已生成」的 AI 速览所用推理侧：[ArticleInsightLlmPolicy.INSIGHT_GENERATION_SIDE_CLOUD] /
     * [ArticleInsightLlmPolicy.INSIGHT_GENERATION_SIDE_ON_DEVICE]；旧数据缺省为 null（按云侧视之，以兼容历史收藏复用行为）。
     */
    val insightGenerationSide: String? = null,
    /**
     * 生成速览时所用正文来源：[InsightInputKind.RSS] 或 [InsightInputKind.FULL_BODY]。
     * 旧缓存无此字段时按 [insightInputKindOrRss] 视为 rss。
     */
    val insightInputKind: String? = null,
    /** 连续生成失败次数；成功时 reset 为 0。用于失败熔断（≥2 次 6h 内不再入选）。 */
    val recentFailureCount: Int = 0,
    /** 最近一次生成失败的时间（毫秒）；成功时 reset 为 0。用于失败熔断 6h 窗口判定。 */
    val lastFailureAt: Long = 0L,
)

/** 旧数据或缺省按 rss 处理。 */
fun InsightStatusMeta.insightInputKindOrRss(): String =
    if (insightInputKind == InsightInputKind.FULL_BODY) InsightInputKind.FULL_BODY else InsightInputKind.RSS

/**
 * 单篇 AI 速览：仅当用于模型的输入正文「有效长度」达到对应阈值才调用推理，避免短文浪费资源。
 * 中文等非英文正文使用 [INPUT_CHAR_THRESHOLD]；**英文为主**的正文使用 [INPUT_CHAR_THRESHOLD_ENGLISH]（更高）。
 */
object ArticleInsightLlmPolicy {
    /** 中文等 CJK 为主正文：有效字数须达到该值才触发 AI 速览。 */
    const val INPUT_CHAR_THRESHOLD = 5000

    /** 英文为主正文：字数（字符数）须达到该值才触发 AI 速览。 */
    const val INPUT_CHAR_THRESHOLD_ENGLISH = 10000

    /**
     * 与阈值比较时使用的「有效长度」：[InsightInputKind.RSS] 时对 HTML 摘要做去标签/去嵌入后再计；
     * 首页批量触发时的实际口径见 [resolveArticlePagePlainBodyForInsightThreshold]（与资讯正文页展示一致）。
     * 本方法保留供单测与直接传入 prompt 正文的场景。
     */
    fun effectiveContentLengthForThreshold(content: String, inputKind: String): Int = when (inputKind) {
        InsightInputKind.RSS -> estimateRssPlainTextLengthForInsightThreshold(content)
        else -> content.length
    }

    /**
     * 用于阈值选择的纯文本（与 [effectiveContentLengthForThreshold] 统计口径一致），供英文判定。
     */
    fun plainTextForInsightLanguageDetection(content: String, inputKind: String): String = when (inputKind) {
        InsightInputKind.RSS -> rssPlainTextForInsightThreshold(content)
        else -> content
    }

    /**
     * 正文以拉丁字母为主、汉字占比很低时视为「英文文章」，适用 [INPUT_CHAR_THRESHOLD_ENGLISH]。
     * 在样本（至多 5000 字）上统计 [UnicodeScript.HAN] 与拉丁字母，避免全文扫描过长。
     */
    fun isEnglishDominantForInsightThreshold(content: String, inputKind: String): Boolean {
        val plain = plainTextForInsightLanguageDetection(content, inputKind)
        if (plain.length < 80) return false
        val sample = plain.take(5000)
        var han = 0
        var latin = 0
        for (ch in sample) {
            if (UnicodeScript.of(ch.code) == UnicodeScript.HAN) han++
            if (ch in 'A'..'Z' || ch in 'a'..'z') latin++
        }
        val total = han + latin
        if (total < 40) return false
        val hanRatio = han.toDouble() / total
        return hanRatio < 0.08 && latin >= han
    }

    fun inputCharThresholdForInsight(content: String, inputKind: String): Int =
        if (isEnglishDominantForInsightThreshold(content, inputKind)) INPUT_CHAR_THRESHOLD_ENGLISH else INPUT_CHAR_THRESHOLD

    /**
     * @param inputKind [InsightInputKind.RSS] 或 [InsightInputKind.FULL_BODY]；缺省为全文，保持与仅传 [content] 时一致。
     */
    fun shouldRunLlm(content: String, inputKind: String = InsightInputKind.FULL_BODY): Boolean {
        val effective = effectiveContentLengthForThreshold(content, inputKind)
        return effective >= inputCharThresholdForInsight(content, inputKind)
    }

    const val STALENESS_SKIPPED_SHORT = "llm_skip_short"

    /** AI 分流「可跳过」桶：不调用模型；与 [STALENESS_SKIPPED_SHORT] 区分便于日志/调试。 */
    const val STALENESS_SKIPPED_TRIAGE = "llm_skip_triage"

    /** 用户在「AI 能力管理」中将 AI 速览设为「不运行」后写入；不触发批量重试、文章页不展示速览卡。 */
    const val STALENESS_CAPABILITY_DISABLED = "capability_disabled"

    /** 文章页不展示速览卡、收藏不可复用一句话的占位 [stalenessHint]。 */
    fun isInsightDisplaySuppressedStaleness(stalenessHint: String): Boolean =
        stalenessHint == STALENESS_SKIPPED_SHORT ||
            stalenessHint == STALENESS_SKIPPED_TRIAGE ||
            stalenessHint == STALENESS_CAPABILITY_DISABLED

    /** [InsightStatusMeta.insightGenerationSide]：速览由云端 API 生成。 */
    const val INSIGHT_GENERATION_SIDE_CLOUD = "cloud"

    /** [InsightStatusMeta.insightGenerationSide]：速览由端侧模型生成。 */
    const val INSIGHT_GENERATION_SIDE_ON_DEVICE = "on_device"
}

@Serializable
data class ArticleInsight(
    val link: String,
    val version: Int = 1,
    val quickConclusion: String = "",
    val keyPoints: List<String> = emptyList(),
    val estimatedReadMinutes: Int = 0,
    val suitableFor: String = "",
    val factOrOpinion: String = "",
    val relevanceReason: String = "",
    val changeSummary: String = "",
    val trustBadges: List<String> = emptyList(),
    val trustExplanation: String = "",
    /**
     * 文章页主展示：将结论、关系、增量等融合为**一段**自然语言；与 [quickConclusion] 等并列字段互斥优先：有本字段时 UI 不再逐句拼接。
     * [trustBadges]、[trustExplanation] 为历史字段，新速览不再写入可信度类文案。
     */
    val narrativeBody: String? = null,
    val questionHints: List<String> = emptyList(),
    val meta: InsightStatusMeta = InsightStatusMeta(),
)

@Serializable
data class TopicInsight(
    val topicKey: String,
    val version: Int = 1,
    val timelineSummary: String = "",
    val latestChange: String = "",
    val consensus: List<String> = emptyList(),
    val disagreements: List<String> = emptyList(),
    val unknowns: List<String> = emptyList(),
    val missingPerspectives: List<String> = emptyList(),
    val anomalyReason: String = "",
    val nextWatch: List<String> = emptyList(),
    val meta: InsightStatusMeta = InsightStatusMeta(),
)

@Serializable
data class ReadLaterEntry(
    val link: String,
    val title: String,
    val source: String,
    val addedAt: Long = System.currentTimeMillis(),
    val organizedAt: Long = 0L,
    val bucket: String = "稍后阅读",
    val summary: String = "",
    val tags: List<String> = emptyList(),
    val archived: Boolean = false,
    /** 与 [com.xmankevin.lightspot.data.model.FeedItem.pubDate] 同口径，供整理与首页同构卡片使用 */
    val pubDate: String = "",
    val imageUrl: String? = null,
    /** 写入来源：`"ai_triage"` = AI 分流自动写入；`"manual"` 或空 = 用户手动加入。分流重跑前清空 ai_triage 条目，避免历史累积污染本轮。 */
    val origin: String = "",
)

@Serializable
data class WatchlistEntry(
    val id: String,
    val name: String,
    val type: String = "对象",
    val aliases: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val lastHitAt: Long = 0L,
    val alertThreshold: String = "normal",
)

@Serializable
data class QuestionBoxEntry(
    val id: String,
    val question: String,
    val topic: String = "",
    val targetObject: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastUpdatedAt: Long = 0L,
    val relatedLinks: List<String> = emptyList(),
    val latestUpdate: String = "",
)

@Serializable
data class BriefDraftEntry(
    val id: String,
    val title: String,
    val topic: String,
    val generatedAt: Long = System.currentTimeMillis(),
    val keyFindings: List<String> = emptyList(),
    val disagreements: List<String> = emptyList(),
    val unknowns: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
)

@Serializable
data class ReadingInsightSnapshot(
    val id: String,
    val periodLabel: String,
    val generatedAt: Long = System.currentTimeMillis(),
    val focusTopics: List<String> = emptyList(),
    val driftTopics: List<String> = emptyList(),
    val blindSpots: List<String> = emptyList(),
    /** 只为读旧数据保留；周期结论改为展示时现算，不再写入。 */
    val suggestions: List<String> = emptyList(),
)

