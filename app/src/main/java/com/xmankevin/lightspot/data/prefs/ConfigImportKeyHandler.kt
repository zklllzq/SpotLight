package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.stream.JsonStreamReadEngine
import com.xmankevin.lightspot.data.json.stream.decode
import com.xmankevin.lightspot.data.prefs.core.ExportableStore
import com.xmankevin.lightspot.data.prefs.core.ExportableStoreRegistry

/** 流式导入单个顶层键的处理体：读完该键的整个 JSON 值并写入 state / store。 */
internal typealias ConfigImportKeyApply = suspend (
    jsonReader: JsonStreamReadEngine,
    deps: ConfigImportStreamDependencies,
    state: ConfigImportStreamState,
    progress: ConfigImportProgressReporter,
) -> Unit

/**
 * 个人配置导出 JSON 的一个顶层键 = 一个可导入 store。
 * [storeId] 即顶层键名；注册表 [ConfigImportStoreRegistry] 由 handler 列表推导已知键集合。
 */
internal class ConfigImportKeyHandler(
    val key: String,
    val apply: ConfigImportKeyApply,
) : ExportableStore {
    override val storeId: String get() = key
}

/**
 * 流式导入注册表：顶层键 → [ConfigImportKeyHandler]。
 * handler 按领域分文件：[configImportContentHandlers] / [configImportAiHandlers] / [configImportPodcastHandlers]。
 * 新增导出字段时只需在对应领域文件登记 handler，禁止再回到 `when(name)` 枚举。
 */
internal object ConfigImportStoreRegistry {
    /** 旧包已废弃的顶层字段：静默跳过，不计入「未知 store」。 */
    val ignoredLegacyKeys: Set<String> = setOf(
        "article_summaries",
        "selected_source_filter",
    )

    /** 导出 schema：旧包只有 `version`，1.4.9.03+ 同时写 `schema_version`（同值）。 */
    private val schemaHandlers: List<ConfigImportKeyHandler> = listOf("version", "schema_version").map { key ->
        ConfigImportKeyHandler(key) { jsonReader, _, state, _ -> state.version = jsonReader.nextInt() }
    }

    val registry: ExportableStoreRegistry<ConfigImportKeyHandler> = ExportableStoreRegistry(
        stores = schemaHandlers + configImportContentHandlers + configImportAiHandlers + configImportPodcastHandlers,
        ignoredLegacyKeys = ignoredLegacyKeys,
    )
}
