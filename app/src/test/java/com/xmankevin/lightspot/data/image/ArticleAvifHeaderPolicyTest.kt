package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleAvifHeaderPolicyTest {
    @Test
    fun readsIspePixelSize() {
        val bytes = ByteArray(32)
        bytes[8] = 'i'.code.toByte()
        bytes[9] = 's'.code.toByte()
        bytes[10] = 'p'.code.toByte()
        bytes[11] = 'e'.code.toByte()
        bytes[16] = 0
        bytes[17] = 0
        bytes[18] = 0x02
        bytes[19] = 0xF8.toByte()
        bytes[20] = 0
        bytes[21] = 0
        bytes[22] = 0x01
        bytes[23] = 0xEF.toByte()
        assertEquals(760 to 495, ArticleAvifHeaderPolicy.pixelSize(bytes))
    }

    @Test
    fun avifRecognisedByCompatibleBrandUnderGenericMajor() {
        fun ftyp(major: String, vararg compatible: String): ByteArray {
            val brands = listOf(major, "\u0000\u0000\u0000\u0000") + compatible
            val body = brands.joinToString("").toByteArray(Charsets.ISO_8859_1)
            val size = 8 + body.size
            return byteArrayOf(0, 0, 0, size.toByte()) + "ftyp".toByteArray(Charsets.ISO_8859_1) + body
        }
        assertTrue(ArticleAvifHeaderPolicy.isAvif(ftyp("avif", "mif1")))
        assertTrue(ArticleAvifHeaderPolicy.isAvif(ftyp("mif1", "mif1", "miaf", "avif")))
        assertFalse(ArticleAvifHeaderPolicy.isAvif(ftyp("mif1", "mif1", "heic")))
        assertFalse(ArticleAvifHeaderPolicy.isAvif(ftyp("heic", "mif1", "avif")))
        assertFalse(HdrStillBitmapDecoder.looksLikeHeif(ftyp("mif1", "mif1", "miaf", "avif")))
        assertTrue(HdrStillBitmapDecoder.looksLikeHeif(ftyp("mif1", "mif1", "heic")))
    }

    @Test
    fun gridImageUsesFullSizeNotTheFirstTile() {
        fun ispe(width: Int, height: Int): ByteArray {
            val box = ByteArray(16)
            box[0] = 'i'.code.toByte(); box[1] = 's'.code.toByte(); box[2] = 'p'.code.toByte(); box[3] = 'e'.code.toByte()
            for (k in 0..3) {
                box[8 + k] = (width ushr (24 - 8 * k)).toByte()
                box[12 + k] = (height ushr (24 - 8 * k)).toByte()
            }
            return box
        }
        val bytes = ByteArray(4) + ispe(512, 512) + ispe(4032, 3024) + ispe(512, 512) + ByteArray(4)
        assertEquals(4032 to 3024, ArticleAvifHeaderPolicy.pixelSize(bytes))
    }

    @Test
    fun decodeWidthUsesTheSmallerOfSourceAndColumn() {
        assertEquals(760, ArticleAvifHeaderPolicy.decodeWidthPx(760, 1280))
        assertEquals(1280, ArticleAvifHeaderPolicy.decodeWidthPx(2400, 1280))
        assertEquals(1280, ArticleAvifHeaderPolicy.decodeWidthPx(0, 1280))
    }

    @Test
    fun missingIspeReturnsNull() {
        assertNull(ArticleAvifHeaderPolicy.pixelSize(byteArrayOf(0, 0, 0, 0x1c, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())))
    }

    private fun box(type: String, payload: ByteArray): ByteArray {
        val size = 8 + payload.size
        return byteArrayOf(
            (size ushr 24).toByte(),
            (size ushr 16).toByte(),
            (size ushr 8).toByte(),
            size.toByte(),
        ) + type.toByteArray(Charsets.ISO_8859_1) + payload
    }

    private fun fullBox(type: String, version: Int, payload: ByteArray): ByteArray =
        box(type, byteArrayOf(version.toByte(), 0, 0, 0) + payload)

    private fun infe(version: Int, itemType: String): ByteArray {
        val id = if (version == 2) ByteArray(2) else ByteArray(4)
        return fullBox("infe", version, id + ByteArray(2) + itemType.toByteArray(Charsets.ISO_8859_1))
    }

    /** 与 aresluna 实拍文件同结构：ftyp → meta(hdlr, iinf v0) → mdat。 */
    private fun avif(
        itemTypes: List<String>,
        compatible: List<String> = listOf("mif1", "avif", "miaf"),
        declaredCount: Int = itemTypes.size,
        infeVersion: Int = 2,
        extraMeta: ByteArray = ByteArray(0),
    ): ByteArray {
        val ftyp = box(
            "ftyp",
            ("avif" + "\u0000\u0000\u0000\u0000" + compatible.joinToString("")).toByteArray(Charsets.ISO_8859_1),
        )
        val entries = itemTypes.fold(ByteArray(0)) { acc, t -> acc + infe(infeVersion, t) }
        val iinf = fullBox("iinf", 0, byteArrayOf((declaredCount ushr 8).toByte(), declaredCount.toByte()) + entries)
        val meta = fullBox("meta", 0, fullBox("hdlr", 0, ByteArray(20)) + iinf + extraMeta)
        return ftyp + meta + box("mdat", ByteArray(64))
    }

    @Test
    fun plainAvifHeaderProvesNoGainmap() {
        assertTrue(ArticleAvifHeaderPolicy.isPlainStill(avif(listOf("av01", "Exif", "mime"))))
    }

    @Test
    fun gainmapOrUnreadableHeaderIsNeverPlain() {
        assertFalse(ArticleAvifHeaderPolicy.isPlainStill(avif(listOf("av01", "av01", "tmap"))))
        assertFalse(
            ArticleAvifHeaderPolicy.isPlainStill(
                avif(listOf("av01"), compatible = listOf("mif1", "avif", "tmap")),
            ),
        )
        assertFalse(
            ArticleAvifHeaderPolicy.isPlainStill(
                avif(
                    listOf("av01"),
                    extraMeta = box("auxC", "urn:com:photo:aux:hdrgainmap".toByteArray(Charsets.ISO_8859_1)),
                ),
            ),
        )
        val plain = avif(listOf("av01", "Exif"))
        assertFalse(ArticleAvifHeaderPolicy.isPlainStill(plain.copyOf(60)))
        assertFalse(ArticleAvifHeaderPolicy.isPlainStill(avif(listOf("av01"), infeVersion = 1)))
        assertFalse(ArticleAvifHeaderPolicy.isPlainStill(avif(listOf("av01"), declaredCount = 2)))
        val heic = box("ftyp", "heic\u0000\u0000\u0000\u0000mif1heic".toByteArray(Charsets.ISO_8859_1)) +
            plain.copyOfRange(28, plain.size)
        assertFalse(ArticleAvifHeaderPolicy.isPlainStill(heic))
    }

    @Test
    fun heifUrlIsNotEligibleForDisplayBitmap() {
        assertTrue(ArticleHdrProbeStore.isHeifUrl("https://example.com/a.heic"))
        assertTrue(ArticleHdrProbeStore.isHeifUrl("https://example.com/a.HEIF?x=1"))
        assertFalse(ArticleHdrProbeStore.isHeifUrl("https://example.com/a.avif"))
    }
}
