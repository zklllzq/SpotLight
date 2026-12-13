package com.xmankevin.lightspot.cli

/**
 * 用户操作目录。每条必须写明竖屏链与横屏链。
 * 条目由 [CliProductSurface] 生成。文章与 PDF 共用 article.open / article.open.by_link，
 * 加载、空内容和失败是同一阅读面的显示状态，不另设跳过加载的命令。
 * article.menu.translate 共用原译切换，PDF 按段落重排后的阅读位置切换。
 * article.pdf.favorite.toggle 点击浮卡开合按钮，星标沿用正文主题色，文字和箭头跟随页码。
 * article.pdf.scrub 的百分比为当前版本实际可滚距离的比例，含段落扩展、页下补译和续页。
 * 未接线的条目调用时失败并写清「未接线」，不得装成功。
 */
object CliCatalog {
    val entries: List<CliCatalogEntry> = CliProductSurface.catalog

    val byId: Map<String, CliCatalogEntry> = entries.associateBy { it.id }

    fun get(id: String): CliCatalogEntry? = byId[id]

    fun requireRegistered(id: String): CliCatalogEntry =
        byId[id] ?: error("未登记命令: $id")
}
