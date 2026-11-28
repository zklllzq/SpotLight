package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/**
 * 译文缓存复用 / 展示切换的纯判定：是否把结果套到当前打开的文章、磁盘译文能否直接复用、
 * 是否全文译完可跳过入队、菜单「翻译 / 查看原文」是否只切回内存译文。
 * 无 IO、无状态；由 [TranslationCoordinator] 与文章会话层共用。
 */

fun shouldApplyTranslationResultToOpenArticleUi(
    selectedLink: String?,
    isArticleClosing: Boolean,
    translatedLink: String,
): Boolean = selectedLink == translatedLink && !isArticleClosing

/** 译文唯一真相是分片缓存；内存 map / 详情快照不得单独构成「已有译文」。 */
fun shouldReuseDiskTranslation(
    disk: TranslationCacheEntry?,
    @Suppress("UNUSED_PARAMETER") sourcePlain: String,
): Boolean {
    if (disk == null) return false
    if (disk.translatedTitle.isBlank() || disk.translatedBody.isBlank()) return false
    // 已落盘的标题+正文一律复用（含部分成功）。勿用 looksTruncatedAgainstSource 挡复用：
    // 英→中字长比常低于 0.36 阈值，会导致「查看原文→再点翻译」误判 truncated 并整篇重跑（见 log）。
    return true
}

/** 全文译完才跳过入队；部分成功只供展示/切回，重试失败段另走 [retryFailedOnly]。 */
fun isCompleteDiskTranslation(disk: TranslationCacheEntry?): Boolean =
    shouldReuseDiskTranslation(disk, "") && disk?.partialSuccess != true

/**
 * 菜单「翻译 / 查看原文」：已有内存译文且当前在看原文时，只切回译文，禁止再走 [translateArticle]。
 */
fun shouldToggleBackToCachedTranslation(
    isTranslating: Boolean,
    showOriginal: Boolean,
    translatedTitle: String,
    translatedBody: String,
): Boolean =
    !isTranslating &&
        showOriginal &&
        translatedTitle.isNotBlank() &&
        translatedBody.isNotBlank()

fun canonicalTranslationOrNull(
    disk: TranslationCacheEntry?,
): TranslationCacheEntry? =
    disk?.takeIf { it.translatedTitle.isNotBlank() && it.translatedBody.isNotBlank() }
