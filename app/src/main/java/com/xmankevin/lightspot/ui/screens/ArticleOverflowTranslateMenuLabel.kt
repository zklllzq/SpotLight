package com.xmankevin.lightspot.ui.screens

/**
 * 文章更多菜单翻译项文案。译中保持「翻译中」；一段都没有才「翻译失败」。
 * 全部译完看原文时写「查看译文」，部分成功写「查看部分译文」，禁止再写「翻译」。
 */
fun articleOverflowTranslateMenuLabel(
    isTranslating: Boolean,
    translationFailed: Boolean,
    translatedTitle: String,
    translatedBody: String,
    showOriginal: Boolean,
    translationPartial: Boolean,
): String = when {
    isTranslating -> "翻译中"
    translationFailed && translatedTitle.isBlank() && translatedBody.isBlank() -> "翻译失败，点击重试"
    translatedTitle.isNotBlank() && !showOriginal -> "查看原文"
    translatedTitle.isNotBlank() && showOriginal && translationPartial -> "查看部分译文"
    translatedTitle.isNotBlank() && showOriginal -> "查看译文"
    else -> "翻译"
}
