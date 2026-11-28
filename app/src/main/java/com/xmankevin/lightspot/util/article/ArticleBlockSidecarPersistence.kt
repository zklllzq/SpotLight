package com.xmankevin.lightspot.util.article
import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.model.ArticleBlock

object ArticleBlockSidecarPersistence {
    /** 解析阶段允许的最大 inline SVG 字符数；超过则不生成 SvgBlock。 */
    const val MAX_INLINE_SVG_MARKUP_CHARS = 512_000

    /** 写入 blockJson 时仍 inline 的上限；更大则外置 sidecar。 */
    const val MAX_SVG_INLINE_IN_BLOCK_JSON = 32_000

    fun prepareBlocksForCache(
        link: String,
        blocks: List<ArticleBlock>,
        sidecarStore: SvgMarkupSidecarStore,
    ): List<ArticleBlock> = blocks.mapIndexed { index, block ->
        if (block is ArticleBlock.SvgBlock) prepareSvgBlockForCache(link, index, block, sidecarStore) else block
    }

    private fun prepareSvgBlockForCache(
        link: String,
        blockIndex: Int,
        block: ArticleBlock.SvgBlock,
        sidecarStore: SvgMarkupSidecarStore,
    ): ArticleBlock.SvgBlock {
        val markup = resolveSvgMarkup(block, sidecarStore) ?: return block
        if (markup.length <= MAX_SVG_INLINE_IN_BLOCK_JSON) {
            return block.copy(svgContent = markup, svgSidecarKey = null)
        }
        val key = sidecarStore.write(link, blockIndex, markup)
        return block.copy(svgContent = "", svgSidecarKey = key)
    }

    fun resolveSvgMarkup(
        block: ArticleBlock.SvgBlock,
        sidecarStore: SvgMarkupSidecarStore,
    ): String? {
        block.svgSidecarKey?.let { key ->
            sidecarStore.read(key)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return block.svgContent.takeIf { it.isNotBlank() }
    }

    fun collectSidecarKeys(blocks: List<ArticleBlock>): List<String> =
        blocks.filterIsInstance<ArticleBlock.SvgBlock>()
            .mapNotNull { it.svgSidecarKey?.takeIf { k -> k.isNotBlank() } }
}
