package com.xmankevin.lightspot.data.article

/**
 * 判定本次打开是否应视为「详情内换篇」（非列表进入）。
 * 供 [ArticleSessionCoordinator.openArticle] 写入 state，
 * UI 层据此决定是否跳过重正文错峰门控。
 */
fun shouldTreatAsInPlaceSwitch(
    prevSelectedLink: String?,
    isClosing: Boolean,
    newLink: String,
): Boolean =
    prevSelectedLink != null && !isClosing && prevSelectedLink != newLink
