package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.fullscreenNeverMountsUltraHdrUnderlay
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LivePhotoMotionPhotoWriterTest {

    @Test
    fun embeddedXiaomi_isReassembledNotPassthrough() {
        val dir = locateSamplesDir()
        val still = File(dir, "xiaomi_microvideo.jpg").readBytes()
        val detection = LivePhotoDetector.detect(still, "xiaomi_microvideo.jpg")
        assertNotNull(detection.embeddedMp4Offset)
        val oem = LivePhotoMotionPhotoWriter.OemProfile(
            writeGoogleMotionPhoto = true,
            writeOplusLive = true,
            writeXiaomiMotion = false,
        )
        val out = LivePhotoMotionPhotoWriter.buildExportBytes(still, null, detection, oem)
        assertNotNull(out)
        assertFalse("禁止小米原件直存到 OPPO", out!!.contentEquals(still))
        val hay = String(out.copyOf(minOf(out.size, 256 * 1024)), Charsets.ISO_8859_1)
        assertTrue(hay.contains("Oplus_8388608"))
        assertTrue(hay.contains("OLivePhotoVersion"))
        assertTrue(hay.contains("MotionPhotoOwner=\"oplus\""))
        val re = LivePhotoDetector.detect(out, "export.jpg")
        assertTrue(re.isLive)
        assertNotNull(re.embeddedMp4Offset)
    }

    @Test
    fun applePairedMov_buildsOppoMotionPhoto() {
        // JVM 无 ImageDecoder/BitmapFactory；用最小 JPEG 静图 + 真机 MOV 验证尾嵌封装。
        // 真机 HEIC 路径走 decodeStillBitmap→JPEG（源码锁在 sourceLock）。
        val dir = locateSamplesDir()
        val mov = File(dir, "apple_iphone12mini_sdr.mov").readBytes()
        val jpegStill = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xD9.toByte(),
        )
        val detection = LivePhotoDetectResult(
            vendor = LivePhotoVendor.Apple,
            isLive = true,
            isHeifStill = false,
        )
        val oem = LivePhotoMotionPhotoWriter.OemProfile(writeOplusLive = true)
        val out = LivePhotoMotionPhotoWriter.buildExportBytes(jpegStill, mov, detection, oem)
        assertNotNull("JPEG+MOV 须能导出", out)
        val hay = String(out!!.copyOf(minOf(out.size, 256 * 1024)), Charsets.ISO_8859_1)
        assertTrue(hay.contains("Oplus_8388608"))
        assertTrue(out.size > mov.size)
        val re = LivePhotoDetector.detect(out, "apple_export.jpg")
        assertTrue(re.isLive)
        assertNotNull(re.embeddedMp4Offset)
    }

    @Test
    fun assembleOppo_hasExifMarkerAndVideoTrailer() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val video = ByteArray(128).also {
            it[4] = 'f'.code.toByte()
            it[5] = 't'.code.toByte()
            it[6] = 'y'.code.toByte()
            it[7] = 'p'.code.toByte()
        }
        val out = LivePhotoMotionPhotoWriter.assembleOppoMotionPhoto(jpeg, video)
        val hay = String(out, Charsets.ISO_8859_1)
        assertTrue(hay.contains("Oplus_8388608"))
        assertTrue(hay.contains("OpCamera:VideoLength=\"128\""))
        assertEquals(out.size - video.size, LivePhotoDetector.detect(out, "o.jpg").embeddedMp4Offset)
    }

    @Test
    fun oemProfile_oplusForColorOsBrands() {
        val p = LivePhotoMotionPhotoWriter.oemProfileForDevice("OPPO", "OPPO")
        assertTrue(p.writeOplusLive)
        assertTrue(p.writeGoogleMotionPhoto)
    }

    @Test
    fun sourceLock_fullscreenSaveUsesLivePhotoExporter() {
        val overlay = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")
            .substringAfter("fun FullscreenImageOverlay")
        assertTrue(overlay.hasCode("saveLivePhotoToGallery"))
        assertTrue(overlay.hasCode("heroSettled"))
        val articleSrc = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")
        assertTrue(fullscreenNeverMountsUltraHdrUnderlay(articleSrc))
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        val saver = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun saveLivePhotoToGallery")
        }.readCode()
        assertTrue(saver.hasCode("LivePhotoMotionPhotoWriter"))
        assertTrue(saver.hasCode("DCIM"))
        assertTrue(saver.hasText("Camera"))
        val writer = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("object LivePhotoMotionPhotoWriter")
        }.readCode()
        assertTrue(writer.hasText("Oplus_8388608"))
        assertTrue(writer.hasCode("assembleOppoMotionPhoto"))
        assertTrue(writer.hasCode("ImageDecoder"))
        assertTrue(writer.hasCode("decodeStillBitmap"))
        assertFalse(writer.hasText("原样保存，相册按原厂元数据识别"))
    }

    private fun locateSamplesDir(): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples"),
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples"),
        )
        return candidates.first { it.isDirectory }
    }
}
