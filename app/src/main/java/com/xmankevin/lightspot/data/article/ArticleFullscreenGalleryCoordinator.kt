package com.xmankevin.lightspot.data.article

/**
 * 打开全屏图时的快照，避免正文 reload 期间跟跑 blocks / gallery。
 * 边界用 [RectPx]（data 层）；唯一会话真相，ui 控制器直接持有，仅在喂 overlay 处 `toIntRect()`。
 */
data class ArticleFullscreenGallerySessionData(
    val galleryItems: List<com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem>,
    val initialIndex: Int,
    val sourceBlocks: List<com.xmankevin.lightspot.data.model.ArticleBlock>?,
    val articleLink: String?,
    /** 点击时正文内图片在窗口中的边界，用于 hero 进出场（退场时优先 [anchorKey] 注册表最新值）。 */
    val sourceBoundsInWindow: RectPx? = null,
    /** 与 [ArticleFullscreenGalleryAnchorRegistry] 对应的锚点键。 */
    val anchorKey: String = "",
    /** 图片宽高比，用于 Fit 内容区 hero 插值。 */
    val imageAspectRatio: Float = 1f,
    /** 正文图片组件布局宽度（px），hero 阶段用同宽预览解码以对齐正文。 */
    val sourcePaneWidthPx: Int = 0,
)

/**
 * 全屏看图控制器契约：data 层 Coordinator 只依赖本接口，不 import ui.screens。
 * 实现在 [com.xmankevin.lightspot.ui.screens.ArticleFullscreenGalleryController]。
 */
interface ArticleFullscreenGalleryControllerPort {
    fun show(session: ArticleFullscreenGallerySessionData)
}

/**
 * 文章全屏看图统一入口：资讯正文图 / 表内图 / 实况·HDR 验证页
 * 仅通过本协调器打开，禁止各页面维护分支实现。
 *
 * **进场铁律**：hero 0→1 期间必须冻结打开时快照，禁止跟跑 [ArticleFullscreenGalleryAnchorRegistry]
 *（正文图 onGloballyPositioned 在 scrim/方向变化时会每帧改锚点 → 圆角与位移不同步）。
 * **退场**：跟读注册表最新锚点，回到当前滚动位置。
 */
object ArticleFullscreenGalleryCoordinator {

    fun openRemoteImage(
        controller: ArticleFullscreenGalleryControllerPort,
        url: String,
        galleryItems: List<com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem>,
        sourceBlocks: List<com.xmankevin.lightspot.data.model.ArticleBlock>?,
        articleLink: String?,
        boundsInWindow: RectPx,
        aspectRatio: Float,
        /** 可选：打开前种图用的 Context（HD 或正文 Coil preview → 全屏首帧）。 */
        seedContext: android.content.Context? = null,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleFullscreenGalleryCoordinator.openRemoteImage") {
        val anchorKey = ArticleFullscreenGalleryAnchorKeys.remoteImage(url)
        val aspect = normalizeOpenAspectRatio(boundsInWindow, aspectRatio)
        registerAnchor(anchorKey, boundsInWindow, aspect)
        seedContext?.let { ctx ->
            ArticleFullscreenImageSeed.warmSeed(
                context = ctx,
                url = url,
                layoutWidthPx = boundsInWindow.width.coerceAtLeast(0),
            )
        }
        val idx = galleryItems.indexOfFirst {
            it is com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem.RemoteImage && it.url == url
        }
        val pages = if (idx >= 0) {
            galleryItems
        } else {
            listOf(com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem.RemoteImage(url))
        }
        controller.show(
            buildSession(
                galleryItems = pages,
                initialIndex = if (idx >= 0) idx else 0,
                sourceBlocks = sourceBlocks,
                articleLink = articleLink,
                anchorKey = anchorKey,
                aspectRatio = aspect,
                clickBounds = boundsInWindow,
            ),
        )
    }

