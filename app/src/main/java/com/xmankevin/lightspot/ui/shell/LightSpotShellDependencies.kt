package com.xmankevin.lightspot.ui.shell

import android.content.Context
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.core.diagnostics.AppStructuredDiagnostics
import com.xmankevin.lightspot.core.diagnostics.DiagnosticDomain
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticEvent
import com.xmankevin.lightspot.core.diagnostics.StructuredDiagnosticSink
import com.xmankevin.lightspot.data.cache.SvgMarkupSidecarStore
import com.xmankevin.lightspot.data.cache.SvgRasterCache
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem
import com.xmankevin.lightspot.data.ithome.IthomeEventRepository
import com.xmankevin.lightspot.ui.business.media.ArticleMediaDependencies
import com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade
import com.xmankevin.lightspot.ui.unified.UiPerformanceGate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

data class LightSpotShellSnapshot(
    val articleMedia: ArticleMediaFacade,
    val hdrCapable: Boolean,
    val hdrDisplayEnabled: Flow<Boolean>,
    val setSecondaryUiVisible: (Boolean) -> Unit,
    val uiPerformanceGate: UiPerformanceGate,
    val podcastPlayback: com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator,
    val fallback: Boolean,
    /** Debug「直板机横屏父子级」开关；无分栏宿主（VideoPlayerActivity）onCreate 同步方向时读首值。 */
    val forceCandybarLandscapeUi: Flow<Boolean> = flowOf(false),
)

internal const val DiLocalFallbackEvent = "di.local.fallback"

/** Activity 装配壳层 Locals；失败时 release 降级为无缓存 / 无 HDR。 */
object LightSpotShellDependencies {
    fun resolveLocals(
        debug: Boolean,
        diagnostics: StructuredDiagnosticSink = AppStructuredDiagnostics.shared,
        live: () -> LightSpotShellSnapshot = ::liveSnapshot,
    ): LightSpotShellSnapshot {
        return runCatching { live() }.getOrElse { error ->
            if (debug) throw error
            diagnostics.emit(
                StructuredDiagnosticEvent(
                    timestampMs = 0L,
                    domain = DiagnosticDomain.DI,
                    event = DiLocalFallbackEvent,
                    errorClass = error::class.java.simpleName,
                ),
            )
            fallbackSnapshot()
        }
    }

    private fun liveSnapshot(): LightSpotShellSnapshot = LightSpotShellSnapshot(
        articleMedia = ArticleMediaDependencies,
        hdrCapable = AppContainer.hdrCapabilitiesRepository.isHdrCapable(),
        hdrDisplayEnabled = AppContainer.hdrDisplaySettingsDataStore.hdrDisplayEnabled,
        setSecondaryUiVisible = { com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().setSecondaryUiVisible(it) },
        uiPerformanceGate = UiPerformanceGate { protected ->
            AppContainer.setUiPerformanceProtected(protected)
        },
        podcastPlayback = AppContainer.podcastPlaybackCoordinator,
        fallback = false,
        forceCandybarLandscapeUi = AppContainer.debugAdaptiveSettingsDataStore.forceCandybarLandscapeUi,
    )

    internal fun fallbackSnapshot(): LightSpotShellSnapshot = LightSpotShellSnapshot(
        articleMedia = FallbackArticleMedia,
        hdrCapable = false,
        hdrDisplayEnabled = flowOf(false),
        setSecondaryUiVisible = {},
        uiPerformanceGate = UiPerformanceGate { },
        podcastPlayback = com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator.fallback(),
        fallback = true,
    )
}

internal object FallbackArticleMedia : ArticleMediaFacade {
    override fun existsSync(url: String): Boolean = false
    override suspend fun warmArticleImageCoilFromRepository(context: Context, url: String): Boolean = false
    override fun isHdrCapable(): Boolean = false
    override fun peekArticleMediaSidecarEntry(
        articleLink: String,
        imageUrl: String,
    ): ArticleMediaSidecarStore.Entry? = null
    override fun getSync(url: String): String? = null
    override suspend fun get(url: String): String? = null
    override fun svgMarkupSidecarStore(): SvgMarkupSidecarStore = error("media fallback")
    override fun svgRasterCache(): SvgRasterCache = error("media fallback")
    override fun ithomeEventRepository(): IthomeEventRepository = error("media fallback")
    override suspend fun getVideoCoverUrlForBlock(link: String, blockKey: String): String? = null
    override suspend fun upsertArticleVideoCoverItem(link: String, item: VideoCoverCachedItem) = Unit
}
