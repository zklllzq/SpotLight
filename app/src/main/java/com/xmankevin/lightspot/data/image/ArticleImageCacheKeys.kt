package com.xmankevin.lightspot.data.image

/** 正文图片 Coil preview / full 双键，保证正文与全屏复用同一 HD 缓存。 */
object ArticleImageCacheKeys {

    /**
     * 7 天 prune 保留/驱逐时采样的正文 preview 屏宽（px）。
     * 稀疏步进 + 已知离群宽度（如 1205）；禁止稠密 IntRange（冷启动 keep-set 会 OOM）。
     * 运行时 [preview] 将 [screenWidthPx] 对齐到 [PreviewKeyBucketSize] 分桶，旋转后 pane 宽微调仍命中同一 key。
     */
    val previewKeepWidthSamplesPx: List<Int> = buildPreviewKeepWidthSamplesPx()

    /** preview cache key 宽度分桶步进（px）；与 [buildPreviewKeepWidthSamplesPx] 步进一致。 */
    const val PreviewKeyBucketSize = 40

    /**
     * preview 键：宽度对齐到 [PreviewKeyBucketSize] 后再入 key，
     * 避免横竖屏 pane 宽差几个 px 就 miss memory cache、触发重新 decode。
     */
    fun preview(url: String, screenWidthPx: Int): String {
        val bucketed = (screenWidthPx.coerceAtLeast(1) / PreviewKeyBucketSize) * PreviewKeyBucketSize
        return "img_${url}_preview_$bucketed"
    }

    fun full(url: String): String = "img_${url}_full"

    fun isPreviewDiskCacheKey(diskCacheKey: String): Boolean =
        diskCacheKey.contains("_preview_")

    /** full + 稀疏 preview 采样键（prune keep / evict 共用）。 */
    fun coilKeysForHttpImageUrl(url: String): Set<String> {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return emptySet()
        val samples = previewKeepWidthSamplesPx
        val keys = LinkedHashSet<String>(samples.size + 1)
        keys.add(full(trimmed))
        for (widthPx in samples) {
            keys.add(preview(trimmed, widthPx))
        }
        return keys
    }

    private fun buildPreviewKeepWidthSamplesPx(): List<Int> {
        val out = LinkedHashSet<Int>()
        var w = 280
        while (w <= 1600) {
            out.add(w)
            w += 40
        }
        out.add(1205)
        return out.sorted()
    }
}
