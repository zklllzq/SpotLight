package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.article.isTranslationOrLanguageToast

/**
 * 首页 Toast 去重：收藏 Toast 与通用 [HomeToastState.toastMessage] 共用同一「上次已展示」文案，
 * 避免 LaunchedEffect 因重组或状态回写对同一句重复 [android.widget.Toast.show]。
 */
internal class HomeToastDedupState(initialLastShown: String? = null) {
    var lastShownMessage: String? = initialLastShown
        private set

    fun shouldShow(message: String): Boolean = message != lastShownMessage

    fun markShown(message: String) {
        lastShownMessage = message
    }
}

/** 首页通用 toastMessage 通道：翻译/语种类由内页展示，且须通过 [dedup] 去重。 */
internal fun shouldShowHomeFeedToastMessage(message: String, dedup: HomeToastDedupState): Boolean {
    if (isTranslationOrLanguageToast(message)) return false
    return dedup.shouldShow(message)
}
