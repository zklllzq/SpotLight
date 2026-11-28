package com.xmankevin.lightspot.cli

/**
 * 用户操作目录。每条必须写明竖屏链与横屏链。
 * 条目由 [CliProductSurface] 生成。未接线的条目调用时失败并写清「未接线」，不得装成功。
 */
object CliCatalog {
    val entries: List<CliCatalogEntry> = CliProductSurface.catalog

    val byId: Map<String, CliCatalogEntry> = entries.associateBy { it.id }

    fun get(id: String): CliCatalogEntry? = byId[id]

    fun requireRegistered(id: String): CliCatalogEntry =
        byId[id] ?: error("未登记命令: $id")
}
