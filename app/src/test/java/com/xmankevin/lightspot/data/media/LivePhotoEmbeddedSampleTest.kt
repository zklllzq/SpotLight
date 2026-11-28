package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LivePhotoEmbeddedSampleTest {

    @Test
    fun debugSamples_realVendorContainersOnly() {
        val dir = locateSamplesDir()
        val jpegCases = listOf(
            "google_pixel6_sdr_mp.jpg" to LivePhotoVendor.Google,
            "google_pixel9_ultrahdr.jpg" to LivePhotoVendor.Google,
            "samsung_s20fe.jpg" to LivePhotoVendor.Samsung,
            "xiaomi_microvideo.jpg" to LivePhotoVendor.Xiaomi,
            "mvimg_test2.jpg" to LivePhotoVendor.Oppo,
        )
        jpegCases.forEach { (name, vendor) ->
            val file = File(dir, name)
            assertTrue("$name 必须是真机原件", file.isFile)
            val bytes = file.readBytes()
            val r = LivePhotoDetector.detect(bytes, name)
            assertEquals(name, vendor, r.vendor)
            assertTrue(name, r.isLive)
            assertNotNull("$name 须有嵌入 ftyp", r.embeddedMp4Offset)
            val off = r.embeddedMp4Offset!!
            assertEquals('f'.code.toByte(), bytes[off + 4])
        }
        val hdrVideoCases = listOf(
            "google_pixel9_ultrahdr.jpg",
            "mvimg_test2.jpg",
            "xiaomi_microvideo.jpg",
        )
        hdrVideoCases.forEach { name ->
            val bytes = File(dir, name).readBytes()
            val off = LivePhotoDetector.detect(bytes, name).embeddedMp4Offset!!
            assertTrue(
                "$name HDR/HEVC 视频须能在整段嵌入片里检出",
                LivePhotoDetector.looksLikeHdrVideo(bytes, off),
            )
        }
        assertTrue(File(dir, "apple_iphone12mini_sdr.heic").isFile)
        assertTrue(File(dir, "apple_iphone12mini_sdr.mov").isFile)
        assertTrue(File(dir, "apple_iphone15.heic").isFile)
        assertTrue(File(dir, "apple_iphone15.mov").isFile)
        listOf("apple_iphone12mini_sdr.heic", "apple_iphone15.heic").forEach { name ->
            val r = LivePhotoDetector.detect(File(dir, name).readBytes(), name)
            assertTrue("$name 必须当 HEIC 静图查看", r.isHeifStill)
            assertEquals(name, LivePhotoVendor.Apple, r.vendor)
            assertTrue("$name Apple Live Photo 必须能播（成对 MOV，不是嵌入 ftyp）", r.isLive)
            assertEquals("$name 禁止误判嵌入 MP4", null, r.embeddedMp4Offset)
        }
        val appleMov = File(dir, "apple_iphone15.mov").readBytes()
        assertTrue(
            "iPhone 15 Live 视频须为 HEVC",
            LivePhotoDetector.looksLikeHdrVideo(appleMov, 0),
        )
    }

    @Test
    fun googleSdr_isMotionPhotoXmp() {
        val bytes = File(locateSamplesDir(), "google_pixel6_sdr_mp.jpg").readBytes()
        val hay = String(bytes.copyOf(minOf(bytes.size, 64 * 1024)), Charsets.ISO_8859_1)
        assertTrue(hay.contains("GCamera:MotionPhoto"))
    }

    @Test
    fun googleHdr_isUltraHdrMotionPhotoNotSpliced() {
        val bytes = File(locateSamplesDir(), "google_pixel9_ultrahdr.jpg").readBytes()
        val hay = String(bytes.copyOf(minOf(bytes.size, 128 * 1024)), Charsets.ISO_8859_1)
        assertTrue(hay.contains("GCamera:MotionPhoto"))
        assertTrue(hay.contains("hdrgm:Version") || hay.contains("GainMap") || hay.contains("hdrgm:"))
        val r = LivePhotoDetector.detect(bytes, "google_pixel9_ultrahdr.jpg")
        assertTrue(r.isLive)
        assertEquals(LivePhotoVendor.Google, r.vendor)
    }

    @Test
    fun oppoRealFile_isOpCameraContainer() {
        val bytes = File(locateSamplesDir(), "mvimg_test2.jpg").readBytes()
        val hay = String(bytes.copyOf(minOf(bytes.size, 128 * 1024)), Charsets.ISO_8859_1)
        assertTrue(hay.contains("OpCamera:"))
        assertTrue(hay.contains("OLivePhotoVersion"))
        assertEquals(LivePhotoVendor.Oppo, LivePhotoDetector.detect(bytes, "mvimg_test2.jpg").vendor)
    }

    private fun locateSamplesDir(): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples"),
            SourceGuard.repoFile("app/src/debug/assets/livephoto-samples"),
            File("../app/src/debug/assets/livephoto-samples"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("找不到 livephoto-samples（cwd=${File(".").canonicalPath}）")
    }
}
