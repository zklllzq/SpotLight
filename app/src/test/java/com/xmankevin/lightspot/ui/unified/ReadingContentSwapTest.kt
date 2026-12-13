package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 阅读面（正文、原译文、空页）的内容切换不带尺寸过渡。进场等待帧不画内容、尺寸为零，
 * 默认尺寸过渡会把缓存命中的正文从左上角裁剪着展开。
 */
class ReadingContentSwapTest {
    @Test
    fun readingTransitionsCarryNoSizeTransform() {
        assertNull(readingContentSwap().sizeTransform)
        assertNull(readingContentTransition().sizeTransform)
    }

    @Test
    fun articleBodyTransitionOnlyUsesReadingTransitions() {
        val file = KotlinAst.parseMain("ui/screens/ArticleScreenAnimatedBody.kt")
        val imports = KotlinAst.importedFqNames(file)
        assertFalse("正文过渡不得自拼 togetherWith（默认带尺寸过渡）", "androidx.compose.animation.togetherWith" in imports)
        assertFalse("androidx.compose.animation.SizeTransform" in imports)
        assertEquals(1, KotlinAst.callCount(file, "AnimatedContent"))
        assertEquals(1, KotlinAst.callCount(file, "readingContentSwap"))
        assertEquals(1, KotlinAst.callCount(file, "readingContentTransition"))
    }
}
