package com.xmankevin.lightspot.data.feed

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyFeedBundle
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.hash.sha256Hex
import com.xmankevin.lightspot.util.time.formatPubDateDisplay
import java.util.concurrent.ConcurrentHashMap
import org.jsoup.Jsoup

/** Feed 卡展示副本：写入在保存管线，读取只认已落盘命中项。 */
object FeedDisplayCopySidecarSync {

    fun rawFingerprint(raw: String): String = sha256Hex(raw)

    fun descRawForSidecar(item: FeedItem): String =
        item.description.takeIf { it.isNotBlank() }
            ?: item.descriptionHtml?.let { Jsoup.parse(it).text() }
            ?: ""

    /** 首页每次列表 / 分流 / 译名变化都会对整表比指纹；原文未变时复用，免得反复算 SHA 和解析摘要 HTML。 */
    private class ItemFingerprints(
        val title: String,
        val description: String,
        val descriptionHtml: String?,
        val titleFp: String,
        val descFp: String,
    )

    private val itemFingerprints = ConcurrentHashMap<String, ItemFingerprints>()
    private val translatedFingerprints = ConcurrentHashMap<String, Pair<String, String>>()

    private fun fingerprintsOf(item: FeedItem): ItemFingerprints {
        itemFingerprints[item.link]?.let { cached ->
            if (cached.title == item.title &&
                cached.description == item.description &&
                cached.descriptionHtml == item.descriptionHtml
            ) {
                return cached
            }
        }
        val computed = ItemFingerprints(
            title = item.title,
            description = item.description,
            descriptionHtml = item.descriptionHtml,
            titleFp = rawFingerprint(item.title),
            descFp = rawFingerprint(descRawForSidecar(item)),
        )
        if (itemFingerprints.size >= FINGERPRINT_MEMO_MAX) itemFingerprints.clear()
        itemFingerprints[item.link] = computed
        return computed
    }

    private fun translatedFingerprintOf(link: String, translated: String): String {
        translatedFingerprints[link]?.let { (raw, fp) -> if (raw == translated) return fp }
        val fp = rawFingerprint(translated)
        if (translatedFingerprints.size >= FINGERPRINT_MEMO_MAX) translatedFingerprints.clear()
        translatedFingerprints[link] = translated to fp
        return fp
    }

    /** 远大于首页常驻资讯条数；超出说明已删资讯的旧链接在堆积，整表清掉重算即可。 */
    private const val FINGERPRINT_MEMO_MAX = 8192

    fun sidecarNeedsPersist(
        existing: FeedDisplayCopySidecarStore.StoredEntry?,
        item: FeedItem,
        translatedTitle: String? = null,
        insight: String? = null,
    ): Boolean {
        if (existing == null) return true
        val fps = fingerprintsOf(item)
        val titleFp = fps.titleFp
        val descFp = fps.descFp
        val translatedFp = translatedTitle?.takeIf { it.isNotBlank() }?.let { translatedFingerprintOf(item.link, it) }
        val titleHit = existing.rawTitleFingerprint == titleFp &&
            existing.rawDescFingerprint == descFp &&
            existing.formatterVersion == DisplayCopyCache.FORMATTER_VERSION
        val translationHit = translatedFp == null ||
            existing.rawTitleTranslatedFingerprint == translatedFp
        return !(titleHit && translationHit &&
            (insight.isNullOrBlank() || existing.formattedInsight == insight))
    }

