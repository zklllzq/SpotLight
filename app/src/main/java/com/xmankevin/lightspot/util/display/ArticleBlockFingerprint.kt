package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import java.security.MessageDigest

/** raw 正文块 canonical JSON 的 SHA-256 指纹（sidecar 失效判定）。 */
object ArticleBlockFingerprint {

    fun ofRawBlocks(blocks: List<ArticleBlock>): String =
        digest(ArticleBlockJson.toJson(blocks))

    fun ofRawBlockJson(blockJson: String): String =
        digest(blockJson.trim())

    private fun digest(payload: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val hash = md.digest(payload.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }
}
