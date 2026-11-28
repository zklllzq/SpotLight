package com.xmankevin.lightspot.data.image

/**
 * 超长图按栏宽取样、按固定高度分块。
 * 块数跟原图高度走，键不按像素宽度展开。
 */
object LongImageTilePolicy {
    const val DecodedTileHeightPx = 2048
    private const val ByteBudget = 64L * 1024L * 1024L

    data class SourceRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun isSuperLong(sourceWidth: Int, sourceHeight: Int): Boolean {
        if (sourceWidth <= 0 || sourceHeight <= 0) return false
        return sourceHeight.toFloat() / sourceWidth.toFloat() >= LongImageDisplayPolicy.MinHeightOverWidth
    }

    fun inSampleSize(sourceWidth: Int, sourceHeight: Int, paneWidthPx: Int): Int {
        if (sourceWidth <= 1 || paneWidthPx <= 1) return 1
        val floor = (
            minOf(sourceWidth, paneWidthPx) * LongImageDisplayPolicy.SharpWidthRatio
            ).toInt().coerceAtLeast(1)
        var sample = 1
        while (sourceWidth / (sample * 2) >= floor) sample *= 2
        while (sample < 32 && byteSize(sourceWidth, sourceHeight, sample * 2) > ByteBudget) {
            val next = sample * 2
            if (sourceWidth / next < floor) break
            sample = next
        }
        return sample
    }

    fun sourceTiles(sourceWidth: Int, sourceHeight: Int, sample: Int): List<SourceRect> {
        if (sourceWidth <= 0 || sourceHeight <= 0 || sample <= 0) return emptyList()
        val band = DecodedTileHeightPx * sample
        val tiles = ArrayList<SourceRect>()
        var top = 0
        while (top < sourceHeight) {
            val bottom = minOf(top + band, sourceHeight)
            tiles.add(SourceRect(0, top, sourceWidth, bottom))
            if (bottom == top) break
            top = bottom
        }
        return tiles
    }

    private fun byteSize(sourceWidth: Int, sourceHeight: Int, sample: Int): Long {
        val width = (sourceWidth / sample).coerceAtLeast(1).toLong()
        val height = (sourceHeight / sample).coerceAtLeast(1).toLong()
        return width * height * 4L
    }
}
