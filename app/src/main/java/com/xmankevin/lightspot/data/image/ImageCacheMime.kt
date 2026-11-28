package com.xmankevin.lightspot.data.image

/** Base64 前缀 → MIME；供 Repository data URI 解析复用。 */
internal object ImageCacheMime {

    fun mimeFromBase64Prefix(base64: String): String = when {
        base64.startsWith("/9j/") -> "image/jpeg"
        base64.startsWith("iVBOR") -> "image/png"
        base64.startsWith("R0lGO") -> "image/gif"
        base64.startsWith("UklGR") -> "image/webp"
        // 1.4.7.09 局部 HDR：HEIC/AVIF ftyp box best-effort 嗅探（前 4 字节为 box size，base64 前缀不固定，
        // 此处按常见 HEIC/AVIF ftyp 起始前缀 best-effort；不可靠时回落 jpeg，由解码器决定 gainmap 保留）。
        // JPEG_R（Ultra HDR JPEG）base64 前缀同 JPEG "/9j/"，无法从前缀区分；gainmap 由解码器保留。
        base64.startsWith("AAAAG") -> "image/heic"
        base64.startsWith("AAAAF") -> "image/avif"
        else -> "image/jpeg"
    }

    fun dataUriFromBase64(base64: String): String? {
        if (base64.isBlank()) return null
        val mime = mimeFromBase64Prefix(base64)
        val dataUri = "data:$mime;base64,$base64"
        if (!dataUri.startsWith("data:") || !dataUri.contains(";base64,")) return null
        if (dataUri.length <= "data:image/jpeg;base64,".length) return null
        return dataUri
    }
}
