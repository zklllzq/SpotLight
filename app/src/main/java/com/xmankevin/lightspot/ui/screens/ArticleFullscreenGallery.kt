package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryControllerPort
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryCoordinator
import com.xmankevin.lightspot.data.article.ArticleFullscreenGallerySessionData
import com.xmankevin.lightspot.ui.article.ArticleImageCornerRadius
import com.xmankevin.lightspot.ui.article.toIntRect
import kotlinx.coroutines.delay

/**
 * 文章 link 变化时是否应立即关闭全屏看图。
 *
 * 横竖屏切换会 dispose 后重建 [ArticleScreen]；同 link 重挂载时不得 dismiss，否则旋转会误退出全屏。
 *
 * @return Pair(是否 dismiss, 更新后的 boundLink)
 */
internal fun shouldDismissFullscreenGalleryOnArticleLinkChange(
    previousBoundLink: String?,
    currentLink: String?,
): Pair<Boolean, String?> = when {
    currentLink == null -> true to null
    previousBoundLink != null && previousBoundLink != currentLink -> true to currentLink
    else -> false to currentLink
}

/**
 * 文章全屏看图控制器：由 [ArticleScreen] 发起，在 [MainActivity] 根层 [ArticleFullscreenGalleryHost] 渲染，
 * 横屏父子级下覆盖整屏（子级 ArticleScreen 内 overlay 仅盖住右栏）。
 * 会话真相为 data [ArticleFullscreenGallerySessionData]（边界 RectPx）；ui 只在喂 overlay 处 `toIntRect()`。
 */
class ArticleFullscreenGalleryController : ArticleFullscreenGalleryControllerPort {
    private var _session by mutableStateOf<ArticleFullscreenGallerySessionData?>(null)
    private var _dismissSignal by mutableIntStateOf(0)
    val session: ArticleFullscreenGallerySessionData? get() = _session
    val dismissSignal: Int get() = _dismissSignal
    val isVisible: Boolean get() = _session != null

    override fun show(session: ArticleFullscreenGallerySessionData) {
        // 新一轮打开须清零退场信号，否则 Host 的 dismiss LaunchedEffect 会立刻关掉新会话。
        _dismissSignal = 0
        _session = session
    }

    /** 触发 hero 退场动画；会话在动画结束后由 [clearSessionAfterExit] 清除。 */
    fun dismiss() {
        if (_session == null) return
        _dismissSignal++
    }

    /** 无动画立即关闭（换篇 / 关文章等）。 */
    fun dismissImmediately() {
        _dismissSignal = 0
        _session = null
    }

    internal fun clearSessionAfterExit() {
        _dismissSignal = 0
        _session = null
    }
}

val LocalArticleFullscreenGalleryController = staticCompositionLocalOf<ArticleFullscreenGalleryController> {
    error("No ArticleFullscreenGalleryController provided")
}

/** 根级全屏看图宿主：须放在 Activity 最外层 Box，zIndex 高于横屏子级 pane。 */
@Composable
fun ArticleFullscreenGalleryHost(
    controller: ArticleFullscreenGalleryController,
    modifier: Modifier = Modifier,
    zIndex: Float = 90f,
) {
    val session = controller.session
    var retainedSession by remember { mutableStateOf<ArticleFullscreenGallerySessionData?>(null) }
    if (session != null) {
        retainedSession = session
    }
    val displaySession = retainedSession

    var heroTarget by remember { mutableFloatStateOf(0f) }
    val heroProgress by animateFloatAsState(
        targetValue = heroTarget,
        animationSpec = tween(
            durationMillis = if (heroTarget >= 1f) {
                ArticleFullscreenGalleryEnterMs
            } else {
                ArticleFullscreenGalleryExitMs
            },
            easing = FastOutSlowInEasing,
        ),
        label = "articleFullscreenGalleryHero",
    )

    LaunchedEffect(session) {
        if (session != null) {
            heroTarget = 1f
        } else if (controller.dismissSignal == 0) {
            heroTarget = 0f
            retainedSession = null
        }
    }

    LaunchedEffect(controller.dismissSignal) {
        if (controller.dismissSignal == 0) return@LaunchedEffect
        heroTarget = 0f
        delay(ArticleFullscreenGalleryExitMs.toLong())
        controller.clearSessionAfterExit()
        retainedSession = null
    }

    if (displaySession == null) return

    // 进场冻结打开快照；退场才跟读 registry（正文图定位在 scrim 下会抖，跟跑会毁掉圆角 morph）
    val heroAnchor = ArticleFullscreenGalleryCoordinator.resolveHeroAnchorForHost(
        session = displaySession,
        heroTarget = heroTarget,
        heroProgress = heroProgress,
    )
    com.xmankevin.lightspot.ui.adaptive.CandybarImageFullscreenOrientationEffect()
    FullscreenImageOverlay(
        galleryItems = displaySession.galleryItems,
        initialIndex = displaySession.initialIndex,
        sourceBlocks = displaySession.sourceBlocks,
        articleLink = displaySession.articleLink,
        sourceBoundsInWindow = (heroAnchor?.boundsInWindow ?: displaySession.sourceBoundsInWindow)?.toIntRect(),
        imageAspectRatio = heroAnchor?.aspectRatio ?: displaySession.imageAspectRatio,
        sourcePaneWidthPx = displaySession.sourcePaneWidthPx,
        heroProgress = heroProgress,
        imageCornerRadiusDp = ArticleImageCornerRadius,
        onDismiss = { controller.dismiss() },
        modifier = modifier
            .fillMaxSize()
            .zIndex(zIndex),
    )
}
