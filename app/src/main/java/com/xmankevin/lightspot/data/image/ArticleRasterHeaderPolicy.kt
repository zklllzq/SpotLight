package com.xmankevin.lightspot.data.image

/**
 * PNG / JPEG 文件头。普通静图在文件头就能定案，不必整文件做实况检测和增益图解码。
 * 读不到 IDAT / SOS，或头里有动图、增益图、动态照片标记，一律不当普通静图，留给原来的探测。
 * JPEG 动态照片的视频接在 EOI 之后，文件头看不到：还要文件以 EOI 结尾（[jpegTailIsEoi]）才算普通静图，
 * 与 [com.xmankevin.lightspot.data.media.LivePhotoDetector.findEmbeddedMp4Offset] 的静图口径一致。
 */
internal object ArticleRasterHeaderPolicy {
    const val HEADER_READ_BYTES = 64 * 1024

    fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'N'.code.toByte() &&
            bytes[3] == 'G'.code.toByte()

    fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()

    fun pixelSize(bytes: ByteArray): Pair<Int, Int>? = pngSize(bytes) ?: jpegSize(bytes)

    /** [tail] 为原图文件末尾几个字节；JPEG 没有它不能定案。 */
    fun isPlainStill(bytes: ByteArray, tail: ByteArray?): Boolean =
        pngIsPlainStill(bytes) || (jpegIsPlainStill(bytes) && tail != null && jpegTailIsEoi(tail))

    fun jpegTailIsEoi(tail: ByteArray): Boolean =
        tail.size >= 2 && tail[tail.size - 2] == 0xFF.toByte() && tail[tail.size - 1] == 0xD9.toByte()

    private fun pngSize(bytes: ByteArray): Pair<Int, Int>? {
        if (!isPng(bytes) || bytes.size < 24) return null
        if (chunkType(bytes, 12) != "IHDR") return null
        val width = u32(bytes, 16)
        val height = u32(bytes, 20)
        if (width !in 1..16384 || height !in 1..16384) return null
        return width to height
    }

    private fun pngIsPlainStill(bytes: ByteArray): Boolean {
        if (pngSize(bytes) == null) return false
        var index = 8
        while (index + 8 <= bytes.size) {
            val length = u32(bytes, index)
            val type = chunkType(bytes, index + 4) ?: return false
            if (type == "IDAT" || type == "IEND") return true
            if (type == "acTL" || type == "gdAT") return false
            if (length < 0 || index.toLong() + 12L + length > bytes.size) return false
            index += 12 + length
        }
        return false
    }

    private fun jpegSize(bytes: ByteArray): Pair<Int, Int>? {
        if (!isJpeg(bytes)) return null
        var index = 2
        var quarterTurn = false
        while (index + 8 < bytes.size) {
            if (bytes[index] != 0xFF.toByte()) return null
            val marker = bytes[index + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) return null
            if (marker in 0xD0..0xD8) {
                index += 2
                continue
            }
            val length = ((bytes[index + 2].toInt() and 0xFF) shl 8) or (bytes[index + 3].toInt() and 0xFF)
            if (length < 2 || index + 2 + length > bytes.size) return null
            if (marker == 0xE1) {
                // 解码按 EXIF 方向转正，5–8 是转了 90° 的，宽高要对调才和解码后一致。
                quarterTurn = quarterTurn || exifOrientation(bytes, index + 4, index + 2 + length) in 5..8
            }
            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                if (index + 9 >= bytes.size) return null
                val height = ((bytes[index + 5].toInt() and 0xFF) shl 8) or (bytes[index + 6].toInt() and 0xFF)
                val width = ((bytes[index + 7].toInt() and 0xFF) shl 8) or (bytes[index + 8].toInt() and 0xFF)
                if (width !in 1..16384 || height !in 1..16384) return null
                return if (quarterTurn) height to width else width to height
            }
            index += 2 + length
        }
        return null
    }

    private fun jpegIsPlainStill(bytes: ByteArray): Boolean {
        if (!isJpeg(bytes)) return false
        var index = 2
        var sawScan = false
        var gainMap = false
        while (index + 1 < bytes.size) {
            if (bytes[index] != 0xFF.toByte()) return false
            val marker = bytes[index + 1].toInt() and 0xFF
            if (marker == 0xDA) {
                sawScan = true
                break
            }
            if (marker == 0xD9) break
            if (marker in 0xD0..0xD8) {
                index += 2
                continue
            }
            if (index + 3 >= bytes.size) return false
            val length = ((bytes[index + 2].toInt() and 0xFF) shl 8) or (bytes[index + 3].toInt() and 0xFF)
            if (length < 2 || index + 2 + length > bytes.size) return false
            val text = String(bytes, index + 4, length - 2, Charsets.ISO_8859_1)
            if ("urn:iso:std:iso:ts:21496" in text || (marker == 0xE2 && "MPF\u0000" in text) ||
                JpegNotPlainXmpMarkers.any { it in text }
            ) {
                gainMap = true
            }
            index += 2 + length
        }
        return sawScan && !gainMap
    }

    /** APP1 段里 EXIF 的 Orientation（0x0112）；不是 EXIF 或读不到返回 0。[start]/[end] 为段数据起止。 */
    private fun exifOrientation(bytes: ByteArray, start: Int, end: Int): Int {
        if (end - start < 14) return 0
        if (String(bytes, start, 6, Charsets.ISO_8859_1) != "Exif\u0000\u0000") return 0
        val tiff = start + 6
        val little = when (String(bytes, tiff, 2, Charsets.ISO_8859_1)) {
            "II" -> true
            "MM" -> false
            else -> return 0
        }
        fun u16(at: Int): Int {
            if (at < tiff || at + 2 > end) return -1
            val a = bytes[at].toInt() and 0xFF
            val b = bytes[at + 1].toInt() and 0xFF
            return if (little) a or (b shl 8) else (a shl 8) or b
        }
        fun u32(at: Int): Long {
            val lo = u16(if (little) at else at + 2)
            val hi = u16(if (little) at + 2 else at)
            if (lo < 0 || hi < 0) return -1L
            return (hi.toLong() shl 16) or lo.toLong()
        }
        val ifd = u32(tiff + 4)
        if (ifd < 8 || tiff + ifd + 2 > end) return 0
        val ifdAt = tiff + ifd.toInt()
        val count = u16(ifdAt)
        for (i in 0 until count.coerceAtMost(64)) {
            val entry = ifdAt + 2 + i * 12
            if (entry + 12 > end) return 0
            if (u16(entry) == 0x0112) return u16(entry + 8).coerceAtLeast(0)
        }
        return 0
    }

    /** XMP 里写明是动态照片或增益图的标记。 */
    private val JpegNotPlainXmpMarkers = listOf("MotionPhoto", "MicroVideo", "Container:Directory", "hdrgm:")

    private fun chunkType(bytes: ByteArray, offset: Int): String? {
        if (offset < 0 || offset + 4 > bytes.size) return null
        return String(bytes, offset, 4, Charsets.US_ASCII)
    }

    private fun u32(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 4 > bytes.size) return -1
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
}
