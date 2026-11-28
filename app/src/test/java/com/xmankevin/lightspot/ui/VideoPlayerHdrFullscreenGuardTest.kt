package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HDR 视频全屏（VideoPlayerActivity）窗口 HDR 切换门控（D6 + D2）。
 *
 * Manifest 已声明 colorMode=hdr；运行时按「开关开 && 设备 capable」门控决定是否真正切 HDR，
 * 避免非 capable 设备或用户关闭开关时仍走 HDR（dimming 副作用）。
 */
class VideoPlayerHdrFullscreenTest {

    @Test
    fun fullscreenActivity_gatesWindowHdrBySwitchAndCapability() {
        val src = locateSource("VideoPlayerActivity.kt").readCode()
        assertTrue(
            "VideoPlayerActivity 须在 onCreate 切窗口 HDR（COLOR_MODE_HDR）",
            src.hasCode("window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR"),
        )
        assertTrue(
            "切 HDR 前须查 HDR 显示开关（hdrDisplayEnabled）",
            src.hasCode("hdrDisplayEnabled"),
        )
        assertTrue(
            "切 HDR 前须查设备能力（hdrCapable）",
            src.hasCode("shell.hdrCapable") || src.hasCode("hdrCapable"),
        )
        assertFalse(
            "禁止无条件切 HDR（须门控）",
            src.contains("window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR\n        }") &&
                !src.hasCode("if (hdrDisplayEnabled"),
        )
    }

    @Test
    fun fullscreenPlayerView_usesSurfaceViewForHdrPassthrough() {
        val src = locateSource("VideoPlayerActivity.kt").readCode()
        assertTrue(
            "全屏 DirectStream/Diantv 须传 useSurfaceView = true（HDR passthrough 载体）",
            src.hasCode("useSurfaceView = true"),
        )
        val viewSrc = locateSource("VideoPlayerView.kt").readCode()
        assertTrue(
            "VideoPlayerView 须有 useSurfaceView 参数 + exo_player_surface_view 分支",
            viewSrc.hasCode("useSurfaceView: Boolean") &&
                viewSrc.hasCode("R.layout.exo_player_surface_view"),
        )
    }

    private fun locateSource(relativePath: String): java.io.File {
        // 从测试 JVM 工作目录向上回溯找项目根（含 app/src/main）
        var dir: java.io.File? = SourceGuard.repoFile("app")
        while (dir != null && !java.io.File(dir, "app/src/main").isDirectory) {
            dir = dir.parentFile
        }
        requireNotNull(dir) { "找不到项目根（app/src/main）" }
        val name = relativePath.substringAfterLast("/")
        val candidates = listOf(
            java.io.File(dir, "app/src/main/java/com/xmankevin/lightspot/ui/$name"),
            java.io.File(dir, "app/src/main/java/com/xmankevin/lightspot/ui/business/$name"),
        )
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relativePath")
    }
}
