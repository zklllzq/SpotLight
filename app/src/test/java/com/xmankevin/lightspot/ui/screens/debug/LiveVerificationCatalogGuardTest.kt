package com.xmankevin.lightspot.ui.screens.debug

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LiveVerificationCatalogLockTest {

    @Test
    fun sourceLock_onePublicOriginalPerListedVendorNoFiller() {
        val vs = locateScreen().readCode()
        assertEquals(
            "Google SDR 只挂 Pixel 6 一张",
            1,
            Regex(Regex.escape("google_pixel6_sdr_mp.jpg")).findAll(vs).count(),
        )
        assertEquals(
            "三星 SDR 只挂 S20 FE 一张",
            1,
            Regex(Regex.escape("samsung_s20fe.jpg")).findAll(vs).count(),
        )
        assertFalse(vs.hasCode("mvimg_test_mp.jpg"))
        assertFalse(vs.hasCode("samsung_a34.jpg"))
        assertFalse(vs.hasCode("samsung_s21ultra.jpg"))
        assertTrue(vs.hasText("apple_iphone15.heic"))
        assertTrue(vs.hasText("google_pixel9_ultrahdr.jpg"))
        assertTrue(vs.hasText("mvimg_test2.jpg"))
        assertTrue(vs.hasText("禁止生成图或拼接充数") || vs.hasText("不用生成图"))
        assertTrue(vs.hasCode("ContentScale.Fit"))
        assertFalse(
            "实况框必须按封面原比例，禁止强制 3:4 竖框裁横图",
            vs.hasCode("aspectRatio(3f / 4f)"),
        )
        assertTrue(vs.hasCode("LivePhotoSourceCache"))
        assertTrue(vs.hasCode("displayAspectRatio"))
        assertTrue(vs.hasCode("decodeCover = true"))
        assertTrue(vs.hasCode("ArticleFullscreenGalleryCoordinator"))
        assertTrue(vs.hasText("file:///android_asset/"))
        assertTrue(vs.hasCode("LocalArticleFullscreenGalleryController"))
        assertTrue(
            "实况验证滚动须走导航所有者进程内 Store，禁止 rememberLazyListState",
            vs.hasCode("rememberShellLazyScroll(AppShellScrollKeys.LIVE_VERIFICATION, navVm.scrollStore)"),
        )
        assertFalse(vs.hasCode("rememberLazyListState()"))
        assertFalse(vs.hasCode("LivePhotoFullscreenOverlay"))
        assertFalse(vs.hasCode("16f / 9f"))
        val articleScreen = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")
        assertTrue(
            "全屏 asset/HEIC 必须走 HdrStillBitmapDecoder，禁止只靠 Coil",
            articleScreen.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap"),
        )
        assertFalse(
            "实况验证页回到顶部必须走玻璃",
            vs.hasCode("backToTopContainerColor = MaterialTheme.colorScheme.surface"),
        )
        val host = locateHost().readCode()
        assertTrue(
            "HEIC 封面不得按 JPEG EOI 截断",
            host.hasCode("liveCoverStillBytes"),
        )
        assertTrue(host.hasCode("else -> bytes.size"))
        assertTrue(host.hasCode("LivePhotoCoverCache"))
    }

    private fun locateScreen(): File {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        return root.walkTopDown().first { it.name.endsWith(".kt") && it.readCode().hasCode("fun LiveVerificationScreen") }
    }

    private fun locateHost(): File {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        return root.walkTopDown().first { it.name.endsWith(".kt") && it.readCode().hasCode("fun decodeLiveCover") }
    }
}
