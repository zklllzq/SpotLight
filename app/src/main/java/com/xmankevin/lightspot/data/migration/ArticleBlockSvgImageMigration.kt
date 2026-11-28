package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.article.svg.SvgEmbeddedImageUrls

/**
 * 将磁盘/内存中含内嵌光栅 `<image href>` 的 [ArticleBlock.SvgBlock] 升级为 [ArticleBlock.ImageBlock]。
 */
object ArticleBlockSvgImageMigration {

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
        var changed = false
        val upgraded = blocks.flatMap { block ->
            when (block) {
                is ArticleBlock.SvgBlock -> upgradeSvg(block, resolveSvgMarkup)?.also { changed = true }
                    ?: listOf(block)
                is ArticleBlock.CollapsibleBlock -> {
                    val nested = upgradeBlocks(block.children, resolveSvgMarkup)
                    if (nested.changed) {
                        changed = true
                        listOf(block.copy(children = nested.blocks))
                    } else {
                        listOf(block)
                    }
                }
                else -> listOf(block)
            }
        }
        return UpgradeResult(blocks = upgraded, changed = changed)
    }

    fun needsUpgrade(blockJson: String): Boolean {
        if (!blockJson.contains("SvgBlock")) return false
        return runCatching {
            val raw = com.xmankevin.lightspot.data.model.ArticleBlockJson.fromJsonWithoutUpgrade(blockJson)
            upgradeBlocks(raw).changed
        }.getOrDefault(false)
    }

    /** 快速筛选：Sidecar 内联 markup 不在 JSON 里时也需 Worker 尝试解析。 */
    fun mayNeedSidecarUpgrade(blockJson: String): Boolean {
        if (!blockJson.contains("SvgBlock")) return false
        if (blockJson.contains("<image") && blockJson.contains("href")) return true
        return blockJson.contains("svgSidecarKey")
    }

    private fun upgradeSvg(
        block: ArticleBlock.SvgBlock,
        resolveSvgMarkup: (ArticleBlock.SvgBlock) -> String?,
    ): List<ArticleBlock>? {
        val markup = block.svgContent.takeIf { it.isNotBlank() } ?: resolveSvgMarkup(block)
        val rasterUrl = markup?.let { SvgEmbeddedImageUrls.preferredRasterUrl(it) } ?: return null
        return listOf(
            ArticleBlock.ImageBlock(
                url = rasterUrl,
                caption = null,
                width = block.width,
                height = block.height,
            ),
        )
    }
}
