package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.ArticleBlock

/** sidecar 与 raw 块一致性策略（table 结构升级等）。 */
object ArticleDisplaySidecarPolicy {

    fun shouldPreferRawBlocksOverStaleSidecar(
        rawBlocks: List<ArticleBlock>,
        sidecarBlocks: List<ArticleBlock>,
    ): Boolean {
        val rawHasTable = rawBlocks.any { it is ArticleBlock.TableBlock }
        if (!rawHasTable) return false
        return sidecarBlocks.isEmpty() || sidecarBlocks.none { it is ArticleBlock.TableBlock }
    }
}
