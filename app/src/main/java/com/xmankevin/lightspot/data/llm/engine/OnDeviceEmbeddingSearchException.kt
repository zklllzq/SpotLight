package com.xmankevin.lightspot.data.llm.engine

import com.xmankevin.lightspot.data.llm.policy.OnDeviceFailureMessages
/** 端侧语义搜索 Embedding 加载/编码失败（禁止 silent 回退为关键词结果）。 */
class OnDeviceEmbeddingSearchException(
    message: String,
    val kind: Kind,
) : Exception(message) {

    enum class Kind {
        LOAD,
        ENCODE,
    }

    companion object {
        fun loadFailed(): OnDeviceEmbeddingSearchException =
            OnDeviceEmbeddingSearchException(OnDeviceFailureMessages.forLoadFailed(), Kind.LOAD)

        fun encodeFailed(): OnDeviceEmbeddingSearchException =
            OnDeviceEmbeddingSearchException(OnDeviceFailureMessages.forEmbedEncodeFailed(), Kind.ENCODE)
    }
}
