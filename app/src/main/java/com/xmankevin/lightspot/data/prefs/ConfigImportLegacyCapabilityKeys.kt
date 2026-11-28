package com.xmankevin.lightspot.data.prefs

/**
 * 配置导入：legacy 能力键 → 现行能力键的归一规则（`home_read_later_organize` → `home_inbox_triage`、
 * `article_relevance_now` / `article_change_delta` → `article_quick_read`），以及四档→五档 forced level 映射。
 * 只做纯 Map 变换，不碰 DataStore；由 [ConfigExportImport] 与流式导入 handler 调用。
 */
internal object ConfigImportLegacyCapabilityKeys {

    /** 旧版「稍后阅读整理」能力键，已与 AI 分流合并。 */
    internal const val LEGACY_READ_LATER_ORGANIZE_CAPABILITY_KEY = "home_read_later_organize"
    internal const val INBOX_TRIAGE_CAPABILITY_KEY = "home_inbox_triage"
    /** 已并入 AI 速览（`article_quick_read`）的 legacy 能力键。 */
    internal const val LEGACY_ARTICLE_RELEVANCE_NOW_CAPABILITY_KEY = "article_relevance_now"
    internal const val LEGACY_ARTICLE_CHANGE_DELTA_CAPABILITY_KEY = "article_change_delta"
    internal const val ARTICLE_QUICK_READ_CAPABILITY_KEY = "article_quick_read"

    /**
     * 配置导入：将 legacy `article_relevance_now` / `article_change_delta` 映射到 `article_quick_read`；
     * quick_read 已有值时保留，仅丢弃 legacy 键。
     */
    internal fun normalizeLegacyArticleInsightCapabilityModelChoices(
        map: Map<String, String>,
    ): Map<String, String> {
        val out = map.toMutableMap()
        val legacyKeys = listOf(
            LEGACY_ARTICLE_RELEVANCE_NOW_CAPABILITY_KEY,
            LEGACY_ARTICLE_CHANGE_DELTA_CAPABILITY_KEY,
        )
        var fallback: String? = null
        for (key in legacyKeys) {
            out.remove(key)?.let { removed ->
                if (fallback == null) fallback = removed
            }
        }
        if (fallback != null && out[ARTICLE_QUICK_READ_CAPABILITY_KEY] == null) {
            out[ARTICLE_QUICK_READ_CAPABILITY_KEY] = fallback
        }
        return out
    }

    internal fun normalizeLegacyArticleInsightCapabilityForcedLevels(
        map: Map<String, Int>,
    ): Map<String, Int> {
        val out = map.toMutableMap()
        val legacyKeys = listOf(
            LEGACY_ARTICLE_RELEVANCE_NOW_CAPABILITY_KEY,
            LEGACY_ARTICLE_CHANGE_DELTA_CAPABILITY_KEY,
        )
        var fallback: Int? = null
        for (key in legacyKeys) {
            out.remove(key)?.let { removed ->
                if (fallback == null) fallback = removed
            }
        }
        if (fallback != null && out[ARTICLE_QUICK_READ_CAPABILITY_KEY] == null) {
            out[ARTICLE_QUICK_READ_CAPABILITY_KEY] = fallback
        }
        return out
    }

    internal fun normalizeLegacyCapabilityModelChoices(map: Map<String, String>): Map<String, String> =
        normalizeLegacyArticleInsightCapabilityModelChoices(
            normalizeLegacyReadLaterOrganizeCapabilityModelChoices(map),
        )

    internal fun normalizeLegacyCapabilityForcedLevels(map: Map<String, Int>): Map<String, Int> =
        normalizeLegacyArticleInsightCapabilityForcedLevels(
            normalizeLegacyReadLaterOrganizeCapabilityForcedLevels(map),
        )

    internal fun normalizeImportedCapabilityForcedLevels(
        map: Map<String, Int>,
        schema: Int? = null,
    ): Map<String, Int> {
        val legacy = normalizeLegacyCapabilityForcedLevels(map)
        val fiveTierSchema = schema == ConfigExportImport.CAPABILITY_FORCED_LEVEL_SCHEMA_V14617
        return legacy.mapValues { (_, level) ->
            val stored = if (!fiveTierSchema && level in 0..3) {
                ForcedBackendTier.mapFourTierToFive(level)
            } else {
                level
            }
            ForcedBackendTier.coerce(
                ForcedBackendTier.migrateStoredTierToFourTier(stored, fiveTierSchema = true),
            )
        }
    }

    /**
     * 配置导入：将 legacy `home_read_later_organize` 映射到 `home_inbox_triage`；
     * inbox 已有值时保留 inbox，仅丢弃 legacy 键。
     */
    internal fun normalizeLegacyReadLaterOrganizeCapabilityModelChoices(
        map: Map<String, String>,
    ): Map<String, String> {
        val legacy = map[LEGACY_READ_LATER_ORGANIZE_CAPABILITY_KEY] ?: return map
        val out = map.toMutableMap()
        out.remove(LEGACY_READ_LATER_ORGANIZE_CAPABILITY_KEY)
        if (out[INBOX_TRIAGE_CAPABILITY_KEY] == null) {
            out[INBOX_TRIAGE_CAPABILITY_KEY] = legacy
        }
        return out
    }

    internal fun normalizeLegacyReadLaterOrganizeCapabilityForcedLevels(
        map: Map<String, Int>,
    ): Map<String, Int> {
        val legacy = map[LEGACY_READ_LATER_ORGANIZE_CAPABILITY_KEY] ?: return map
        val out = map.toMutableMap()
        out.remove(LEGACY_READ_LATER_ORGANIZE_CAPABILITY_KEY)
        if (out[INBOX_TRIAGE_CAPABILITY_KEY] == null) {
            out[INBOX_TRIAGE_CAPABILITY_KEY] = legacy
        }
        return out
    }
}
