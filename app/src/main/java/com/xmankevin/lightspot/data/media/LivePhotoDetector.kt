package com.xmankevin.lightspot.data.media

import android.util.Log
import com.xmankevin.lightspot.data.image.ArticleAvifHeaderPolicy

enum class LivePhotoVendor {
    Apple,
    Google,
    Samsung,
    Huawei,
    Xiaomi,
    Oppo,
    Vivo,
    HarmonyOs,
    Unknown,
}

data class LivePhotoDetectResult(
    val vendor: LivePhotoVendor,
    val isLive: Boolean,
    val embeddedMp4Offset: Int? = null,
    /** HEIC/HEIF 静图：必须走 ImageDecoder 查看，禁止当成「不支持」。 */
    val isHeifStill: Boolean = false,
)

/**
 * 市面实况/动态照片容器：
 * - Google / 三星 / 华米 / OPPO / vivo：JPEG + 尾嵌 MP4（[embeddedMp4Offset]）
 * - Apple Live Photo：HEIC 静图 + 成对 MOV。HEIC **必须**能查看；播放走成对 MOV，不是 JPEG 式逐字节扫 mdat 假 ftyp
 *
 * [isHeifStill] 为 true 时封面走 ImageDecoder / [HdrStillBitmapDecoder]，与有没有嵌入 MP4 无关。
 * [isLive]：JPEG 尾嵌 MP4，或 Apple HEIC Live Photo（成对 MOV 由宿主喂 [videoBytes]）。
 */
object LivePhotoDetector {
    private const val TAG = "LivePhotoDetector"
    /** 非 JPEG / 找不到 EOI 时，仅在文件尾部窗口搜 ftyp（实况尾嵌不会跑到更前）。 */
    private const val EmbeddedMp4TailSearchMaxBytes = 2 * 1024 * 1024
    private val MicroVideoOffsetRegex =
        Regex("""microvideooffset[^0-9]{0,8}(\d{3,})""", RegexOption.IGNORE_CASE)

    fun detect(bytes: ByteArray, fileName: String? = null): LivePhotoDetectResult {
        val iso = looksLikeHeifOrIsoBmff(bytes)
        val heif = iso && !ArticleAvifHeaderPolicy.isAvif(bytes)
        val hay = buildHaystack(bytes, fileName)
        val vendor = when {
            looksLikeAppleHeic(bytes) -> LivePhotoVendor.Apple
            else -> classifyVendor(hay, fileName)
        }
        // 先吃 XMP MicroVideoOffset（头/尾 haystack），禁止先做整文件 ftyp 扫描。
        val offset = if (iso) {
            null
        } else {
            parseMicroVideoOffset(bytes, hay) ?: findEmbeddedMp4Offset(bytes)
        }
        val appleHeicLive = heif && vendor == LivePhotoVendor.Apple
        val isLive = offset != null || appleHeicLive
        runCatching {
            Log.i(
                TAG,
                "detect vendor=$vendor isLive=$isLive heif=$heif mp4Offset=$offset file=$fileName bytes=${bytes.size} hex=${hexDump(bytes)}",
            )
        }
        return LivePhotoDetectResult(
            vendor = vendor,
            isLive = isLive,
            embeddedMp4Offset = offset,
            isHeifStill = heif,
        )
    }

    /**
     * JPEG 尾嵌 MP4 的 ftyp 起点。
     *
     * **禁止**从文件头对整文件做 ftyp 逐字节扫描（爱范儿多图 × 数 MB 静图 → 进页卡死）。
     * - 静图（EOI 贴文件尾）→ O(1) null
     * - 尾嵌：自头找**首个** EOI，仅在其后搜 ftyp（扫视频区，不扫整段 JPEG 像素）
     * - 非 JPEG：仅尾部窗口兜底
     */
    fun findEmbeddedMp4Offset(bytes: ByteArray): Int? {
        // HEIC 自身 offset 0 就是 ftyp。禁止逐字节扫 mdat（卡死/误判）。
        // HEIC 静图查看与 Apple 成对 MOV 播放不走这条 JPEG 尾嵌路径。
        if (looksLikeHeifOrIsoBmff(bytes)) return null
        if (bytes.size < 10) return null
        if (isJpegSoi(bytes)) {
            if (bytes[bytes.size - 2] == 0xFF.toByte() &&
                bytes[bytes.size - 1] == 0xD9.toByte()
            ) {
                return null
            }
            val afterEoi = findFirstJpegEoiEndExclusive(bytes) ?: return findFtypBoxStart(
                bytes,
                fromInclusive = (bytes.size - EmbeddedMp4TailSearchMaxBytes).coerceAtLeast(1),
            )
            return findFtypBoxStart(bytes, fromInclusive = afterEoi.coerceAtLeast(1))
        }
        return findFtypBoxStart(
            bytes,
            fromInclusive = (bytes.size - EmbeddedMp4TailSearchMaxBytes).coerceAtLeast(1),
        )
    }

