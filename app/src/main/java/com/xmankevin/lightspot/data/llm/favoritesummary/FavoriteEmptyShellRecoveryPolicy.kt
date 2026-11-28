package com.xmankevin.lightspot.data.llm.favoritesummary
/**
 * 收藏一句话空壳 JSON 的恢复边界。
 * 成功解析不得进重试（只跑一轮）；解析失败最多同会话再生成 [MAX_CHEAP_SAME_SESSION_RETRIES] 次；
 * 仅当「最近一次失败输出仍是空壳」才跳过卸载重装。
 * 同会话已吐出非空内容却仍解析失败时，按用户强制档再 load 一次（不改档、不去 CPU）。
 */
object FavoriteEmptyShellRecoveryPolicy {
    const val MAX_CHEAP_SAME_SESSION_RETRIES = 1

    fun isEmptyShell(raw: String): Boolean = isFavoriteEmptyShellOrRefusalRaw(raw)

    /** 成功路径：不重试。仅解析失败才进入后续链。 */
    fun shouldEnterRecovery(firstParseSucceeded: Boolean): Boolean = !firstParseSucceeded

    /** 单次失败输出：仍是空壳才跳过 unload+reload。 */
    fun shouldSkipExpensiveReload(raw: String): Boolean = isEmptyShell(raw)

    /**
     * 同会话再生成之后是否还要重装：只看**最近一次**失败原文。
     * [cheapRetryRaw] 为 null 表示没跑成再生成，回退看首次失败原文。
     * [isEmpty] 默认可识别收藏空壳；速览 / 画像传入各自字段判定。
     */
    fun shouldSkipExpensiveReloadAfterCheapRetry(
        firstFailedRaw: String,
        cheapRetryRaw: String?,
        isEmpty: (String) -> Boolean = { isEmptyShell(it) },
    ): Boolean = isEmpty(cheapRetryRaw ?: firstFailedRaw)
}