    fun openInlineSvg(
        controller: ArticleFullscreenGalleryControllerPort,
        blockIndex: Int,
        galleryItems: List<com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem>,
        sourceBlocks: List<com.xmankevin.lightspot.data.model.ArticleBlock>?,
        articleLink: String?,
        boundsInWindow: RectPx,
        aspectRatio: Float,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("ArticleFullscreenGalleryCoordinator.openInlineSvg") {
        val link = articleLink ?: return
        val anchorKey = ArticleFullscreenGalleryAnchorKeys.inlineSvg(link, blockIndex)
        val aspect = normalizeOpenAspectRatio(boundsInWindow, aspectRatio)
        registerAnchor(anchorKey, boundsInWindow, aspect)
        val idx = galleryItems.indexOfFirst {
            it is com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem.InlineSvg &&
                it.blockIndex == blockIndex &&
                it.link == link
        }
        if (idx < 0) return
        controller.show(
            buildSession(
                galleryItems = galleryItems,
                initialIndex = idx,
                sourceBlocks = sourceBlocks,
                articleLink = link,
                anchorKey = anchorKey,
                aspectRatio = aspect,
                clickBounds = boundsInWindow,
            ),
        )
    }

    /**
     * 打开时宽高比：优先点击 bounds 几何（与容器 aspectRatio / Fit 外框一致），
     * 正文 / 表内 / 实况验证同一规则，避免 registry 旧 ratio 与真实框不一致。
     */
    fun normalizeOpenAspectRatio(boundsInWindow: RectPx, preferredAspect: Float): Float {
        val fromBounds = boundsInWindow.takeIf { it.width > 0 && it.height > 0 }
            ?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
        if (fromBounds != null && fromBounds.isFinite() && fromBounds > 0f) return fromBounds
        return preferredAspect.takeIf { it.isFinite() && it > 0f } ?: 1f
    }

    /**
     * 进场跟跑 registry → 锚点抖动；仅退场 / 已落定用 live。
     *
     * @param heroTarget Host 动画目标（进场=1，退场=0）
     * @param heroProgress 当前插值
     */
    fun shouldFollowLiveAnchorDuringHero(heroTarget: Float, heroProgress: Float): Boolean {
        // 进场中：target=1 且 progress 未到 1 → 冻结快照
        if (heroTarget >= 1f && heroProgress < 0.999f) return false
        // 退场 / 已落定：跟读 live
        return true
    }

    /**
     * Host 用：按进/退场阶段解析 hero 锚点。
     */
    fun resolveHeroAnchorForHost(
        session: ArticleFullscreenGallerySessionData,
        heroTarget: Float,
        heroProgress: Float,
    ): ArticleFullscreenGalleryAnchorState? {
        return if (shouldFollowLiveAnchorDuringHero(heroTarget, heroProgress)) {
            resolveLiveAnchor(session)
        } else {
            resolveOpenSnapshotAnchor(session)
        }
    }

    /** 打开时快照（进场专用）。 */
    fun resolveOpenSnapshotAnchor(session: ArticleFullscreenGallerySessionData): ArticleFullscreenGalleryAnchorState? {
        val bounds = session.sourceBoundsInWindow?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        val aspect = session.imageAspectRatio.takeIf { it.isFinite() && it > 0f }
            ?: bounds.width.toFloat() / bounds.height.coerceAtLeast(1)
        return ArticleFullscreenGalleryAnchorState(
            ArticleFullscreenGalleryAnchorRegistry.resolveHeroLayoutBounds(bounds),
            aspect,
        )
    }

    /** 退场优先用注册表最新锚点，回退到打开时快照。 */
    fun resolveLiveAnchor(session: ArticleFullscreenGallerySessionData): ArticleFullscreenGalleryAnchorState? {
        ArticleFullscreenGalleryAnchorRegistry.peek(session.anchorKey)?.let { live ->
            return live.copy(
                boundsInWindow = ArticleFullscreenGalleryAnchorRegistry.resolveHeroLayoutBounds(
                    live.boundsInWindow,
                ),
            )
        }
        return resolveOpenSnapshotAnchor(session)
    }

    private fun registerAnchor(
        key: String,
        boundsInWindow: RectPx,
        aspectRatio: Float,
    ) {
        ArticleFullscreenGalleryAnchorRegistry.update(key, boundsInWindow, aspectRatio)
    }

    private fun buildSession(
        galleryItems: List<com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem>,
        initialIndex: Int,
        sourceBlocks: List<com.xmankevin.lightspot.data.model.ArticleBlock>?,
        articleLink: String?,
        anchorKey: String,
        aspectRatio: Float,
        clickBounds: RectPx,
    ): ArticleFullscreenGallerySessionData {
        val bounds = clickBounds.takeIf { it.width > 0 && it.height > 0 }
        val aspect = aspectRatio.takeIf { it.isFinite() && it > 0f }
            ?: bounds?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
            ?: 1f
        return ArticleFullscreenGallerySessionData(
            galleryItems = galleryItems,
            initialIndex = initialIndex,
            sourceBlocks = sourceBlocks,
            articleLink = articleLink,
            sourceBoundsInWindow = bounds,
            anchorKey = anchorKey,
            imageAspectRatio = aspect,
            sourcePaneWidthPx = bounds?.width ?: 0,
        )
    }
}
