package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.SpanSegment

/** [DisplayCopyGateway] 的文章层接口：依赖文章块 / span / sidecar 业务类型，留在 app 层，调用仍写 `DisplayCopyGateway.xxx`。 */
fun DisplayCopyGateway.formatSpansForDisplay(spans: List<SpanSegment>, kind: DisplayTextKind): List<SpanSegment> =
    DisplayCopySpanCoalescer.formatSpansForDisplay(spans, kind)

fun DisplayCopyGateway.articleBlocksForDisplay(blocks: List<ArticleBlock>): List<ArticleBlock> =
    DisplayArticleBlocksFormatter.formatBlocksForDisplay(blocks)

fun DisplayCopyGateway.articleBlocksJsonForDisplay(blockJson: String): String? =
    DisplayArticleBlocksFormatter.formatBlocksJsonForDisplay(blockJson)

/**
 * 文章正文展示块解析：sidecar 命中（指纹一致 + table 策略）则复用，否则经 Gateway 格式化并持久化。
 * 旧 sidecar 无指纹或指纹不匹配时按 link lazy 重算，不阻塞冷启动全量迁移。
 */
suspend fun DisplayCopyGateway.resolveArticleBlocksForUi(
    rawBlocks: List<ArticleBlock>?,
    sidecarEntry: ArticleDisplayCopySidecarStore.StoredEntry?,
    persistSidecar: suspend (displayBlockJson: String, rawBlocksFingerprint: String) -> Unit,
): List<ArticleBlock>? {
    if (rawBlocks == null || rawBlocks.isEmpty()) return rawBlocks
    val rawFingerprint = ArticleBlockFingerprint.ofRawBlocks(rawBlocks)
    sidecarEntry?.let { entry ->
        if (entry.rawBlocksFingerprint == rawFingerprint) {
            val parsed = ArticleBlockJson.fromJson(entry.blockJson)
            if (parsed.isNotEmpty() &&
                !ArticleDisplaySidecarPolicy.shouldPreferRawBlocksOverStaleSidecar(rawBlocks, parsed)
            ) {
                return parsed
            }
        }
    }
    val formatted = articleBlocksForDisplay(rawBlocks)
    persistSidecar(ArticleBlockJson.toJson(formatted), rawFingerprint)
    return formatted
}
