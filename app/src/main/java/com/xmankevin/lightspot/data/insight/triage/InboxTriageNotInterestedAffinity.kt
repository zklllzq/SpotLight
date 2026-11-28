package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.model.FeedItem
import java.util.Locale

import com.xmankevin.lightspot.data.insight.store.maxCosineWithPrototypeVectors
/**
 * 首页 AI 分流：利用「不感兴趣」条目中**已落库预向量**与当前批次资讯向量的余弦相似度，作为软权重（prompt + 保守桶位微调 + 启发式回退排序）。
 * 样本过少或相似度未达较高门槛时不启用语义外推，避免「只标了几篇不感兴趣就大量未读被判可跳过」。
 */
object InboxTriageNotInterestedAffinity {
    /**
     * 「不感兴趣」中已向量化样本至少此条数，才计算语义相似度并写入 prompt / 参与软微调 / 启发式惩罚。
     * 过少时向量方向不稳定，不外推到其它未读条目。
     */
    const val MIN_VECTORIZED_NOT_INTERESTED_FOR_SEMANTIC_WEIGHT = 4

    /** 低于此相似度不写入分流 prompt，减少噪声与 token。 */
    const val PROMPT_INCLUDE_MIN_COSINE = 0.68f

    /**
     * 模型给出 LATER 且与不感兴趣向量空间足够近时，在关注字面分较低时归入 SKIP。
     * 0.85：可在「明显相近」时抬 SKIP，避免 0.93 几乎永不触发。
     */
    const val SOFT_NUDGE_LATER_TO_SKIP_COSINE = 0.85f

    /**
     * 模型给出 NOW 且与不感兴趣空间很近时降为 LATER（不直接 SKIP）。
     * 略低于原 0.95，使强 NI 相似能从 NOW 降档。
     */
    const val SOFT_NUDGE_NOW_TO_LATER_COSINE = 0.90f

    /**
     * [AiUserProfileConsumer.scoreFollowMatch] 字面关注分 >= 此值时，跳过「不感兴趣语义」桶位微调，避免误伤强关注命中。
     */
    const val FOLLOW_LITERAL_SCORE_SKIP_SOFT_NUDGE = 6

    /**
     * 启发式回退：每条将 `scoreFeedItem` 减去 `affinity * WEIGHT`（上限 [HEURISTIC_AFFINITY_PENALTY_CAP]），使相近不感兴趣空间者略靠后。
     */
    const val HEURISTIC_AFFINITY_PENALTY_WEIGHT = 6f
    const val HEURISTIC_AFFINITY_PENALTY_CAP = 2

    /**
     * 关注字面分较低时，按不感兴趣语义相似度对模型桶位做保守微调。
     * 顺序：NOW→LATER（较高阈值），再 LATER→SKIP（较低阈值），使高相似 NOW 可落到 SKIP。
     */
    fun applySoftNudgeBucket(
        bucket: String,
        affinity: Float?,
        followLiteralScore: Int,
    ): String {
        if (affinity == null) return bucket
        if (followLiteralScore >= FOLLOW_LITERAL_SCORE_SKIP_SOFT_NUDGE) return bucket
        var result = bucket
        if (result == "NOW" && affinity >= SOFT_NUDGE_NOW_TO_LATER_COSINE) {
            result = "LATER"
        }
        if (result == "LATER" && affinity >= SOFT_NUDGE_LATER_TO_SKIP_COSINE) {
            result = "SKIP"
        }
        return result
    }
}

/**
 * 对 [feedLinks] 中已在 [candidateVectorStore]（主向量库）有条目的资讯，计算其与「不感兴趣」副本库 [notInterestedPrototypeStore] 中已向量化样本的最大余弦相似度。
 * 负样本只读专属库，避免主库随资讯清理丢失；候选仍读主库。
 */
suspend fun computeNotInterestedSemanticAffinityByLink(
    candidateVectorStore: VectorStore,
    notInterestedPrototypeStore: VectorStore,
    notInterestedLinks: Set<String>,
    feedLinks: Set<String>,
): Map<String, Float> {
    if (!candidateVectorStore.isAvailable() ||
        !notInterestedPrototypeStore.isAvailable() ||
        notInterestedLinks.isEmpty() ||
        feedLinks.isEmpty()
    ) {
        return emptyMap()
    }
    val negIds = notInterestedLinks.filter { it.isNotBlank() }.toSet()
    val negVectorsMap = try {
        notInterestedPrototypeStore.getVectorsByIds(negIds)
    } catch (_: Exception) {
        emptyMap()
    }
    val negVectors = negVectorsMap.values.filter { it.isNotEmpty() }
    if (negVectors.size < InboxTriageNotInterestedAffinity.MIN_VECTORIZED_NOT_INTERESTED_FOR_SEMANTIC_WEIGHT) {
        return emptyMap()
    }

    val itemVectors = try {
        candidateVectorStore.getVectorsByIds(feedLinks)
    } catch (_: Exception) {
        emptyMap()
    }
    if (itemVectors.isEmpty()) return emptyMap()

    val out = LinkedHashMap<String, Float>()
    for ((link, vec) in itemVectors) {
        if (vec.isEmpty()) continue
        out[link] = maxCosineWithPrototypeVectors(vec, negVectors)
    }
    return out
}

/**
 * 供分流/稍后读排序 prompt 追加：带索引的相似度软提示（仅 >= [minCosine] 的条目）。
 */
fun buildNotInterestedAffinityPromptAppendix(
    items: List<FeedItem>,
    affinityByLink: Map<String, Float>,
    minCosine: Float = InboxTriageNotInterestedAffinity.PROMPT_INCLUDE_MIN_COSINE,
): String {
    if (affinityByLink.isEmpty()) return ""
    val lines = mutableListOf<String>()
    items.forEachIndexed { idx, item ->
        val sim = affinityByLink[item.link] ?: return@forEachIndexed
        if (sim < minCosine) return@forEachIndexed
        lines += "- 索引 $idx：与不感兴趣(已向量化)样本最高余弦相似度约 ${String.format(Locale.US, "%.2f", sim)}"
    }
    if (lines.isEmpty()) return ""
    return buildString {
        appendLine(
            "【语义软权重（样本数已满足最低要求）：下列索引与下方资讯行一一对应，为与「不感兴趣」已向量化样本的最高余弦相似度（0-1）。" +
                "规则：须逐条判断。" +
                "相似度较高（约≥0.75）且与关注主题/标签无明显关联时，应优先 SKIP；" +
                "相似度很高（约≥0.85）时，除非有明确关注命中，否则标 SKIP。" +
                "仍与关注明显相关者可 NOW/LATER；禁止把无关相近条目一律塞进 LATER。】",
        )
        lines.forEach { appendLine(it) }
        appendLine()
    }
}
