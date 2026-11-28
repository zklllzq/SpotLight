package com.xmankevin.lightspot.core.migration

import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleTranslatedDisplayCopy
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.display.ArticleBlockFingerprint
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.articleBlocksJsonForDisplay

/**
 * `dcs_sidecars_v14807` 步骤的脏检 / 重写：Feed 卡标题、文章正文块、译文三类展示文案 sidecar，
 * 以 [DcsDirtyProbe] 按 formatter 版本 + schema + 原文指纹判脏；升级基线以下缺失 sidecar 也视为脏。
 * 仓库由步骤注入，本文件不读进程图。
 */
internal object LightSpotDcsSidecarRefresh {
    private const val TAG = "VersionAwareMigration"
    private const val DCS_SCHEMA = 1

    fun dcsTreatAbsentAsDirty(fromVersion: Int): Boolean =
        fromVersion < LightSpotMigrationManifest.TARGET_BASELINE

    suspend fun countDirtyDcs(repo: FeedRepository, fromVersion: Int): Int {
        val treatAbsent = dcsTreatAbsentAsDirty(fromVersion)
        val items = repo.getCachedOnly()
        val translations = repo.getTranslationMap()
        val feedStore = repo.feedDisplayCopySidecarStore()
        val blocks = repo.getArticleBlockCacheMap()
        var dirty = 0
        for (item in items) {
            val existing = feedStore.get(item.link)
            if (!treatAbsent && existing == null) continue
            val trans = translations[item.link]
            val needsPersist = FeedDisplayCopySidecarSync.sidecarNeedsPersist(
                existing,
                item,
                trans?.translatedTitle,
            )
            val probe = DcsDirtyProbe.probe(
                currentFormatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                storedFormatterVersion = existing?.formatterVersion,
                currentSchemaVersion = DCS_SCHEMA,
                storedSchemaVersion = DCS_SCHEMA.takeIf { existing != null },
                expectedFingerprint = FeedDisplayCopySidecarSync.rawFingerprint(item.title),
                storedFingerprint = existing?.rawTitleFingerprint,
                absentCountsAsDirty = treatAbsent,
            )
            if (needsPersist || probe.requiresWork) dirty++
        }
        for ((link, entry) in blocks) {
            if (entry.blockJson.isBlank()) continue
            val rawBlocks = runCatching { ArticleBlockJson.fromJson(entry.blockJson) }.getOrNull() ?: continue
            if (rawBlocks.isEmpty()) continue
            val sidecar = repo.peekArticleDisplayCopySidecarEntry(link)
            if (!treatAbsent && sidecar == null) continue
            val expected = ArticleBlockFingerprint.ofRawBlocks(rawBlocks)
            val probe = DcsDirtyProbe.probe(
                currentFormatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                storedFormatterVersion = sidecar?.formatterVersion,
                currentSchemaVersion = DCS_SCHEMA,
                storedSchemaVersion = sidecar?.let { DCS_SCHEMA },
                expectedFingerprint = expected,
                storedFingerprint = sidecar?.rawBlocksFingerprint,
                absentCountsAsDirty = treatAbsent,
            )
            if (probe.requiresWork) dirty++
        }
        for ((link, trans) in translations) {
            if (trans.translatedBody.isBlank()) continue
            val sidecar = repo.peekArticleDisplayCopySidecarEntry(link)
            if (!treatAbsent && sidecar == null) continue
            val expected = ArticleTranslatedDisplayCopy.rawFingerprint(trans.translatedBody)
            val probe = DcsDirtyProbe.probe(
                currentFormatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                storedFormatterVersion = sidecar?.formatterVersion,
                currentSchemaVersion = DCS_SCHEMA,
                storedSchemaVersion = sidecar?.let { DCS_SCHEMA },
                expectedFingerprint = expected,
                storedFingerprint = sidecar?.rawTranslatedBodyFingerprint,
                absentCountsAsDirty = treatAbsent,
            )
            if (probe.requiresWork) dirty++
        }
        return dirty
    }

