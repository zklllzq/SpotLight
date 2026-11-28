package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * [ArticleSessionCoordinator] 对宿主（首页资讯域 / Activity 壳）的唯一依赖面。
 * data 层不认识 HomeUiState / 进程容器 / Compose 门控：读列表态、写 toast、替换资讯项、
 * 转场性能保护窗与重正文门控记忆全部经这里回到 ui 侧实现。
 */
interface ArticleSessionHost {
    val favoriteLinks: Set<String>
    val readLinks: Set<String>
    val feedItems: List<FeedItem>
    /** 列表页已格式化标题（DCS）；无则 null。 */
    fun formattedTitle(link: String): String?
    /** null = 清掉当前 toast。 */
    fun showToast(message: String?)
    /** 重新加载成功后用新 FeedItem 覆盖列表同 link 项。 */
    fun replaceFeedItem(link: String, item: FeedItem)
    /** 进/退场窗内让后台重任务让路（原进程容器的 setUiPerformanceProtected）。 */
    fun setUiPerformanceProtected(protected: Boolean)
    /** 换篇 / 关闭时重置「重正文已展示」记忆（原 ArticleHeavyContentGateMemory.reset）。 */
    fun resetHeavyContentGateMemory()
}

/** 译文正文 DCS 解析（实现 [ArticleTranslatedDisplayCopy]；接口保留便于 Coordinator 注入 / 单测替身）。 */
interface TranslatedDisplayCopyResolver {
    suspend fun resolveForUi(
        link: String,
        translatedBody: String,
        originalBlocks: List<ArticleBlock>?,
        sidecarEntry: ArticleDisplayCopySidecarStore.StoredEntry?,
        persist: suspend (translatedBlockJson: String, rawTranslatedBodyFingerprint: String) -> Unit,
    ): List<ArticleBlock>
}
