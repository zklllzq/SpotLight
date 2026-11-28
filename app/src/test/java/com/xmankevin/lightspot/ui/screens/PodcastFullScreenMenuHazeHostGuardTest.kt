package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 播客全屏 UnifiedMenu 背板须采样本页 layerBackdrop，经 UnifiedTopBarPageShell 登记 shell chrome。 */
class PodcastFullScreenMenuHazeHostTest {

    @Test
    fun podcastFullScreen_registersShellChromeViaUnifiedTopBarPageShell() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/PodcastFullScreen.kt")
        assertTrue(source.hasCode("UnifiedTopBarPageShell("))
        // reportShellChrome 已上提为形参（`reportShellChrome: Boolean = backHandlingEnabled`），
        // 锚点须容忍类型标注，禁止锁死内联字面。
        assertTrue(
            "reportShellChrome 须与 backHandlingEnabled 联动（横屏左栏仍可见时不抢父级 Menu 采样）",
            Regex("""reportShellChrome\s*(:\s*Boolean\s*)?=\s*backHandlingEnabled""")
                .containsMatchIn(source) ||
                source.hasCode("reportShellChrome = true"),
        )
        assertTrue(
            "须把 reportShellChrome 透传给 UnifiedTopBarPageShell",
            source.hasCode("reportShellChrome = reportShellChrome"),
        )
        assertFalse(
            "不应再包独立 TopBarFrostedBackdropHost",
            source.hasCode("TopBarFrostedBackdropHost("),
        )
    }

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.read(rel)
    }
}