    suspend fun refreshDisplayCopySidecarsV2(
        repo: FeedRepository,
        fromVersion: Int,
        reporter: MigrationReporter? = null,
    ): Int {
        val treatAbsent = dcsTreatAbsentAsDirty(fromVersion)
        val items = repo.getCachedOnly()
        val translations = repo.getTranslationMap()
        val feedStore = repo.feedDisplayCopySidecarStore()
        val blocks = repo.getArticleBlockCacheMap()
        var written = 0
        fun markWritten() {
            written++
            reporter?.onUnits(1)
        }
        DisplayCopyCache.clear()
        for (item in items) {
            val existing = feedStore.get(item.link)
            if (!treatAbsent && existing == null) continue
            val trans = translations[item.link]
            if (!FeedDisplayCopySidecarSync.sidecarNeedsPersist(existing, item, trans?.translatedTitle)) continue
            FeedDisplayCopySidecarSync.persistFromFeedItem(feedStore, item, trans?.translatedTitle)
            markWritten()
        }
        for ((link, entry) in blocks) {
            if (entry.blockJson.isBlank()) continue
            val rawBlocks = runCatching { ArticleBlockJson.fromJson(entry.blockJson) }.getOrNull() ?: continue
            if (rawBlocks.isEmpty()) continue
            val sidecar = repo.peekArticleDisplayCopySidecarEntry(link)
            if (!treatAbsent && sidecar == null) continue
            val fingerprint = ArticleBlockFingerprint.ofRawBlocks(rawBlocks)
            val probe = DcsDirtyProbe.probe(
                currentFormatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                storedFormatterVersion = sidecar?.formatterVersion,
                currentSchemaVersion = DCS_SCHEMA,
                storedSchemaVersion = sidecar?.let { DCS_SCHEMA },
                expectedFingerprint = fingerprint,
                storedFingerprint = sidecar?.rawBlocksFingerprint,
                absentCountsAsDirty = treatAbsent,
            )
            if (!probe.requiresWork) continue
            val formattedJson = DisplayCopyGateway.articleBlocksJsonForDisplay(entry.blockJson) ?: continue
            repo.saveArticleDisplayCopyBlockJson(link, formattedJson, fingerprint)
            markWritten()
        }
        for ((link, trans) in translations) {
            if (trans.translatedBody.isBlank()) continue
            val sidecar = repo.peekArticleDisplayCopySidecarEntry(link)
            if (!treatAbsent && sidecar == null) continue
            val expected = ArticleTranslatedDisplayCopy.rawFingerprint(trans.translatedBody)
            val probe = DcsDirtyProbe.probe(
                currentFormatterVersion = DisplayCopyCache.FORMATTER_VERSION,
                storedFormatterVersion = sidecar?.formatterVersion,
                currentSchemaVersion = DCS_SCHEMA,
                storedSchemaVersion = sidecar?.let { DCS_SCHEMA },
                expectedFingerprint = expected,
                storedFingerprint = sidecar?.rawTranslatedBodyFingerprint,
                absentCountsAsDirty = treatAbsent,
            )
            if (!probe.requiresWork) continue
            val rawBlocks = blocks[link]?.blockJson?.let { json ->
                runCatching { ArticleBlockJson.fromJson(json) }.getOrNull()
            }
            val original = sidecar?.blockJson?.takeIf { it.isNotBlank() }?.let {
                runCatching { ArticleBlockJson.fromJson(it) }.getOrNull()
            } ?: rawBlocks
            ArticleTranslatedDisplayCopy.resolveForUi(
                link = link,
                translatedBody = trans.translatedBody,
                originalBlocks = original,
                sidecarEntry = sidecar,
                persist = { json, fp ->
                    repo.saveArticleTranslatedDisplayCopy(link, json, fp)
                    markWritten()
                },
            )
        }
        Log.i(TAG, "refreshDisplayCopySidecarsV2: written=$written feed=${items.size} articles=${blocks.size}")
        return written
    }
}
