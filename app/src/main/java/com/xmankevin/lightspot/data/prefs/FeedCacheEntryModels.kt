package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** B2 解析结果：已过滤到被引用 link 的译文映射。 */
@Serializable
internal data class ParsedLegacySideCaches(
    val translations: Map<String, TranslationCacheEntry>,
)

/**
 * B2 纯解析：把旧整包译文 JSON 解析并过滤到 [referencedLinks]。
 *
 * **关键契约**：解析失败（JSON 损坏 / OOM 等任何异常）**直接抛出**，由调用方保留整包键、下次冷启动重试。
 * 严禁吞异常后返回空映射 —— 那会让调用方误以为「已迁移完成」而清键，导致被引用 link 的译文永久丢失。
 * 空串视为空映射（本就无数据，可安全清键）。
 */
internal fun parseLegacySideCaches(
    transJson: String,
    referencedLinks: Set<String>,
    json: Json = JsonPreferenceStore.sharedJson,
): ParsedLegacySideCaches {
    val transType = JsonPreferenceStore.serializerOf<Map<String, TranslationCacheEntry>>()
    val translations: Map<String, TranslationCacheEntry> = if (transJson.isBlank()) {
        emptyMap()
    } else {
        val map: Map<String, TranslationCacheEntry> = json.decodeFromString(transType, transJson)
        map.filterKeys { it in referencedLinks }
    }
    return ParsedLegacySideCaches(translations)
}

@Serializable
data class TranslationCacheEntry(
    val translatedTitle: String,
    val translatedBody: String,
    val generatedAt: Long,
    val partialSuccess: Boolean = false,
    val sourceFingerprint: String? = null,
    val isHtml: Boolean = false,
    val joinWith: String? = null,
    val sourceUnits: List<String>? = null,
    val destUnits: List<String>? = null,
    val glossary: List<com.xmankevin.lightspot.data.llm.translate.TranslationGlossaryTerm>? = null,
)

@Serializable
data class SummaryCache(
    val text: String,
    val dateLabel: String?,
    val generatedAt: Long,
    val usedOnDevice: Boolean = false,
    /** 生成时的 MultiSummaryRunner.PROMPT_VERSION；旧缓存为 null。只记录，不参与命中。 */
    val promptVersion: Int? = null,
)

/** 1.3.0 资讯正文块缓存条目：用于原生渲染。 */
@Serializable
data class ArticleBlockCacheEntry(
    val blockJson: String,
    val blockVersion: Int = 1,
    val normalizeStatus: String = "SUCCESS",
    val normalizeErrorCode: String? = null,
    val migratedAt: Long? = null,
    val rawContentBackup: String? = null,
    val isFullTextVersion: Boolean = false,
    /** 内容来源：rss_summary/full_fetch/cache_unknown */
    val contentSource: String = "cache_unknown",
    /** 解析质量评分（0-100），用于新旧内容覆盖决策 */
    val qualityScore: Int = 0,
    /** 质量门控拒绝原因（仅日志/诊断使用） */
    val rejectReason: String? = null
)
