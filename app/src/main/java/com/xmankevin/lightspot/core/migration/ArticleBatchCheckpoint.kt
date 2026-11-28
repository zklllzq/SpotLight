package com.xmankevin.lightspot.core.migration

/**
 * 正文块 / 日程卡 / SVG 共用的批次游标。失败后从上一安全 checkpoint 续跑。
 */
object ArticleBatchCheckpoint {
    const val BATCH_SIZE = 80

    fun nextLinks(sortedLinks: List<String>, lastProcessedLink: String?): List<String> {
        // pending 会随成功写入缩小；上一批最后一条通常已不在列表里。
        // 若仍按「稳定全表 + dropWhile」切，会把剩余工作整表丢掉，随后校验失败。
        val rest = if (lastProcessedLink == null || lastProcessedLink !in sortedLinks) {
            sortedLinks
        } else {
            sortedLinks.dropWhile { it != lastProcessedLink }.drop(1)
        }
        return rest.take(BATCH_SIZE)
    }

    fun encode(lastLink: String?): String? = lastLink?.takeIf { it.isNotBlank() }

    fun decode(checkpoint: String?): String? = checkpoint?.takeIf { it.isNotBlank() }

    fun isComplete(batchSize: Int): Boolean = batchSize < BATCH_SIZE
}
