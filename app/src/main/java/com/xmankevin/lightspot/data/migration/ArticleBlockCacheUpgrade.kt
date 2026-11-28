package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.model.ArticleBlock

/** 正文块磁盘缓存读时/批迁移：串联 EmbedWeb → EventCard、SvgBlock → ImageBlock、标题内插图拆块等升级。 */
object ArticleBlockCacheUpgrade {

    data class UpgradeResult(
        val blocks: List<ArticleBlock>,
        val changed: Boolean,
    )

    fun upgradeBlocks(
        blocks: List<ArticleBlock>,
        resolveSvgMarkup: (ArticleBlock.SvgBlock) -> String? = { block ->
            block.svgContent.takeIf { it.isNotBlank() }
        },
    ): UpgradeResult {
        val embed = ArticleBlockEmbedMigration.upgradeBlocks(blocks)
        val svg = ArticleBlockSvgImageMigration.upgradeBlocks(embed.blocks, resolveSvgMarkup)
        val structure = ArticleBlockStructureMigration.upgradeBlocks(svg.blocks)
        return UpgradeResult(
            blocks = structure.blocks,
            changed = embed.changed || svg.changed || structure.changed,
        )
    }
}
