package com.xmankevin.lightspot.data.image

/**
 * 从 AVIF 文件头读像素宽高，不必把整张图解出来。
 * 正文按这个宽度和栏宽里较小的那个去解，避免细图按整栏宽度建解码器。
 * 纯字节判定，零 IO；读盘在 [ArticleImageNoGainmapStore]。
 */
internal object ArticleAvifHeaderPolicy {
    const val HEAD_BYTES = 256 * 1024
    const val ISO_SNIFF_BYTES = 16
    private const val GainMapItemType = "tmap"
    private const val GainMapAuxMarker = "hdrgainmap"
    private val AvifBrands = setOf("avif", "avis")
    private val GenericHeifBrands = setOf("mif1", "msf1")
    private val HeicBrands = setOf("heic", "heix", "heim", "heis", "hevc", "hevx", "mihe")

    /**
     * ftyp 主品牌是 avif/avis；或主品牌是通用的 mif1/msf1、兼容品牌里有 avif/avis 且没有任何 HEIC 品牌。
     * AVIF 不是 HEIC，禁止当 HEIF 再走一遍系统 ImageDecoder。
     */
    fun isAvif(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        if (bytes[4] != 'f'.code.toByte() || bytes[5] != 't'.code.toByte() ||
            bytes[6] != 'y'.code.toByte() || bytes[7] != 'p'.code.toByte()
        ) {
            return false
        }
        val major = brandAt(bytes, 8)
        if (major in AvifBrands) return true
        if (major !in GenericHeifBrands) return false
        val boxEnd = u32(bytes, 0).takeIf { it in 16..4096 } ?: bytes.size
        val compatible = (16 until minOf(boxEnd, bytes.size) - 3 step 4).map { brandAt(bytes, it) }
        return compatible.any { it in AvifBrands } && compatible.none { it in HeicBrands }
    }

    private fun brandAt(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, 4, Charsets.ISO_8859_1).lowercase()

    /**
     * 网格图（iPhone HEIC、部分 AVIF）里先出现的是 512 见方的切块尺寸，整图尺寸在后面。
     * 取所有 ispe 里面积最大的那个，切块、缩略图、透明通道都不会比整图大。
     */
    fun pixelSize(bytes: ByteArray): Pair<Int, Int>? {
        val mark = byteArrayOf('i'.code.toByte(), 's'.code.toByte(), 'p'.code.toByte(), 'e'.code.toByte())
        var best: Pair<Int, Int>? = null
        var i = 4
        while (i + 16 <= bytes.size) {
            if (bytes[i] == mark[0] && bytes[i + 1] == mark[1] &&
                bytes[i + 2] == mark[2] && bytes[i + 3] == mark[3]
            ) {
                val payload = i + 4
                if (payload + 12 <= bytes.size) {
                    val width = u32(bytes, payload + 4)
                    val height = u32(bytes, payload + 8)
                    val valid = width in 1..16384 && height in 1..16384
                    val current = best
                    if (valid && (current == null || width.toLong() * height > current.first.toLong() * current.second)) {
                        best = width to height
                    }
                }
            }
            i++
        }
        return best
    }

    /** 解码目标宽度：知道原图像素宽就不要超过它，也不要超过正文栏。 */
    fun decodeWidthPx(sourceWidthPx: Int, columnWidthPx: Int): Int {
        val column = columnWidthPx.coerceAtLeast(1)
        if (sourceWidthPx <= 0) return column
        return minOf(sourceWidthPx, column)
    }

    /**
     * 文件头能证明这张 AVIF 没有增益图：ftyp 不带 tmap 品牌，meta 整段都在已读范围内，
     * 每个条目都写明类型且没有 tmap，也没有增益图辅助图标记。读不全、认不出一律 false，按原路做 HDR 探测。
     * AVIF 不会被认成实况或 HEIF（见 [com.xmankevin.lightspot.data.media.LivePhotoDetector]）。
     */
    fun isPlainStill(bytes: ByteArray): Boolean {
        if (!isAvif(bytes)) return false
        val ftypEnd = u32(bytes, 0).takeIf { it in 16..bytes.size } ?: return false
        val brands = listOf(8) + (16 until ftypEnd - 3 step 4)
        if (brands.any { brandAt(bytes, it) == GainMapItemType }) return false
        val meta = findBox(bytes, ftypEnd, bytes.size, "meta") ?: return false
        if (containsAscii(bytes, meta.payload, meta.end, GainMapAuxMarker)) return false
        val iinf = findBox(bytes, meta.payload + 4, meta.end, "iinf") ?: return false
        val types = itemTypes(bytes, iinf) ?: return false
        return types.isNotEmpty() && GainMapItemType !in types
    }

    /** 先读 [ISO_SNIFF_BYTES] 字节；是 ISO 容器（第 4–7 字节为 `ftyp`）才值得继续读到 [HEAD_BYTES]。 */
    fun isIsoContainerPrefix(prefix: ByteArray): Boolean =
        prefix.size >= ISO_SNIFF_BYTES && brandAt(prefix, 4) == "ftyp"

    private class IsoBox(val payload: Int, val end: Int)

    /** [from, until) 里按顺序走同级盒子找 [type]；盒子越界、尺寸到文件尾或认不出时返回 null。 */
    private fun findBox(bytes: ByteArray, from: Int, until: Int, type: String): IsoBox? {
        var pos = from
        while (pos + 8 <= until) {
            var size = u32(bytes, pos).toLong() and 0xffffffffL
            var header = 8
            if (size == 1L) {
                if (pos + 16 > until) return null
                size = (u32(bytes, pos + 8).toLong() and 0xffffffffL shl 32) or
                    (u32(bytes, pos + 12).toLong() and 0xffffffffL)
                header = 16
            }
            if (size < header || pos + size > until) return null
            val end = (pos + size).toInt()
            if (brandAt(bytes, pos + 4) == type) return IsoBox(pos + header, end)
            pos = end
        }
        return null
    }

    /** iinf 里每个 infe 的条目类型；条目数对不上或有旧版不带类型的 infe 时返回 null。 */
    private fun itemTypes(bytes: ByteArray, iinf: IsoBox): List<String>? {
        var pos = iinf.payload
        if (pos + 4 > iinf.end) return null
        val version = bytes[pos].toInt() and 0xff
        pos += 4
        val countBytes = if (version == 0) 2 else 4
        if (pos + countBytes > iinf.end) return null
        val count = if (version == 0) {
            ((bytes[pos].toInt() and 0xff) shl 8) or (bytes[pos + 1].toInt() and 0xff)
        } else {
            u32(bytes, pos)
        }
        pos += countBytes
        val types = ArrayList<String>()
        while (pos < iinf.end) {
            val infe = findBox(bytes, pos, iinf.end, "infe") ?: return null
            var q = infe.payload
            if (q + 4 > infe.end) return null
            val infeVersion = bytes[q].toInt() and 0xff
            if (infeVersion < 2) return null
            q += 4 + (if (infeVersion == 2) 2 else 4) + 2
            if (q + 4 > infe.end) return null
            types += brandAt(bytes, q)
            pos = infe.end
        }
        return types.takeIf { it.size == count }
    }

    private fun containsAscii(bytes: ByteArray, from: Int, until: Int, text: String): Boolean {
        val needle = text.toByteArray(Charsets.ISO_8859_1)
        var i = from
        while (i + needle.size <= until) {
            var match = true
            for (j in needle.indices) {
                if (bytes[i + j] != needle[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
            i++
        }
        return false
    }

    private fun u32(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)
    }
}
