package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleRasterHeaderPolicyTest {
    private val EndsWithEoi = byteArrayOf(0xFF.toByte(), 0xD9.toByte())

    @Test
    fun plainPngHeaderGivesSizeAndSkipsLivePhotoProbe() {
        val png = png(width = 1952, height = 1548)
        assertEquals(1952 to 1548, ArticleRasterHeaderPolicy.pixelSize(png))
        assertTrue(ArticleRasterHeaderPolicy.isPlainStill(png, tail = null))
    }

    @Test
    fun animatedPngIsNotPlain() {
        val png = png(width = 32, height = 32, extraChunk = "acTL")
        assertFalse(ArticleRasterHeaderPolicy.isPlainStill(png, tail = null))
    }

    @Test
    fun jpegWithoutGainMapIsPlainAndJpegWithGainMapIsNot() {
        val plain = jpeg()
        assertEquals(320 to 180, ArticleRasterHeaderPolicy.pixelSize(plain))
        assertTrue(ArticleRasterHeaderPolicy.isPlainStill(plain, EndsWithEoi))
        assertFalse(ArticleRasterHeaderPolicy.isPlainStill(jpeg(app1 = text("urn:iso:std:iso:ts:21496:-1")), EndsWithEoi))
    }

    @Test
    fun jpegMotionPhoto_isNeverPlainFromHeader() {
        // 视频接在 EOI 之后：文件尾不是 FF D9；没读到尾也不能定案
        assertFalse(ArticleRasterHeaderPolicy.isPlainStill(jpeg(), byteArrayOf(0x66, 0x72, 0x65, 0x65)))
        assertFalse(ArticleRasterHeaderPolicy.isPlainStill(jpeg(), tail = null))
        // XMP 写明动态照片的，即使尾巴是 EOI 也留给实况检测
        assertFalse(ArticleRasterHeaderPolicy.isPlainStill(jpeg(app1 = text("GCamera:MotionPhoto=\"1\"")), EndsWithEoi))
        assertFalse(ArticleRasterHeaderPolicy.isPlainStill(jpeg(app1 = text("GCamera:MicroVideoOffset=\"123\"")), EndsWithEoi))
    }

    @Test
    fun jpegExifQuarterTurn_swapsHeaderSizeLikeDecode() {
        assertEquals(180 to 320, ArticleRasterHeaderPolicy.pixelSize(jpeg(app1 = exifOrientation(6, little = true))))
        assertEquals(180 to 320, ArticleRasterHeaderPolicy.pixelSize(jpeg(app1 = exifOrientation(8, little = false))))
        assertEquals(320 to 180, ArticleRasterHeaderPolicy.pixelSize(jpeg(app1 = exifOrientation(3, little = true))))
    }

    private fun text(value: String): ByteArray = value.toByteArray(Charsets.ISO_8859_1)

    private fun exifOrientation(orientation: Int, little: Boolean): ByteArray {
        fun u16(v: Int) = if (little) listOf(v and 0xFF, v shr 8) else listOf(v shr 8, v and 0xFF)
        fun u32(v: Int) = if (little) u16(v and 0xFFFF) + u16(v ushr 16) else u16(v ushr 16) + u16(v and 0xFFFF)
        val tiff = (if (little) listOf(0x49, 0x49) else listOf(0x4D, 0x4D)) + u16(42) + u32(8) +
            u16(1) + u16(0x0112) + u16(3) + u32(1) + u16(orientation) + u16(0) + u32(0)
        return (text("Exif\u0000\u0000").map { it.toInt() and 0xFF } + tiff).map { it.toByte() }.toByteArray()
    }

    private fun jpeg(app1: ByteArray? = null): ByteArray {
        val out = ArrayList<Byte>()
        out += listOf(0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x02).map { it.toByte() }
        if (app1 != null) {
            val length = app1.size + 2
            out += 0xFF.toByte()
            out += 0xE1.toByte()
            out += ((length shr 8) and 0xFF).toByte()
            out += (length and 0xFF).toByte()
            app1.forEach { out += it }
        }
        out += listOf(0xFF, 0xC0, 0x00, 0x0B, 0x08, 0x00, 180.toByte(), 0x01, 0x40, 0x03, 0, 0, 0).map { it.toByte() }
        out += listOf(0xFF, 0xDA, 0x00, 0x02).map { it.toByte() }
        return out.toByteArray()
    }

    private fun png(width: Int, height: Int, extraChunk: String? = null): ByteArray {
        val out = ArrayList<Byte>()
        out += listOf(0x89, 'P'.code, 'N'.code, 'G'.code, 0x0D, 0x0A, 0x1A, 0x0A).map { it.toByte() }
        out += chunk("IHDR", ByteArray(13).also {
            putU32(it, 0, width)
            putU32(it, 4, height)
        })
        if (extraChunk != null) out += chunk(extraChunk, byteArrayOf(0))
        out += chunk("IDAT", byteArrayOf(0))
        return out.toByteArray()
    }

    private fun jpeg(gainMap: Boolean): ByteArray {
        val out = ArrayList<Byte>()
        out += listOf(0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x02).map { it.toByte() }
        if (gainMap) {
            val text = "urn:iso:std:iso:ts:21496:-1".toByteArray(Charsets.ISO_8859_1)
            val length = text.size + 2
            out += 0xFF.toByte()
            out += 0xE1.toByte()
            out += ((length shr 8) and 0xFF).toByte()
            out += (length and 0xFF).toByte()
            text.forEach { out += it }
        }
        out += listOf(0xFF, 0xC0, 0x00, 0x0B, 0x08, 0x00, 180.toByte(), 0x01, 0x40, 0x03, 0, 0, 0).map { it.toByte() }
        out += listOf(0xFF, 0xDA, 0x00, 0x02).map { it.toByte() }
        return out.toByteArray()
    }

    private fun chunk(type: String, data: ByteArray): List<Byte> {
        val out = ArrayList<Byte>()
        val length = ByteArray(4)
        putU32(length, 0, data.size)
        length.forEach { out += it }
        type.toByteArray(Charsets.US_ASCII).forEach { out += it }
        data.forEach { out += it }
        repeat(4) { out += 0 }
        return out
    }

    private fun putU32(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = ((value shr 24) and 0xFF).toByte()
        bytes[offset + 1] = ((value shr 16) and 0xFF).toByte()
        bytes[offset + 2] = ((value shr 8) and 0xFF).toByte()
        bytes[offset + 3] = (value and 0xFF).toByte()
    }
}
