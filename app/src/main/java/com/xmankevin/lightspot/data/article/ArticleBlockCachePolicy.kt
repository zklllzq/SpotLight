package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence

/**
 * 正文块缓存命中策略（v14810 bug5 唯一门槛）：
 * 当前版本且内容非空 → 直接命中；
 * 旧版本但不早于 [ParserCompatibleSinceVersion]、内容非空 → 迁移（块格式升级，解析结果仍可沿用，按当前版本重存）；
 * 早于 [ParserCompatibleSinceVersion] 或内容为空 → miss（旧解析器抽错的正文不得沿用）。
 * miss 的旧全文若留着完整的原网页备份，按 [canReparseFromBackup] 在本机用当前规则重解析；备份截断或没有才联网重抓。
 */
object ArticleBlockCachePolicy {

    enum class CacheAction { Hit, Migrate, Miss }

    /**
     * 正文抽取规则变了就抬到新的 [ARTICLE_BLOCK_CACHE_VERSION]；只改块序列化格式时保持不动。
     * v7：主导正文不再被类名关键词误删、noscript 横幅不再当正文、JSON-LD 声明正文校准。
     */
    const val ParserCompatibleSinceVersion = 7

    fun actionFor(blockVersion: Int, blockJson: String?): CacheAction =
        actionFor(blockVersion, blockJson, ARTICLE_BLOCK_CACHE_VERSION, ParserCompatibleSinceVersion)

    /** 块缓存能不能直接拿来显示 / 翻译 / 速览：所有读点只走这里，禁止各自拿版本号比大小。 */
    fun isReadable(blockVersion: Int, blockJson: String?): Boolean =
        actionFor(blockVersion, blockJson) != CacheAction.Miss

    /**
     * 旧解析器存下的全文，能否不联网、直接拿原网页备份按当前规则重新解析。
     * 备份按 [FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS] 截断存；长度到上限说明被截过，后半篇没了，只能重抓。
     */
    fun canReparseFromBackup(entry: ArticleBlockCacheEntry): Boolean =
        entry.isFullTextVersion &&
            entry.blockJson.isNotBlank() &&
            actionFor(entry.blockVersion, entry.blockJson) == CacheAction.Miss &&
            isCompleteBackup(entry.rawContentBackup)

    internal fun isCompleteBackup(rawContentBackup: String?): Boolean =
        !rawContentBackup.isNullOrBlank() &&
            rawContentBackup.length < FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS

    internal fun actionFor(
        blockVersion: Int,
        blockJson: String?,
        currentVersion: Int,
        compatibleSinceVersion: Int,
    ): CacheAction = when {
        blockJson.isNullOrBlank() -> CacheAction.Miss
        blockVersion >= currentVersion -> CacheAction.Hit
        blockVersion >= compatibleSinceVersion -> CacheAction.Migrate
        else -> CacheAction.Miss
    }
}
