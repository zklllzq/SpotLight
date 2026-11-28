package com.xmankevin.lightspot.data.article

/**
 * 文章会话状态的读写口：唯一实现由 `ArticleSessionViewModel` 持有，协作方（首页 / 搜索 / 收藏 / 翻译 / 开文协调）
 * 只经 [update] 原子写入、经 [value] 读取，不拿 MutableStateFlow（docs/architecture/constraints.md ADR-04）。
 */
interface ArticleSessionStateWriter {
    val value: ArticleSessionUiState
    fun update(transform: (ArticleSessionUiState) -> ArticleSessionUiState)
}