    /** JPEG 仍图字节数（含 EOI）。解码封面时只喂这一段，避免尾随 MP4 让部分机型 decode 失败。 */
    fun jpegStillEndExclusive(bytes: ByteArray): Int? {
        if (!isJpegSoi(bytes)) return null
        val offset = findEmbeddedMp4Offset(bytes)
        if (offset != null && offset > 1 &&
            bytes[offset - 2] == 0xFF.toByte() && bytes[offset - 1] == 0xD9.toByte()
        ) {
            return offset
        }
        return findFirstJpegEoiEndExclusive(bytes)
    }

    private fun isJpegSoi(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()

    /** 自头向后找首个 JPEG EOI（FF D9）之后的下标。 */
    private fun findFirstJpegEoiEndExclusive(bytes: ByteArray): Int? {
        var i = 0
        val last = bytes.size - 1
        while (i < last) {
            if (bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD9.toByte()) {
                return i + 2
            }
            i++
        }
        return null
    }

    private fun findFtypBoxStart(bytes: ByteArray, fromInclusive: Int): Int? {
        var i = fromInclusive.coerceAtLeast(0)
        val last = bytes.size - 8
        while (i <= last) {
            // i==0 是 HEIC/MP4 容器自身，不是 JPEG 尾部嵌入片
            if (i > 0 &&
                bytes[i + 4] == 'f'.code.toByte() &&
                bytes[i + 5] == 't'.code.toByte() &&
                bytes[i + 6] == 'y'.code.toByte() &&
                bytes[i + 7] == 'p'.code.toByte()
            ) {
                return i
            }
            i++
        }
        return null
    }

    fun hexDump(bytes: ByteArray, limit: Int = 128): String {
        val n = minOf(bytes.size, limit)
        val sb = StringBuilder(n * 3)
        for (i in 0 until n) {
            val hex = bytes[i].toInt().and(0xFF).toString(16).padStart(2, '0')
            sb.append(hex)
            if (i != n - 1) sb.append(' ')
        }
        return sb.toString()
    }

    private fun buildHaystack(bytes: ByteArray, fileName: String?): String {
        // XMP 在文件头，厂商尾块在文件尾。禁止再把整份 4MB 二进制转 String，主线程/进页会直接卡死。
        val head = minOf(bytes.size, 256 * 1024)
        val tail = minOf(bytes.size, 256 * 1024)
        return buildString(head + tail + 64) {
            append(fileName.orEmpty())
            append(' ')
            append(String(bytes, 0, head, Charsets.ISO_8859_1))
            if (bytes.size > head) {
                append(String(bytes, bytes.size - tail, tail, Charsets.ISO_8859_1))
            }
        }.lowercase()
    }

    private fun classifyVendor(lower: String, fileName: String?): LivePhotoVendor {
        val name = fileName.orEmpty().uppercase()
        return when {
            "apple_live_photo" in lower ||
                "com.apple.quicktime.live-photo" in lower ||
                "apple:livephoto" in lower ||
                "livephotovideoindex" in lower -> LivePhotoVendor.Apple
            "hwcamera:livephoto" in lower ||
                "huawei:livephoto" in lower -> LivePhotoVendor.Huawei
            "xiaomi:motionphoto" in lower ||
                "micamera:" in lower ||
                "ns.xiaomi.com" in lower -> LivePhotoVendor.Xiaomi
            "vivo:livephoto" in lower ||
                "vivo:motionphoto" in lower -> LivePhotoVendor.Vivo
            "oppo:livephoto" in lower ||
                "oplus:livephoto" in lower ||
                "oppo:motionphoto" in lower ||
                "opcamera:" in lower ||
                "olivephotoversion" in lower ||
                "ns.oplus.com" in lower -> LivePhotoVendor.Oppo
            "harmonyos" in lower && ("live-photo" in lower || "motionphoto" in lower) ->
                LivePhotoVendor.HarmonyOs
            "motionphoto_data" in lower ||
                "sefheader" in lower ||
                "sefh" in lower ||
                "seft" in lower -> LivePhotoVendor.Samsung
            "ftypheic" in lower && "iphone" in lower -> LivePhotoVendor.Apple
            "gcamera:motionphoto" in lower ||
                "gcamera:microvideo" in lower ||
                "item:semantic=\"motionphoto\"" in lower ||
                name.startsWith("MVIMG") ||
                (name.startsWith("PXL_") && "MOTION" in name) -> LivePhotoVendor.Google
            else -> LivePhotoVendor.Unknown
        }
    }

    fun looksLikeHdrVideo(bytes: ByteArray, mp4Offset: Int): Boolean {
        if (mp4Offset < 0 || mp4Offset + 8 >= bytes.size) return false
        // moov 通常在片头或片尾。禁止从 offset 扫到 EOF（验证页 composition 里扫十几 MB 会掉帧）。
        val headEnd = minOf(bytes.size, mp4Offset + 512 * 1024)
        val tailStart = maxOf(mp4Offset, bytes.size - 256 * 1024)
        return hdrVideoNeedleHit(bytes, mp4Offset, headEnd) ||
            (tailStart >= headEnd && hdrVideoNeedleHit(bytes, tailStart, bytes.size))
    }

    private fun hdrVideoNeedleHit(bytes: ByteArray, from: Int, toExclusive: Int): Boolean {
        val needles = arrayOf("hvc1", "hev1", "dvh1", "dvhe", "hdr10", "clli", "mdcv")
        for (needle in needles) {
            if (containsAscii(bytes, from, toExclusive, needle)) return true
        }
        return false
    }

    private fun containsAscii(bytes: ByteArray, from: Int, toExclusive: Int, needle: String): Boolean {
        val n = needle.length
        val last = toExclusive - n
        if (from > last) return false
        val b0 = needle[0].code.toByte()
        var i = from
        while (i <= last) {
            if (bytes[i] == b0) {
                var ok = true
                var j = 1
                while (j < n) {
                    if (bytes[i + j] != needle[j].code.toByte()) {
                        ok = false
                        break
                    }
                    j++
                }
                if (ok) return true
            }
            i++
        }
        return false
    }

    internal fun looksLikeHeifOrIsoBmff(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        return bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
    }

    /** iPhone HEIC：ftyp 兼容牌含 MiHE / appl，与有没有嵌入 MP4 无关。 */
    internal fun looksLikeAppleHeic(bytes: ByteArray): Boolean {
        if (!looksLikeHeifOrIsoBmff(bytes) || bytes.size < 16) return false
        val brandLen = minOf(32, bytes.size - 8)
        val brands = String(bytes, 8, brandLen, Charsets.ISO_8859_1).lowercase()
        return "mihe" in brands || "appl" in brands
    }

    private fun parseMicroVideoOffset(bytes: ByteArray, lowerHay: String): Int? {
        val length = MicroVideoOffsetRegex.find(lowerHay)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: return null
        if (length <= 8 || length >= bytes.size) return null
        val start = bytes.size - length
        if (start <= 0 || start + 8 > bytes.size) return null
        val looksLikeFtyp =
            bytes[start + 4] == 'f'.code.toByte() &&
                bytes[start + 5] == 't'.code.toByte() &&
                bytes[start + 6] == 'y'.code.toByte() &&
                bytes[start + 7] == 'p'.code.toByte()
        return if (looksLikeFtyp) start else null
    }
}
