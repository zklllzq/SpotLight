package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorKeys
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator
import com.xmankevin.lightspot.data.article.ArticleFullscreenGallerySessionData
import com.xmankevin.lightspot.data.article.RectPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全屏 hero 进场冻结 / 退场跟读 / 打开 aspect 归一 — 正文图·表内图·实况验证同一规则。
 */
class ArticleFullscreenGalleryHeroAnchorPolicyTest {

    @Test
    fun enter_freezes_open_snapshot_does_not_follow_live_registry() {
        assertFalse(
            "进场中禁止跟跑 registry",
            ArticleFullscreenGalleryCoordinator.shouldFollowLiveAnchorDuringHero(
                heroTarget = 1f,
                heroProgress = 0.4f,
            ),
        )
        assertFalse(
            ArticleFullscreenGalleryCoordinator.shouldFollowLiveAnchorDuringHero(
                heroTarget = 1f,
                heroProgress = 0f,
            ),
        )
    }

    @Test
    fun settled_or_exit_follows_live_anchor() {
        assertTrue(
            "落定后可跟读",
            ArticleFullscreenGalleryCoordinator.shouldFollowLiveAnchorDuringHero(
                heroTarget = 1f,
                heroProgress = 1f,
            ),
        )
        assertTrue(
            "退场跟读 live 以回到当前滚动位",
            ArticleFullscreenGalleryCoordinator.shouldFollowLiveAnchorDuringHero(
                heroTarget = 0f,
                heroProgress = 0.5f,
            ),
        )
    }

    @Test
    fun open_aspect_prefers_click_bounds_geometry() {
        val bounds = RectPx(10, 20, 210, 120) // 200×100 → 2.0
        assertEquals(
            2.0f,
            ArticleFullscreenGalleryCoordinator.normalizeOpenAspectRatio(bounds, preferredAspect = 1.5f),
            0.001f,
        )
        assertEquals(
            1.5f,
            ArticleFullscreenGalleryCoordinator.normalizeOpenAspectRatio(RectPx.Zero, preferredAspect = 1.5f),
            0.001f,
        )
    }

    @Test
    fun host_enter_uses_session_snapshot_not_stale_registry() {
        val key = ArticleFullscreenGalleryAnchorKeys.remoteImage("https://example.com/a.jpg")
        ArticleFullscreenGalleryAnchorRegistry.clear()
        val openBounds = RectPx(0, 100, 400, 300)
        val session = ArticleFullscreenGallerySessionData(
            galleryItems = emptyList(),
            initialIndex = 0,
            sourceBlocks = null,
            articleLink = null,
            sourceBoundsInWindow = openBounds,
            anchorKey = key,
            imageAspectRatio = openBounds.width.toFloat() / openBounds.height,
        )
        // 模拟进场期间正文 onGloballyPositioned 把 registry 改歪
        ArticleFullscreenGalleryAnchorRegistry.update(key, RectPx(0, 500, 100, 600), 0.5f)

        val enter = ArticleFullscreenGalleryCoordinator.resolveHeroAnchorForHost(
            session = session,
            heroTarget = 1f,
            heroProgress = 0.3f,
        )
        assertEquals(openBounds, enter?.boundsInWindow)
        assertEquals(
            openBounds.width.toFloat() / openBounds.height,
            enter?.aspectRatio ?: -1f,
            0.001f,
        )

        val exit = ArticleFullscreenGalleryCoordinator.resolveHeroAnchorForHost(
            session = session,
            heroTarget = 0f,
            heroProgress = 0.3f,
        )
        assertEquals(RectPx(0, 500, 100, 600), exit?.boundsInWindow)
        ArticleFullscreenGalleryAnchorRegistry.clear()
    }

    @Test
    fun host_source_uses_resolveHeroAnchorForHost_not_raw_live_on_enter() {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/ArticleFullscreenGallery.kt"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/ArticleFullscreenGallery.kt"),
        )
        val src = roots.first { it.exists() }.readCode()
        assertTrue(src.hasCode("resolveHeroAnchorForHost"))
        assertTrue(roots.first { it.exists() }.readText().contains("进场冻结打开快照"))
        // 禁止 Host 进场路径直接 resolveLiveAnchor 喂 overlay（会跟跑 registry）
        val hostBody = src.substringAfter("fun ArticleFullscreenGalleryHost")
            .substringBefore("\n}\n\n")
            .ifEmpty { src.substringAfter("fun ArticleFullscreenGalleryHost") }
        assertFalse(
            "Host 不得在未分阶段时直接 resolveLiveAnchor 作为进场锚点",
            hostBody.contains("resolveLiveAnchor(displaySession)"),
        )
    }

    @Test
    fun dataLayer_hasNoComposeOrUiScreensImport() {
        val registry = SourceGuard.readExact("data/article/ArticleFullscreenGalleryAnchorRegistry.kt")
        val coord = SourceGuard.readExact("data/article/ArticleFullscreenGalleryCoordinator.kt")
        assertFalse(registry.hasCode("import androidx.compose."))
        assertFalse(coord.hasCode("import androidx.compose."))
        assertFalse(coord.hasCode("import com.xmankevin.lightspot.ui.screens"))
        assertTrue(coord.hasCode("ArticleFullscreenGalleryControllerPort"))
        assertTrue(registry.hasCode("RectPx"))
    }

    /** 退场与进场同一时长曲线，且等动画跑完才拆全屏层；按墙钟 delay 会截掉落定尾段，回到正文图时对不上进场。 */
    @Test
    fun galleryExit_waitsForHeroAnimation_sameSpecAsEnter() {
        val host = KotlinAst.functionTail(SourceGuard.readExact("ui/screens/ArticleFullscreenGallery.kt"), "ArticleFullscreenGalleryHost")
        assertTrue(host.hasCode("heroAnimation.animateTo(1f, articleFullscreenGalleryHeroSpec(ArticleFullscreenGalleryEnterMs))"))
        assertTrue(host.hasCode("heroAnimation.animateTo(0f, articleFullscreenGalleryHeroSpec(ArticleFullscreenGalleryExitMs))"))
        assertFalse(host.hasCode("delay(ArticleFullscreenGalleryExitMs.toLong())"))
        assertFalse(host.hasCode("animateFloatAsState"))
        val hero = SourceGuard.readExact("ui/screens/ArticleFullscreenGalleryHero.kt")
        assertTrue(hero.hasCode("tween(durationMillis = durationMs, easing = FastOutSlowInEasing)"))
    }

    /** 会话只有 data 一份真相：ui 控制器直接持 [ArticleFullscreenGallerySessionData]，不得再有 ui 侧同名镜像 / Presenter 双轨。 */
    @Test
    fun gallerySession_singleDataTruth_noUiMirror() {
        val host = SourceGuard.readExact("ui/screens/ArticleFullscreenGallery.kt")
        assertTrue(host.hasCode("mutableStateOf<ArticleFullscreenGallerySessionData?>(null)"))
        assertFalse("ui 不得再定义同名镜像 data class", host.hasCode("data class ArticleFullscreenGallerySession("))
        assertFalse(host.hasCode("fun toData()"))
        assertFalse(host.hasCode("fun fromData("))
        assertFalse(
            "data/article 不得再有 GallerySession 双轨文件",
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/article/ArticleFullscreenGallerySession.kt").exists(),
        )
        assertFalse(
            SourceGuard.readExact("data/article/ArticleFullscreenGalleryCoordinator.kt").hasCode("ArticleFullscreenGalleryPresenter"),
        )
    }
}
