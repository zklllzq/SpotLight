package com.xmankevin.lightspot.ui.business.display

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 正文链接样式不得等资讯缓存表到了再改，否则下划线会闪一下再消失。 */
class DisplayRichTextLinkStyleTest {

    @Test
    fun linkChromeDoesNotDependOnCachedArticleMap() {
        val fn = KotlinAst.functionTail(
            SourceGuard.read("ui/business/display/DisplayRichText.kt"),
            "buildSpansAnnotatedString",
        )
        assertFalse(fn.hasCode("cachedArticleLinks"))
        assertTrue(fn.hasCode("span.link != null"))
        assertTrue(fn.hasCode("textDecoration = TextDecoration.Underline"))
    }
}
