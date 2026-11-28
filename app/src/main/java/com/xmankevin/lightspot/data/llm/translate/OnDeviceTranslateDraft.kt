package com.xmankevin.lightspot.data.llm.translate
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry

/**
 * 端侧翻译分段稿：已落下的好段 + 失败下标（由 dest 空/质量门推导）+ 篇内词表。
 * 下次同链同原文只重失败段，禁止整篇再跑。
 */
data class OnDeviceTranslateDraft(
    val link: String,
    val sourceFingerprint: String,
    val isHtml: Boolean,
    val joinWith: String,
    val translatedTitle: String,
    val sourceUnits: List<String>,
    val destUnits: List<String>,
    val failedArticleGuard: Boolean = false,
    val glossary: List<TranslationGlossaryTerm> = emptyList(),
    val generatedAt: Long = 0L,
)

object OnDeviceTranslateDraftStore {
    private val lock = Any()
    private var draft: OnDeviceTranslateDraft? = null

    fun put(value: OnDeviceTranslateDraft) {
        synchronized(lock) { draft = value }
    }

    fun matching(link: String, fingerprint: String): OnDeviceTranslateDraft? =
        synchronized(lock) {
            draft?.takeIf { it.link == link && it.sourceFingerprint == fingerprint }
        }

    fun matchingByLink(link: String): OnDeviceTranslateDraft? =
        synchronized(lock) {
            draft?.takeIf { it.link == link }
        }

    fun matchingForRetry(
        link: String,
        fingerprint: String,
        packedUnits: List<String>,
    ): OnDeviceTranslateDraft? =
        synchronized(lock) {
            val cur = draft ?: return null
            if (cur.link != link) return null
            if (!OnDeviceTranslateRetryPolicy.shouldReuseDraftPackedUnits(cur, packedUnits, fingerprint)) {
                return null
            }
            cur
        }

    fun markFailedArticleGuard(link: String, fingerprint: String) {
        synchronized(lock) {
            val cur = draft ?: return
            // 重试入口指纹可能变，同链稿一律标失败，禁止因指纹对不上丢掉 failedGuard。
            if (cur.link == link) {
                draft = cur.copy(failedArticleGuard = true)
            }
        }
    }

    fun clear(link: String) {
        synchronized(lock) {
            if (draft?.link == link) draft = null
        }
    }

    fun clearAllForTests() {
        synchronized(lock) { draft = null }
    }

    fun putFromCache(link: String, entry: TranslationCacheEntry) {
        val hydrated = entry.toTranslateDraft(link) ?: return
        put(hydrated)
    }
}

fun TranslationCacheEntry.toTranslateDraft(link: String): OnDeviceTranslateDraft? {
    val sources = sourceUnits?.takeIf { it.isNotEmpty() } ?: return null
    val dests = destUnits ?: return null
    if (sources.size != dests.size) return null
    return OnDeviceTranslateDraft(
        link = link,
        sourceFingerprint = sourceFingerprint.orEmpty(),
        isHtml = isHtml,
        joinWith = joinWith ?: if (isHtml) "" else "\n\n",
        translatedTitle = translatedTitle,
        sourceUnits = sources,
        destUnits = dests,
        failedArticleGuard = partialSuccess,
        glossary = glossary.orEmpty(),
        generatedAt = generatedAt,
    )
}
