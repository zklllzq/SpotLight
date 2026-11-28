package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePhotoDetectorTest {

    @Test
    fun appleXmp_isApple() {
        val bytes = """<?xpacket begin=''?><x:xmpmeta>apple_live_photo com.apple.quicktime.live-photo</x:xmpmeta>""".toByteArray()
        val r = LivePhotoDetector.detect(bytes, fileName = "IMG_0001.HEIC")
        assertEquals(LivePhotoVendor.Apple, r.vendor)
        assertFalse(r.isLive)
    }

    @Test
    fun googleMotionPhotoXmp_isGoogle() {
        val bytes = """<x:xmpmeta>GCamera:MotionPhoto="1" GCamera:MotionPhotoVersion="1"</x:xmpmeta>""".toByteArray()
        val r = LivePhotoDetector.detect(bytes, fileName = "MVIMG_001.jpg")
        assertEquals(LivePhotoVendor.Google, r.vendor)
        assertFalse(r.isLive)
    }

    @Test
    fun huaweiMarker_isHuawei() {
        val bytes = "HwCamera:LivePhoto=1".toByteArray()
        assertEquals(LivePhotoVendor.Huawei, LivePhotoDetector.detect(bytes).vendor)
    }

    @Test
    fun xiaomiMarker_isXiaomi() {
        val bytes = "Xiaomi:MotionPhoto=1 MiCamera:Xmp".toByteArray()
        assertEquals(LivePhotoVendor.Xiaomi, LivePhotoDetector.detect(bytes).vendor)
    }

    @Test
    fun oppoMarker_isOppo() {
        val bytes = "oppo:livephoto=true oplus:livephoto".toByteArray()
        assertEquals(LivePhotoVendor.Oppo, LivePhotoDetector.detect(bytes).vendor)
        assertFalse(LivePhotoDetector.detect(bytes).isLive)
    }

    @Test
    fun oppoOpCameraXmp_beatsGoogleMotionPhoto() {
        val bytes = """
            xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
            xmlns:OpCamera="http://ns.oplus.com/photos/1.0/camera/"
            GCamera:MotionPhoto="1" OpCamera:OLivePhotoVersion="2"
        """.trimIndent().toByteArray()
        assertEquals(LivePhotoVendor.Oppo, LivePhotoDetector.detect(bytes, "IMG.jpg").vendor)
    }

    @Test
    fun xiaomiMiCameraXmp_beatsGoogleMicroVideo() {
        val bytes = """
            xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
            xmlns:MiCamera="http://ns.xiaomi.com/photos/1.0/camera/"
            GCamera:MicroVideo="1"
        """.trimIndent().toByteArray()
        assertEquals(LivePhotoVendor.Xiaomi, LivePhotoDetector.detect(bytes, "MVIMG.jpg").vendor)
    }

    @Test
    fun vivoMarker_isVivo() {
        val bytes = "vivo:livephoto=true vivo:MotionPhoto".toByteArray()
        assertEquals(LivePhotoVendor.Vivo, LivePhotoDetector.detect(bytes).vendor)
        assertFalse(LivePhotoDetector.detect(bytes).isLive)
    }

    @Test
    fun harmonyMarker_isHarmony() {
        val bytes = "harmonyos live-photo Container:Directory".toByteArray()
        assertEquals(LivePhotoVendor.HarmonyOs, LivePhotoDetector.detect(bytes).vendor)
    }

    @Test
    fun unknownJpeg_isStill() {
        val r = LivePhotoDetector.detect("JFIF plain photo".toByteArray(), fileName = "shot.jpg")
        assertFalse(r.isLive)
        assertEquals(LivePhotoVendor.Unknown, r.vendor)
    }

    @Test
    fun findEmbeddedMp4Offset_plainJpegWithEoiAtEnd_returnsNullWithoutFullScan() {
        // 模拟爱范儿类大图：SOI + 填充 + EOI 贴尾。旧实现会从 0 扫到 EOF。
        val fill = ByteArray(256 * 1024) { 0x11 }
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + fill +
            byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        assertEquals(null, LivePhotoDetector.findEmbeddedMp4Offset(bytes))
    }

    @Test
    fun findEmbeddedMp4Offset_returnsFtypBoxStart() {
        val prefix = ByteArray(12) { 0 }
        val box = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val bytes = prefix + box
        assertEquals(12, LivePhotoDetector.findEmbeddedMp4Offset(bytes))
        assertEquals(null, LivePhotoDetector.findEmbeddedMp4Offset("no box".toByteArray()))
        val heicHeader = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        assertEquals(null, LivePhotoDetector.findEmbeddedMp4Offset(heicHeader))
        val heicWithInnerFtyp = ByteArray(64)
        heicWithInnerFtyp[4] = 'f'.code.toByte()
        heicWithInnerFtyp[5] = 't'.code.toByte()
        heicWithInnerFtyp[6] = 'y'.code.toByte()
        heicWithInnerFtyp[7] = 'p'.code.toByte()
        heicWithInnerFtyp[40] = 'f'.code.toByte()
        heicWithInnerFtyp[41] = 't'.code.toByte()
        heicWithInnerFtyp[42] = 'y'.code.toByte()
        heicWithInnerFtyp[43] = 'p'.code.toByte()
        assertEquals(
            "HEIC 禁止 JPEG 式逐字节扫 mdat 假 ftyp；静图走 ImageDecoder，实况走成对 MOV",
            null,
            LivePhotoDetector.findEmbeddedMp4Offset(heicWithInnerFtyp),
        )
    }

    @Test
    fun appleHeic_isHeifStillAndLiveWithoutEmbeddedMp4() {
        val heic = listOf(
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples/apple_iphone15.heic"),
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples/apple_iphone15.heic"),
        ).first { it.isFile }
        val r = LivePhotoDetector.detect(heic.readBytes(), heic.name)
        assertTrue(r.isHeifStill)
        assertTrue(LivePhotoDetector.looksLikeAppleHeic(heic.readBytes()))
        assertEquals(LivePhotoVendor.Apple, r.vendor)
        assertTrue(r.isLive)
        assertEquals(null, r.embeddedMp4Offset)
    }

    @Test
    fun avif_isNotHeifStill() {
        val avif = ByteArray(16)
        avif[4] = 'f'.code.toByte()
        avif[5] = 't'.code.toByte()
        avif[6] = 'y'.code.toByte()
        avif[7] = 'p'.code.toByte()
        avif[8] = 'a'.code.toByte()
        avif[9] = 'v'.code.toByte()
        avif[10] = 'i'.code.toByte()
        avif[11] = 'f'.code.toByte()
        assertTrue(com.xmankevin.lightspot.data.image.ArticleAvifHeaderPolicy.isAvif(avif))
        val r = LivePhotoDetector.detect(avif, "cover.avif")
        assertFalse(r.isHeifStill)
        assertFalse(r.isLive)
    }

    @Test
    fun jpegStillEndExclusive_stopsAtEoiBeforeMp4() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x00, 0xFF.toByte(), 0xD9.toByte())
        val box = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val bytes = jpeg + box
        assertEquals(5, LivePhotoDetector.jpegStillEndExclusive(bytes))
        assertEquals(5, LivePhotoDetector.findEmbeddedMp4Offset(bytes))
    }

    @Test
    fun jpegPlusFtyp_isLiveUnknownVendor() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x00, 0xFF.toByte(), 0xD9.toByte())
        val box = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val r = LivePhotoDetector.detect(jpeg + box, fileName = "still.jpg")
        assertTrue(r.isLive)
        assertEquals(LivePhotoVendor.Unknown, r.vendor)
        assertEquals(5, r.embeddedMp4Offset)
    }
}
