package com.xmankevin.lightspot.data.article

/**
 * 打开资讯的来源。用户点击与自动恢复必须分开，避免关页翻译锁误伤点卡。
 */
enum class OpenArticleIntent {
    /** 资讯卡、正文内链、稍后读、推理列表点进等用户动作。 */
    User,
    /** [androidx.lifecycle.SavedStateHandle] 进程内恢复。 */
    Restore,
    /** 子栈 pop / 旋转后与栈顶对齐。 */
    StackReconcile,
}

/** 仅 Restore 可被关页翻译锁拦住；User / StackReconcile 永不拦。 */
fun shouldBlockAutomaticArticleOpen(
    intent: OpenArticleIntent,
    suppressLinkMatches: Boolean,
    hasSelectedArticle: Boolean,
    isArticleClosing: Boolean,
): Boolean =
    intent == OpenArticleIntent.Restore &&
        suppressLinkMatches &&
        !hasSelectedArticle &&
        !isArticleClosing

