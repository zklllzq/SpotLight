package com.xmankevin.lightspot.data.article.livephoto

import com.xmankevin.lightspot.data.media.LivePhotoDetectResult
import java.util.concurrent.ConcurrentHashMap

/**
 * 正文图实况检测结果缓存（**不含**原文件字节）。
 *
 * 非实况 JPEG 禁止经 [LivePhotoSourceCache] 常驻数 MB 原件（爱范儿多图正文 → GC 数百 MB / 掉帧）。
 * 实况 / HEIF 仍写入 [LivePhotoSourceCache] 并保留字节。
 */
internal object LivePhotoArticleDetectCache {
    private val results = ConcurrentHashMap<String, LivePhotoDetectResult>()

    fun peek(url: String): LivePhotoDetectResult? = results[url]

    fun put(url: String, result: LivePhotoDetectResult) {
        if (url.isBlank()) return
        results[url] = result
    }
}
