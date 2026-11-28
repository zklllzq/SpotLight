package com.xmankevin.lightspot.data.image

/**
 * 超级长图的解码结果是否能当最终画面。
 * 不看网址：同一套像素规则覆盖所有长图，禁止单链接特例。
 */
object LongImageDisplayPolicy {
    const val MinHeightOverWidth = 3f
    const val SharpWidthRatio = 0.85f

    enum class Frame { Loading, Final }

    fun acceptsAsFinal(
        decodedWidth: Int,
        decodedHeight: Int,
        paneWidthPx: Int,
        sourceWidth: Int = 0,
    ): Boolean {
        if (decodedWidth <= 0 || decodedHeight <= 0 || paneWidthPx <= 0) return false
        val superLong = decodedHeight.toFloat() / decodedWidth.toFloat() >= MinHeightOverWidth
        if (!superLong) return true
        val target = if (sourceWidth > 0) minOf(paneWidthPx, sourceWidth) else paneWidthPx
        return decodedWidth >= (target * SharpWidthRatio).toInt().coerceAtLeast(1)
    }

    fun frame(
        decodedWidth: Int,
        decodedHeight: Int,
        paneWidthPx: Int,
        sourceWidth: Int = 0,
    ): Frame =
        if (acceptsAsFinal(decodedWidth, decodedHeight, paneWidthPx, sourceWidth)) {
            Frame.Final
        } else {
            Frame.Loading
        }
}
