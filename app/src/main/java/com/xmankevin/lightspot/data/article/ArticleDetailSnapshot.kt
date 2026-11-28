package com.xmankevin.lightspot.data.article

import kotlinx.serialization.Serializable
/**
 * 资讯详情轻量快照：单文件 JSON 存于 [ArticleDetailSnapshotRepository] 目录，
 * 用于 openArticle 早期 IO 合并首帧 blocks/译文元数据，避免仅依赖分散读盘路径。
 */
@Serializable
data class ArticleDetailSnapshot(
    val link: String,
    val title: String = "",
    val source: String = "",
    val pubDate: String? = null,
    val blockJson: String,
    val blockVersion: Int,
    val isFullTextVersion: Boolean = false,
    /** 是否与 [TranslationCacheEntry] 对齐的译文正文（可截断存储上限由仓库写入侧保证） */
    val translatedTitle: String = "",
    val translatedBody: String = "",
    val translationGeneratedAt: Long? = null,
    val hasTranslation: Boolean = false,
    val showOriginal: Boolean? = null,
    val favoriteOneLine: String = "",
    val favoriteTags: List<String> = emptyList(),
    val podcastStatus: String? = null,
    val podcastScriptPreview: String = "",
    val nativeArticleEnabled: Boolean = true,
    /** 快照结构版本；与 blockVersion（正文块缓存版本）独立演进 */
    val snapshotVersion: Int = CURRENT_SNAPSHOT_VERSION,
    val updatedAt: Long = 0L,
) {
    companion object {
        const val CURRENT_SNAPSHOT_VERSION: Int = 1
    }
}
