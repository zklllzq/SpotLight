package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.source.FeedRepository

/**
 * 端侧段级翻译的进度落盘：草稿进 [OnDeviceTranslateDraftStore]（供失败段重试），
 * 已有可用译文时同步写分片缓存（partial 标记）并经 [OnDeviceTranslateLiveCommit] 推给打开中的文章。
 * 不做质量判定；段级门在 [TranslationRunner] 提交前完成。
 */

internal fun persistTranslateDraft(
    articleLink: String?,
    fingerprint: String,
    isHtml: Boolean,
    joinWith: String,
    translatedTitle: String,
    sourceUnits: List<String>,
    destUnits: List<String>,
    failedArticleGuard: Boolean,
    glossary: List<TranslationGlossaryTerm> = emptyList(),
): Unit {
    val link = articleLink ?: return
    OnDeviceTranslateDraftStore.put(
        OnDeviceTranslateDraft(
            link = link,
            sourceFingerprint = fingerprint,
            isHtml = isHtml,
            joinWith = joinWith,
            translatedTitle = translatedTitle,
            sourceUnits = sourceUnits,
            destUnits = destUnits,
            failedArticleGuard = failedArticleGuard,
            glossary = glossary,
            generatedAt = System.currentTimeMillis(),
        ),
    )
}

internal suspend fun persistTranslateProgress(
    feedRepository: FeedRepository,
    articleLink: String?,
    fingerprint: String,
    isHtml: Boolean,
    joinWith: String,
    translatedTitle: String,
    sourceUnits: List<String>,
    destUnits: List<String>,
    glossary: List<TranslationGlossaryTerm>,
    failedArticleGuard: Boolean,
    stillTranslating: Boolean,
): Unit {
    persistTranslateDraft(
        articleLink = articleLink,
        fingerprint = fingerprint,
        isHtml = isHtml,
        joinWith = joinWith,
        translatedTitle = translatedTitle,
        sourceUnits = sourceUnits,
        destUnits = destUnits,
        failedArticleGuard = failedArticleGuard,
        glossary = glossary,
    )
    val link = articleLink ?: return
    val outcome = TranslationParagraphCommit.toOutcome(
        title = translatedTitle,
        sourceUnits = sourceUnits,
        destUnits = destUnits,
        isHtml = isHtml,
        joinWith = joinWith,
    ) ?: return
    val cachePartial = outcome.partialSuccess || stillTranslating
    runCatching {
        feedRepository.saveTranslationCache(
            link = link,
            translatedTitle = outcome.title,
            translatedBody = outcome.body,
            generatedAt = System.currentTimeMillis(),
            partialSuccess = cachePartial,
            sourceFingerprint = fingerprint,
            isHtml = isHtml,
            joinWith = joinWith,
            sourceUnits = sourceUnits,
            destUnits = destUnits,
            glossary = glossary,
        )
    }
    OnDeviceTranslateLiveCommit.dispatch(
        OnDeviceTranslateLiveSnapshot(
            link = link,
            title = outcome.title,
            body = outcome.body,
            partialSuccess = outcome.partialSuccess,
            isTranslating = stillTranslating,
        ),
    )
}