    fun persistFromFeedItem(
        store: FeedDisplayCopySidecarStore,
        item: FeedItem,
        translatedTitle: String? = null,
        insight: String? = null,
    ) {
        val existing = store.get(item.link)
        if (!sidecarNeedsPersist(existing, item, translatedTitle, insight)) return
        val descRaw = descRawForSidecar(item)
        val fps = fingerprintsOf(item)
        val titleFp = fps.titleFp
        val descFp = fps.descFp
        val translatedFp = translatedTitle?.takeIf { it.isNotBlank() }?.let { translatedFingerprintOf(item.link, it) }
        val formattedTitle = DisplayCopyGateway.formatForDisplay(item.title, DisplayTextKind.Title)
        val formattedDesc = if (descRaw.isBlank()) {
            null
        } else {
            DisplayCopyGateway.formatForDisplay(descRaw, DisplayTextKind.Description)
        }
        val formattedDate = DisplayCopyGateway.formatForDisplay(
            formatPubDateDisplay(item.pubDate),
            DisplayTextKind.Tag,
        )
        val formattedTranslated = translatedTitle?.takeIf { it.isNotBlank() }?.let {
            DisplayCopyGateway.formatForDisplay(it, DisplayTextKind.Title)
        }
        val formattedInsight = insight?.takeIf { it.isNotBlank() }?.let {
            DisplayCopyGateway.formatForDisplay(it, DisplayTextKind.Description)
        } ?: existing?.formattedInsight
        store.save(
            FeedDisplayCopySidecarStore.StoredEntry(
                link = item.link,
                formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                savedAt = System.currentTimeMillis(),
                formattedTitle = formattedTitle,
                formattedDesc = formattedDesc,
                formattedDate = formattedDate,
                formattedInsight = formattedInsight,
                rawTitleFingerprint = titleFp,
                rawDescFingerprint = descFp,
                formattedTitleOriginal = formattedTitle,
                formattedTitleTranslated = formattedTranslated ?: existing?.formattedTitleTranslated,
                rawTitleOriginalFingerprint = titleFp,
                rawTitleTranslatedFingerprint = translatedFp ?: existing?.rawTitleTranslatedFingerprint,
            ),
        )
    }

    fun persistAll(
        store: FeedDisplayCopySidecarStore,
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry> = emptyMap(),
    ) {
        if (items.isEmpty()) return
        store.runBatch {
            for (item in items) {
                persistFromFeedItem(store, item, translatedTitle = translations[item.link]?.translatedTitle)
            }
        }
    }

    fun readFirstScreenMaps(
        store: FeedDisplayCopySidecarStore,
        items: List<FeedItem>,
        limit: Int = 20,
    ): DisplayMaps = readDisplayMaps(store, items.take(limit), fillFromDisk = true)

    /**
     * 需要马上定高的场景先用这份：已落盘的直接读；没落盘的只在内存里格式化标题，
     * 不格式化摘要、不写盘。随后再走 [readDisplayMapsEnsuringSidecar] 补齐，标题文字一致，卡片高度不再变。
     */
    fun readTitlesQuick(
        store: FeedDisplayCopySidecarStore,
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry> = emptyMap(),
        perItemShowOriginal: Map<String, Boolean> = emptyMap(),
    ): DisplayMaps {
        if (items.isEmpty()) return DisplayMaps(emptyMap(), emptyMap())
        val byLink = store.getForLinks(items.map { it.link }, fillFromDisk = true)
        val titles = HashMap<String, String>(items.size)
        for (item in items) {
            val translated = translations[item.link]?.translatedTitle
            val entry = byLink[item.link]
            titles[item.link] = if (entry != null) {
                pickTitle(entry, resolveShowOriginal(entry, perItemShowOriginal[item.link], translated), translated)
            } else {
                val showOriginal = perItemShowOriginal[item.link] ?: translated.isNullOrBlank()
                val raw = if (!showOriginal && !translated.isNullOrBlank()) translated else item.title
                DisplayCopyGateway.formatForDisplay(raw, DisplayTextKind.Title)
            }
        }
        return DisplayMaps(formattedTitles = titles, formattedDescSnippets = emptyMap())
    }

    fun persistMissingTranslatedTitles(
        store: FeedDisplayCopySidecarStore,
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry>,
    ) {
        if (translations.isEmpty() || items.isEmpty()) return
        val candidates = items.filter { !translations[it.link]?.translatedTitle.isNullOrBlank() }
        if (candidates.isEmpty()) return
        val known = store.getForLinks(candidates.map { it.link }, fillFromDisk = false)
        val lacking = candidates.filter { known[it.link]?.formattedTitleTranslated.isNullOrBlank() }
        if (lacking.isEmpty()) return
        store.runBatch {
            for (item in lacking) {
                val translated = translations[item.link]?.translatedTitle?.takeIf { it.isNotBlank() } ?: continue
                val existing = store.get(item.link)
                if (!existing?.formattedTitleTranslated.isNullOrBlank()) continue
                persistFromFeedItem(store, item, translatedTitle = translated)
            }
        }
    }

