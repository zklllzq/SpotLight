package com.xmankevin.lightspot.ui.article.video

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：正文滑动时不得把已挂上的视频封面拆成占位（YouTube 封面会空一下再回来）。
 */
class VideoBlockScrollCoverGuardTest {

    @Test
    fun videoBlockViewKeepsChromeAcrossMediaDecodeGate() {
        val source = videoBlockViewSource()
        val fn = source.let { KotlinAst.functionTail(it, "VideoBlockView") }
        assertTrue(
            "须走 shouldKeepArticleVideoCoverChrome，禁止 renderEnabled 一刀切拆封面",
            fn.hasCode("shouldKeepArticleVideoCoverChrome("),
        )
        assertTrue(fn.hasCode("showCoverChrome"))
        assertFalse(
            "禁止 if (!renderEnabled) 整块换成占位",
            fn.hasCode("if (!renderEnabled)"),
        )
        assertTrue(
            fn.hasCode("if (!showCoverChrome)"),
        )
        assertTrue(
            fn.hasCode("shouldFetchArticleVideoCover("),
        )
        assertTrue(
            "已挂上的封面须 SideEffect 记住，滑动 mediaDecodeAllowed=false 仍保持",
            fn.hasCode("coverChromeMounted = true"),
        )
        assertTrue(
            "进视口须带 hasReadyCoverUrl（YouTube hqdefault），不得等滑动停下再挂",
            fn.hasCode("hasReadyCoverUrl = !coverUrl.isNullOrBlank()"),
        )
    }

    @Test
    fun unsupportedExternalOpenChromeIsCenteredNotCornerBadge() {
        val source = videoBlockViewSource()
        val chrome = source.substringAfter("private fun VideoExternalOpenChrome(")
            .substringBefore("\n// -----------------------------------------------------------------------------")
        assertTrue("未知平台须有居中示意，禁止只剩角标", chrome.hasCode("horizontalAlignment = Alignment.CenterHorizontally"))
        assertTrue("示意文案须走 DisplayText", chrome.hasCode("DisplayText("))
        assertTrue(chrome.hasText("此来源暂不支持应用内播放"))
        assertFalse("禁止 BottomEnd 角标小字", chrome.hasCode("Alignment.BottomEnd"))
        assertTrue(
            "外开空槽暗色须用抬高色值常量，禁止只靠卡底 #1A1A1A",
            chrome.hasCode("VideoExternalOpenEmptyGlyphDark") ||
                source.hasCode("VideoExternalOpenEmptySlotDark"),
        )
        assertTrue(source.hasCode("0xFF8A8A8A"))
        assertTrue(
            "无封面圆标暗色须高于槽底",
            source.hasCode("VideoExternalOpenEmptyGlyphDark") || source.hasCode("0xFF9E9E9E"),
        )
        assertTrue(
            "亮色圆标须保持 primary@0.14，禁止改亮色槽样式",
            chrome.hasCode("primary.copy(alpha = 0.14f)"),
        )
        assertTrue(
            "暗色抬色须跟页底 LocalContentAreaBackground.luminance",
            chrome.hasCode("LocalContentAreaBackground.current.luminance()"),
        )
        assertFalse(
            "Chrome 内禁止再调 isSystemInDarkTheme()",
            chrome.hasCode("isSystemInDarkTheme()"),
        )
        val slot = source.substringAfter("Column(")
            .substringBefore("if (!showCoverChrome)")
        assertTrue(
            "暗色外开槽须一律 elevate（含废封面），禁止只认 coverUrl 空白",
            slot.hasCode("elevateDarkUnsupportedSlot") && slot.hasCode("LocalContentAreaBackground"),
        )
        assertTrue(
            "封面未解码前不得罩黑",
            source.hasCode("coverPainted") && source.hasCode("unsupported && !coverPainted"),
        )
        assertTrue(
            "普通/亮色视频槽仍用卡/面板底",
            slot.hasCode("LocalCardPanelBackground"),
        )
        assertFalse(
            "禁止视频槽 background(surfaceVariant)",
            slot.hasCode("background(MaterialTheme.colorScheme.surfaceVariant)"),
        )
        val descriptor = source.substringAfter("private fun rememberExternalOpenDescriptor(")
            .substringAfter("is VideoSource.Unsupported ->")
            .substringBefore("is VideoSource.DirectStream")
        assertTrue(
            "未知平台须与嵌入视频一样给下方外开胶囊",
            descriptor.hasCode("ExternalOpenDescriptor("),
        )
    }

    @Test
    fun articleBlockListStillStaggersFirstMediaDecode() {
        val source = readMain("ui/article/ArticleBlockList.kt")
        val list = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(source, "ArticleBlockList")
        assertTrue(
            "正文文档项与拆行正文须共用同一个正文块渲染入口",
            list.hasCode("bodyBlockContent(index, blockModifier)") &&
                list.hasCode("blockContent = bodyBlockContent"),
        )
        val render = com.xmankevin.lightspot.test.guard.KotlinAst.localProperty(source, "ArticleBlockList", "bodyBlockContent")
        assertTrue(
            "进页错峰只传 allowMediaDecode；禁止用 listScrollInProgress 拆正文 SDR 图",
            render.hasCode("mediaDecodeAllowed = allowMediaDecode"),
        )
        assertFalse(
            "禁止滑动把正文图拆成占位（弹簧/回顶动画会卡死）",
            list.hasCode("allowMediaDecode && !listScrollInProgress"),
        )
        assertTrue(
            "正文须合成跨段落选区文档，不得再按块 item",
            source.hasCode("ArticleBodyDocumentItemKey"),
        )
    }

    private fun videoBlockViewSource(): String = readMain("ui/article/video/VideoBlockView.kt")

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
