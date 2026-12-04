package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.util.hash.sha256Hex

/** raw 正文块 canonical JSON 的 SHA-256 指纹（sidecar 失效判定）。 */
object ArticleBlockFingerprint {

    fun ofRawBlocks(blocks: List<ArticleBlock>): String =
        sha256Hex(ArticleBlockJson.toJson(blocks))

    fun ofRawBlockJson(blockJson: String): String =
        sha256Hex(blockJson.trim())
}