    data class DisplayMaps(
        val formattedTitles: Map<String, String>,
        val formattedDescSnippets: Map<String, String>,
    )

    fun readDisplayMaps(
        store: FeedDisplayCopySidecarStore,
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry> = emptyMap(),
        perItemShowOriginal: Map<String, Boolean> = emptyMap(),
        searchQuery: String = "",
        fillFromDisk: Boolean = true,
    ): DisplayMaps {
        if (items.isEmpty()) return DisplayMaps(emptyMap(), emptyMap())
        val byLink = store.getForLinks(items.map { it.link }, fillFromDisk = fillFromDisk)
        val titles = HashMap<String, String>(items.size)
        val snippets = HashMap<String, String>()
        val keyword = searchQuery.trim()
        for (item in items) {
            val entry = byLink[item.link] ?: continue
            val translated = translations[item.link]?.translatedTitle
            val showOriginal = resolveShowOriginal(entry, perItemShowOriginal[item.link], translated)
            titles[item.link] = pickTitle(entry, showOriginal, translated)
            if (keyword.isNotBlank()) {
                val desc = entry.formattedDesc ?: continue
                val snippet = if (desc.contains(keyword, ignoreCase = true)) {
                    DisplayCopyFeedBundle.extractSnippetContainingKeyword(desc, keyword)
                } else {
                    null
                }
                snippets[item.link] = snippet ?: desc.trim().take(60)
            }
        }
        return DisplayMaps(formattedTitles = titles, formattedDescSnippets = snippets)
    }

    /**
     * 读取展示副本；sidecar 未命中或指纹/版本过期时现算并落盘后再读。
     * 冷启动首屏仍走 [readFirstScreenMaps]（只读，不挡第一帧写盘）。
     */
    fun readDisplayMapsEnsuringSidecar(
        store: FeedDisplayCopySidecarStore,
        items: List<FeedItem>,
        translations: Map<String, TranslationCacheEntry> = emptyMap(),
        perItemShowOriginal: Map<String, Boolean> = emptyMap(),
        searchQuery: String = "",
        fillFromDisk: Boolean = true,
    ): DisplayMaps {
        if (items.isEmpty()) return DisplayMaps(emptyMap(), emptyMap())
        val byLink = store.getForLinks(items.map { it.link }, fillFromDisk = fillFromDisk)
        val missing = items.filter { item ->
            sidecarNeedsPersist(
                existing = byLink[item.link],
                item = item,
                translatedTitle = translations[item.link]?.translatedTitle,
            )
        }
        if (missing.isNotEmpty()) {
            persistAll(store, missing, translations)
        }
        return readDisplayMaps(
            store = store,
            items = items,
            translations = translations,
            perItemShowOriginal = perItemShowOriginal,
            searchQuery = searchQuery,
            fillFromDisk = fillFromDisk,
        )
    }

    fun pickTitle(
        entry: FeedDisplayCopySidecarStore.StoredEntry,
        showOriginal: Boolean,
        translatedRaw: String?,
    ): String {
        if (!showOriginal) {
            val translated = entry.formattedTitleTranslated
            if (!translated.isNullOrBlank()) {
                if (translatedRaw.isNullOrBlank() ||
                    entry.rawTitleTranslatedFingerprint == translatedFingerprintOf(entry.link, translatedRaw)
                ) {
                    return translated
                }
            }
        }
        return entry.formattedTitleOriginal ?: entry.formattedTitle
    }

    fun resolveShowOriginal(
        entry: FeedDisplayCopySidecarStore.StoredEntry,
        explicit: Boolean?,
        translatedRaw: String?,
    ): Boolean {
        if (explicit != null) return explicit
        return entry.formattedTitleTranslated.isNullOrBlank() && translatedRaw.isNullOrBlank()
    }
}
