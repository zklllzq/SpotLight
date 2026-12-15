package com.xmankevin.lightspot.data.image

/**
 * 带 Referer 的请求失败后改为不带 Referer 重试，像素记在 `_noref` 变体键上。
 * 加载、缓存清理保留列表、视频封面删除必须认同一把变体键，否则重试得到的像素会被当孤儿清掉。
 */
object ImageNoRefererRetryPolicy {
    private const val SUFFIX = "_noref"

    fun retryKey(baseDiskKey: String): String = baseDiskKey + SUFFIX

    fun keyWithRetryVariant(baseDiskKey: String): List<String> = listOf(baseDiskKey, retryKey(baseDiskKey))

    /** 只有变体键有缓存时直接从不带 Referer 开始，不再把同一地址重新拉一遍网络。 */
    fun shouldStartWithoutReferer(baseDiskKey: String?, cacheHas: (String) -> Boolean): Boolean {
        if (baseDiskKey.isNullOrBlank()) return false
        if (cacheHas(baseDiskKey)) return false
        return cacheHas(retryKey(baseDiskKey))
    }
}
