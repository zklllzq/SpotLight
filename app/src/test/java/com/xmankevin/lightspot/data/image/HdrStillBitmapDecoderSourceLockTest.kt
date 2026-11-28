package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HdrStillBitmapDecoderSourceLockTest {

    @Test
    fun sourceLock_neverDownsamplesInImageDecoder() {
        val text = locateDecoder().readCode()
        assertFalse(
            "ImageDecoder.setTargetSize 会剥 JPEG/R 与 Apple HEIC gainmap",
            text.hasCode("setTargetSize("),
        )
        val primaryDecode = KotlinAst.functionSpan(text, "decodePreservingGainmap", "decodeFromTempFileSoftware")
        assertFalse(
            "主路径禁止 ALLOCATOR_SOFTWARE（会剥 Apple gainmap）；仅 HARDWARE 拷不出时的最后手段可用",
            primaryDecode.hasCode("allocator = ImageDecoder.ALLOCATOR_SOFTWARE"),
        )
        assertTrue(
            "HARDWARE 拷不出软件位图时允许 SOFTWARE 兜底，避免 Apple 封面空白",
            text.hasCode("decodeFromTempFileSoftware") &&
                text.hasCode("allocator = ImageDecoder.ALLOCATOR_SOFTWARE"),
        )
        assertTrue(text.hasCode("softwareCopyKeepingGainmap"))
        assertTrue(text.hasCode("scaleKeepingGainmap"))
        assertTrue(text.hasCode("copy.gainmap = decoded.gainmap"))
        assertTrue(
            "缩放 base 须同步缩放 gainmapContents（禁止直接挂全分辨率 gainmap）",
            text.hasCode("scaleGainmapContents"),
        )
        assertTrue(text.hasCode("looksLikeHeif"))
        assertTrue(
            "ByteBuffer 解不出像素时必须再走 File ImageDecoder",
            text.hasCode("ImageDecoder.createSource(file)"),
        )
        assertTrue(
            "buffer 已有像素禁止再写 5MB 临时文件重解（进页卡死）",
            text.hasCode("heif && decoded == null"),
        )
        assertTrue(
            "ColorOS 不解整文件 gainmap 时必须抽 Apple aux 辅图回挂",
            text.hasCode("HeifAuxGainmap.attachToBase"),
        )
        val decodeFn = KotlinAst.functionSpan(text, "decodePreservingGainmap", "looksLikeHeif")
        assertTrue(
            "JPEG Ultra HDR 须优先 BitmapFactory（对齐 HdrVerification / ColorOS）",
            decodeFn.hasText("JPEG BitmapFactory gainmap primary"),
        )
    }

    @Test
    fun looksLikeHeif_detectsFtypBox() {
        val bytes = ByteArray(32)
        bytes[4] = 'f'.code.toByte()
        bytes[5] = 't'.code.toByte()
        bytes[6] = 'y'.code.toByte()
        bytes[7] = 'p'.code.toByte()
        assertTrue(HdrStillBitmapDecoder.looksLikeHeif(bytes))
        assertFalse(HdrStillBitmapDecoder.looksLikeHeif(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        val avif = ByteArray(16)
        avif[4] = 'f'.code.toByte()
        avif[5] = 't'.code.toByte()
        avif[6] = 'y'.code.toByte()
        avif[7] = 'p'.code.toByte()
        avif[8] = 'a'.code.toByte()
        avif[9] = 'v'.code.toByte()
        avif[10] = 'i'.code.toByte()
        avif[11] = 'f'.code.toByte()
        assertFalse(HdrStillBitmapDecoder.looksLikeHeif(avif))
    }

    private fun locateDecoder(): File {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        return root.walkTopDown().first { it.name.endsWith(".kt") && it.readCode().hasCode("object HdrStillBitmapDecoder") }
    }
}
