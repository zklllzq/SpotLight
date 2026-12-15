package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 全屏无缝 hero：打开前必须种 Coil preview，进场无图禁止黑遮罩。 */
class ArticleFullscreenImageSeedGuardTest {

    private fun read(relative: String): String =
        com.xmankevin.lightspot.test.guard.SourceGuard.readFamily(relative)

    @Test
    fun seed_peeks_coil_preview_and_full_keys() {
        val seed = read("data/article/ArticleFullscreenImageSeed.kt")
        assertTrue(seed.hasCode("ArticleImageCacheKeys.full"))
        assertTrue(seed.hasCode("ArticleImageCacheKeys.preview"))
        assertTrue(seed.hasCode("widthPixels"))
        assertTrue(seed.hasCode("warmSeed"))
        assertFalse(
            "正文预览种图禁止写进 HD 缓存（正文 HDR、全屏终图都把 HD 命中当原图）",
            seed.hasCode("putArticleImageHdBitmap"),
        )
        assertFalse(seed.hasCode("import androidx.compose."))
        assertFalse(seed.hasCode("import com.xmankevin.lightspot.ui."))
    }

    @Test
    fun coordinator_open_accepts_seedContext() {
        val coord = read("data/article/ArticleFullscreenGalleryCoordinator.kt")
        assertTrue(coord.hasCode("seedContext"))
        assertTrue(coord.hasCode("ArticleFullscreenImageSeed.warmSeed"))
    }

    @Test
    fun overlay_scrim_stays_zero_without_image_during_enter() {
        val overlay = read("ui/screens/ArticleScreen.kt")
        assertTrue(overlay.hasCode("currentPageHasImage"))
        assertTrue(
            overlay.hasText("进场无图时禁止拉黑遮罩") ||
                overlay.hasCode("else -> 0f"),
        )
        assertTrue(overlay.hasCode("peekFullscreenRemoteImageSeed"))
        assertFalse(
            "禁止进场仅靠 heroProgress 无条件拉黑",
            Regex("""val scrimAlpha = heroProgress\.coerceIn\(0f, 1f\)""")
                .containsMatchIn(overlay),
        )
    }

    @Test
    fun fullscreen_final_image_never_short_circuits_to_body_preview() {
        val decode = read("ui/screens/ArticleFullscreenDecode.kt")
        val load = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(decode, "loadFullscreenRemoteImage")
        assertFalse(
            "全屏终图禁止拿正文预览图冒充（栏宽分辨率、硬件位图复制会丢增益图）",
            load.hasCode("peekCoilMemoryBitmap"),
        )
        assertTrue(load.hasCode("decodeBitmapForFullscreen"))
        val seed = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(decode, "peekFullscreenRemoteImageSeed")
        assertTrue("预览种图须标成占位", seed.hasCode("provisional = !seed.isFinal"))
        val gallery = read("ui/screens/FullscreenGalleryForeground.kt")
        assertTrue("画廊不得把占位种图当终图跳过原图解码", gallery.hasCode("!existing.provisional"))
    }

    @Test
    fun reopen_reuses_decoded_original_and_focused_page_decodes_first() {
        val seedFile = read("data/article/ArticleFullscreenImageSeed.kt")
        val warm = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(seedFile, "warmSeed")
        val hd = warm.indexOf("peekArticleImageHdBitmap")
        val original = warm.indexOf("peekDecodedOriginal")
        val preview = warm.indexOf("previewSeeds")
        assertTrue("重开须先用全屏解过的原图，再退预览种图", hd in 0 until original && original < preview)
        val peekOriginal = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(seedFile, "peekDecodedOriginal")
        assertTrue("正文预缓存也写 full 键，须按原图尺寸认", peekOriginal.hasCode("originalDecodedSizes"))
        assertTrue(peekOriginal.hasCode("Bitmap.Config.HARDWARE"))

        val decode = read("ui/screens/ArticleFullscreenDecode.kt")
        val load = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(decode, "loadFullscreenRemoteImage")
        assertTrue(load.hasCode("FullscreenOriginalDecodeGate.withTurn(isFocused)"))
        assertTrue(load.hasCode("ArticleFullscreenImageSeed.markOriginalDecoded"))
        assertFalse("原图解码禁止回到先来先到的排队锁", decode.hasCode("Semaphore"))
        val acquire = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(decode, "acquire")
        assertTrue("正看的页有专用通道，不排在慢邻页后面", acquire.hasCode("waiter.lane = Lane.Focused"))
        assertTrue("排队中翻到这一页须能提进专用通道", acquire.hasCode("withTimeoutOrNull(FocusRecheckMs)"))
        val gallery = read("ui/screens/FullscreenGalleryForeground.kt")
        assertTrue(gallery.hasCode("isFocused = { currentPageState.value == page }"))
    }

    @Test
    fun replaced_page_bitmap_recycles_after_view_swap() {
        val decode = read("ui/screens/ArticleFullscreenDecode.kt")
        val commit = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(decode, "commitFullscreenPageImage")
        assertTrue(commit.hasCode("recycleAfterViewSwap(decodedByPage, it)"))
        assertFalse(
            "换下的图禁止当场回收：ImageView 下一次 update 前还在画它，整页空一帧",
            commit.hasCode("recycleIfBitmap()"),
        )
        val swap = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(decode, "recycleAfterViewSwap")
        assertTrue(swap.hasCode("withFrameNanos"))
        val gallery = read("ui/screens/FullscreenGalleryForeground.kt")
        assertFalse("画廊页内换图禁止当场回收", gallery.hasCode("recycleIfBitmap()"))
        assertFalse(
            "旧图不得在新图加载前就撤下，否则加载期间整页空白",
            gallery.hasCode("?.also { decodedByPage.remove(page) }"),
        )
        assertTrue(
            "只撤已回收的旧图，其余留在页上等 commit 换下",
            gallery.hasCode("(existing as? FullscreenPageImage.StaticBitmap)?.bitmap?.isRecycled == true"),
        )
        assertTrue(gallery.hasCode("commitFullscreenPageImage(decodedByPage, page, loaded)"))
    }

    @Test
    fun article_screen_passes_seedContext_on_open() {
        val screen = read("ui/screens/ArticleScreen.kt")
        assertTrue(screen.hasCode("seedContext = context"))
    }
}
