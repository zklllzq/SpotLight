package com.xmankevin.lightspot.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.xmankevin.lightspot.ui.shell.LightSpotShellDependencies
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.ui.business.UnifiedWebVideoPlayer
import com.xmankevin.lightspot.ui.business.WebVideoLoginWindowStore
import com.xmankevin.lightspot.ui.business.VideoPlayerView
import com.xmankevin.lightspot.ui.business.buildIframeEmbedHtml
import com.xmankevin.lightspot.ui.theme.LightSpotTheme
import com.xmankevin.lightspot.util.video.ActiveVideoPlayerCoordinator
import com.xmankevin.lightspot.util.video.BilibiliEmbedHelper
import com.xmankevin.lightspot.util.video.BilibiliPlayInfoResolver
import com.xmankevin.lightspot.util.video.BilibiliPlayerTapFix
import com.xmankevin.lightspot.util.video.VideoSource
import com.xmankevin.lightspot.util.video.VideoSourceResolver

/**
 * 独占的视频全屏播放 Activity。承接直链（ExoPlayer）与 iframe 嵌入视频（YouTube / Vimeo / Bilibili / 通用 iframe）。
 *
 * 入口：[start] 工厂方法按 [VideoSource] 构造 Intent。
 *
 * 返回键语义（plan §10-D.8）：
 *   1. 若 WebView 正在显示内嵌 customView（视频内部全屏），先 `onHideCustomView` 退出
 *   2. 否则 finish()；Coordinator 的位置已在播放器 DisposableEffect 内回写
 */
class VideoPlayerActivity : ComponentActivity() {

    private val shell = LightSpotShellDependencies.resolveLocals(
        debug = com.xmankevin.lightspot.BuildConfig.DEBUG,
    )

    /** 直板机方向状态：本 Activity 独立一份（视频全屏不属于图片全屏例外）。 */
    private val candybarOrientation = com.xmankevin.lightspot.ui.adaptive.CandybarOrientationState()

    companion object {
        private const val EXTRA_BLOCK_ID = "extra_block_id"
        private const val EXTRA_SOURCE_KIND = "extra_kind"          // String: DIRECT / YOUTUBE / VIMEO / BILIBILI / TENCENT / IFRAME
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_COVER = "extra_cover"
        private const val EXTRA_MIME_HINT = "extra_mime_hint"
        private const val EXTRA_YT_ID = "extra_yt_id"
        private const val EXTRA_VIMEO_ID = "extra_vimeo_id"
        private const val EXTRA_BVID = "extra_bvid"
        private const val EXTRA_AID = "extra_aid"
        private const val EXTRA_CID = "extra_cid"
        private const val EXTRA_TENCENT_VID = "extra_tencent_vid"
        private const val EXTRA_TENCENT_CID = "extra_tencent_cid"
        private const val EXTRA_YOUKU_VID = "extra_youku_vid"
        private const val EXTRA_IQIYI_VID = "extra_iqiyi_vid"
        private const val EXTRA_PLAYER_URL = "extra_player_url"
        private const val EXTRA_DIRECT_URL = "extra_direct_url"
        private const val EXTRA_ORIGINAL_URL = "extra_original_url"
        private const val EXTRA_ARTICLE_PAGE = "extra_article_page"

        /** 按 [VideoSource] 构造启动 Intent，便于调用点一行启动 Activity。 */
        fun intentFor(
            context: Context,
            blockId: String,
            source: VideoSource,
            coverUrl: String?,
            articlePageUrl: String? = null,
        ): Intent = Intent(context, VideoPlayerActivity::class.java).apply {
            putExtra(EXTRA_BLOCK_ID, blockId)
            putExtra(EXTRA_COVER, coverUrl)
            putExtra(EXTRA_ARTICLE_PAGE, articlePageUrl)
            when (source) {
                is VideoSource.DirectStream -> {
                    putExtra(EXTRA_SOURCE_KIND, "DIRECT")
                    putExtra(EXTRA_URL, source.url)
                    putExtra(EXTRA_MIME_HINT, source.mimeHint)
                }
                is VideoSource.YoutubeEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "YOUTUBE")
                    putExtra(EXTRA_URL, source.originalUrl)
                    putExtra(EXTRA_YT_ID, source.videoId)
                }
                is VideoSource.VimeoEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "VIMEO")
                    putExtra(EXTRA_URL, source.originalUrl)
                    putExtra(EXTRA_VIMEO_ID, source.videoId)
                }
                is VideoSource.BilibiliEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "BILIBILI")
                    putExtra(EXTRA_URL, source.originalUrl)
                    putExtra(EXTRA_BVID, source.bvid)
                    putExtra(EXTRA_AID, source.aid)
                    putExtra(EXTRA_CID, source.cid)
                }
                is VideoSource.TencentVideoEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "TENCENT")
                    putExtra(EXTRA_URL, source.originalUrl)
                    putExtra(EXTRA_TENCENT_VID, source.videoId)
                    putExtra(EXTRA_TENCENT_CID, source.coverId)
                }
                is VideoSource.YoukuEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "YOUKU")
                    putExtra(EXTRA_URL, source.originalUrl)
                    putExtra(EXTRA_YOUKU_VID, source.videoId)
                }
                is VideoSource.IqiyiEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "IQIYI")
                    putExtra(EXTRA_URL, source.originalUrl)
                    putExtra(EXTRA_IQIYI_VID, source.videoId)
                }
                is VideoSource.GenericIframe -> {
                    putExtra(EXTRA_SOURCE_KIND, "IFRAME")
                    putExtra(EXTRA_URL, source.embedUrl)
                }
                is VideoSource.DiantvEmbed -> {
                    putExtra(EXTRA_SOURCE_KIND, "DIANTV")
                    putExtra(EXTRA_URL, source.playerUrl)
                    putExtra(EXTRA_PLAYER_URL, source.playerUrl)
                    putExtra(EXTRA_ORIGINAL_URL, source.originalUrl)
                }
                is VideoSource.Unsupported -> {
                    putExtra(EXTRA_SOURCE_KIND, "UNSUPPORTED")
                    putExtra(EXTRA_URL, source.url)
                }
            }
        }

        /** 解析 Intent extras 回 [VideoSource]。未知字段走 Resolver 兜底。 */
        fun readSourceFromIntent(intent: Intent): VideoSource? {
            val kind = intent.getStringExtra(EXTRA_SOURCE_KIND) ?: return null
            val url = intent.getStringExtra(EXTRA_URL) ?: return null
            return when (kind) {
                "DIRECT" -> {
                    val mime = intent.getStringExtra(EXTRA_MIME_HINT)
                    val fromResolver = VideoSourceResolver.resolve(url)
                    if (fromResolver is VideoSource.DirectStream) fromResolver.copy(mimeHint = mime)
                    else VideoSource.DirectStream(
                        url = url,
                        container = VideoSource.DirectStream.Container.Unknown,
                        mimeHint = mime
                    )
                }
                "YOUTUBE" -> intent.getStringExtra(EXTRA_YT_ID)
                    ?.let { VideoSource.YoutubeEmbed(videoId = it, originalUrl = url) }
                "VIMEO" -> intent.getStringExtra(EXTRA_VIMEO_ID)
                    ?.let { VideoSource.VimeoEmbed(videoId = it, originalUrl = url) }
                "BILIBILI" -> {
                    val bvid = intent.getStringExtra(EXTRA_BVID)
                    val aid = intent.getStringExtra(EXTRA_AID)
                    val cid = intent.getStringExtra(EXTRA_CID)
                    if (bvid.isNullOrBlank() && aid.isNullOrBlank() && cid.isNullOrBlank()) null
                    else VideoSource.BilibiliEmbed(
                        bvid = bvid?.takeIf { it.isNotBlank() },
                        aid = aid?.takeIf { it.isNotBlank() },
                        cid = cid?.takeIf { it.isNotBlank() },
                        originalUrl = url
                    )
                }
                "TENCENT" -> {
                    val vid = intent.getStringExtra(EXTRA_TENCENT_VID)
                    val cid = intent.getStringExtra(EXTRA_TENCENT_CID)
                    if (vid.isNullOrBlank() && cid.isNullOrBlank()) null
                    else VideoSource.TencentVideoEmbed(
                        videoId = vid?.takeIf { it.isNotBlank() },
                        coverId = cid?.takeIf { it.isNotBlank() },
                        originalUrl = url,
                    )
                }
                "YOUKU" -> {
                    val vid = intent.getStringExtra(EXTRA_YOUKU_VID)
                    VideoSource.YoukuEmbed(
                        videoId = vid?.takeIf { it.isNotBlank() },
                        originalUrl = url,
                    )
                }
                "IQIYI" -> {
                    val vid = intent.getStringExtra(EXTRA_IQIYI_VID)
                    VideoSource.IqiyiEmbed(
                        videoId = vid?.takeIf { it.isNotBlank() },
                        originalUrl = url,
                    )
                }
                "IFRAME" -> VideoSource.GenericIframe(embedUrl = url, originalUrl = url)
                "DIANTV" -> {
                    val playerUrl = intent.getStringExtra(EXTRA_PLAYER_URL) ?: url
                    val originalUrl = intent.getStringExtra(EXTRA_ORIGINAL_URL) ?: playerUrl
                    VideoSource.DiantvEmbed(
                        playerUrl = playerUrl,
                        originalUrl = originalUrl
                    )
                }
                "UNSUPPORTED" -> VideoSource.Unsupported(url, VideoSource.Unsupported.Reason.UnknownProvider)
                else -> null
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val blockId = intent.getStringExtra(EXTRA_BLOCK_ID) ?: run {
            finish()
            return
        }
        val source = readSourceFromIntent(intent) ?: run {
            finish()
            return
        }
        val coverUrl = intent.getStringExtra(EXTRA_COVER)

        // 窗口 HDR 与直板机方向须在挂内容前定好；两个首值挂起读取，不阻塞主线程。
        lifecycleScope.launch {
            applyHdrWindowColorMode(shell.hdrDisplayEnabled.first())
            // Debug「直板机横屏父子级」开关随主页一致：开着时本 Activity 同样放开 SENSOR
            candybarOrientation.setForceLandscapeUi(shell.forceCandybarLandscapeUi.first())
            candybarOrientation.sync(this@VideoPlayerActivity)
            setVideoContent(blockId, source, coverUrl)
        }
    }

    private fun setVideoContent(blockId: String, source: VideoSource, coverUrl: String?) {
        setContent {
            val hdrDisplayEnabled by shell.hdrDisplayEnabled
                .collectAsStateWithLifecycle(initialValue = true)
            val hdrGlowOverlayCoordinator = remember {
                com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator()
            }
            val paneDrag = remember { com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession() }
            com.xmankevin.lightspot.ui.shell.LightSpotShellRoot(
                hdrDisplayEnabled = hdrDisplayEnabled,
                hdrGlowOverlayCoordinator = hdrGlowOverlayCoordinator,
                paneDrag = paneDrag,
                candybarOrientation = candybarOrientation,
            ) {
                com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayRoot(
                    layerHdr = com.xmankevin.lightspot.ui.business.rememberHdrGlowLayerHdr(),
                    modifier = Modifier.fillMaxSize(),
                )
                LightSpotTheme {
                var isCustomViewShown by remember { mutableStateOf(false) }
                val exitFullscreenRef = remember { mutableStateOf<(() -> Unit)?>(null) }

                // 拦截系统返回：优先退出内嵌全屏，其次 finish
                val backCallback = remember {
                    object : OnBackPressedCallback(enabled = true) {
                        override fun handleOnBackPressed() {
                            if (WebVideoLoginWindowStore.close()) return
                            val exit = exitFullscreenRef.value
                            if (exit != null) {
                                exit.invoke()
                                return
                            }
                            finish()
                        }
                    }
                }
                DisposableEffect(Unit) {
                    onBackPressedDispatcher.addCallback(backCallback)
                    onDispose { backCallback.remove() }
                }

                LaunchedEffect(blockId) {
                    ActiveVideoPlayerCoordinator.pausePodcastIfPlayingWithFade(this@VideoPlayerActivity)
                    ActiveVideoPlayerCoordinator.acquire(blockId) { /* 由 DisposableEffect 释放 */ }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    when (source) {
                        is VideoSource.DirectStream -> {
                            VideoPlayerView(
                                videoUrl = source.url,
                                coverUrl = coverUrl,
                                onDismiss = { finish() },
                                modifier = Modifier.fillMaxSize(),
                                blockId = blockId,
                                mimeHint = source.mimeHint,
                                respectSafeArea = true,
                                useSurfaceView = true
                            )
                        }
                        is VideoSource.YoutubeEmbed -> {
                            val articlePage = intent.getStringExtra(EXTRA_ARTICLE_PAGE)
                            val base = com.xmankevin.lightspot.util.video.YoutubeEmbedPolicy
                                .playbackDocumentBase(articlePage, source.originalUrl)
                            var playerFailed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                            val bridge = androidx.compose.runtime.remember {
                                com.xmankevin.lightspot.util.video.YoutubeEmbedErrorGate { code ->
                                    android.util.Log.d("UnifiedWebVideo", "youtube player error code=$code")
                                    runOnUiThread { playerFailed = true }
                                }
                            }
                            if (playerFailed) {
                                Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    com.xmankevin.lightspot.ui.unified.UnifiedCircleButton(
                                        onClick = {
                                            if (!com.xmankevin.lightspot.util.video.VideoPlatformLauncher.launch(this@VideoPlayerActivity, source)) {
                                                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(source.originalUrl)))
                                            }
                                        },
                                        icon = com.xmankevin.lightspot.ui.unified.icon.AppIconStore.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "外部打开",
                                    )
                                }
                            } else {
                                UnifiedWebVideoPlayer(
                                    embedHtml = com.xmankevin.lightspot.util.video.YoutubeEmbedPolicy.iframeHtml(source.videoId, base),
                                    pageBaseUrl = base,
                                    directUrl = null,
                                    onCustomViewShownChange = { isCustomViewShown = it },
                                    exitFullscreenRef = exitFullscreenRef,
                                    javascriptBridgeName = "LightSpotYt",
                                    javascriptBridge = bridge,
                                    loginContinueUrl = com.xmankevin.lightspot.util.video.YoutubeEmbedPolicy
                                        .embedPageUrl(source.videoId),
                                )
                            }
                        }
                        is VideoSource.VimeoEmbed -> {
                            val embed = "https://player.vimeo.com/video/${source.videoId}?autoplay=1"
                            UnifiedWebVideoPlayer(
                                embedHtml = null,
                                pageBaseUrl = null,
                                directUrl = embed,
                                onCustomViewShownChange = { isCustomViewShown = it },
                                exitFullscreenRef = exitFullscreenRef,
                                extraHeaders = mapOf("Referer" to "https://vimeo.com/")
                            )
                        }
                        is VideoSource.BilibiliEmbed -> {
                            BilibiliWebPlayer(
                                source = source,
                                onCustomViewShownChange = { isCustomViewShown = it },
                                exitFullscreenRef = exitFullscreenRef
                            )
                        }
                        is VideoSource.TencentVideoEmbed -> {
                            val embed = source.videoId?.takeIf { it.isNotBlank() }?.let { vid ->
                                "https://v.qq.com/txp/iframe/player.html?vid=$vid&autoplay=1"
                            } ?: source.originalUrl
                            UnifiedWebVideoPlayer(
                                embedHtml = null,
                                pageBaseUrl = null,
                                directUrl = embed,
                                onCustomViewShownChange = { isCustomViewShown = it },
                                exitFullscreenRef = exitFullscreenRef,
                                extraHeaders = mapOf("Referer" to "https://v.qq.com/")
                            )
                        }
                        is VideoSource.YoukuEmbed -> {
                            val embed = source.videoId?.takeIf { it.isNotBlank() }?.let { vid ->
                                "https://player.youku.com/embed/$vid?autoplay=1"
                            } ?: source.originalUrl
                            UnifiedWebVideoPlayer(
                                embedHtml = null,
                                pageBaseUrl = null,
                                directUrl = embed,
                                onCustomViewShownChange = { isCustomViewShown = it },
                                exitFullscreenRef = exitFullscreenRef,
                                extraHeaders = mapOf("Referer" to "https://www.youku.com/")
                            )
                        }
                        is VideoSource.IqiyiEmbed -> {
                            val embed = source.videoId?.takeIf { it.isNotBlank() }?.let { vid ->
                                "https://open.iqiyi.com/developer/player_js/coopPlayerIndex.html?vid=$vid&autoplay=1"
                            } ?: source.originalUrl
                            UnifiedWebVideoPlayer(
                                embedHtml = null,
                                pageBaseUrl = null,
                                directUrl = embed,
                                onCustomViewShownChange = { isCustomViewShown = it },
                                exitFullscreenRef = exitFullscreenRef,
                                extraHeaders = mapOf("Referer" to "https://www.iqiyi.com/")
                            )
                        }
                        is VideoSource.GenericIframe -> {
                            UnifiedWebVideoPlayer(
                                embedHtml = null,
                                pageBaseUrl = null,
                                directUrl = source.embedUrl,
                                onCustomViewShownChange = { isCustomViewShown = it },
                                exitFullscreenRef = exitFullscreenRef
                            )
                        }
                        is VideoSource.DiantvEmbed -> {
                            // www.tmtpost.com/get_post_video 桌面/Mobile UA 302→MP4 直链（curl 验证 www→m→mp4），
                            // ExoPlayer follow redirect 立即播放；不走 WebView（WebView UA 特征被服务器识别后循环重定向 ERR_TOO_MANY_REDIRECTS）
                            VideoPlayerView(
                                videoUrl = source.playerUrl,
                                coverUrl = coverUrl,
                                onDismiss = { finish() },
                                modifier = Modifier.fillMaxSize(),
                                blockId = blockId,
                                mimeHint = null,
                                respectSafeArea = true,
                                useSurfaceView = true
                            )
                        }
                        is VideoSource.Unsupported -> {
                            // Activity 启动前 ArticleScreen 已降级为 Intent.ACTION_VIEW，
                            // 理论上不会走到此分支；保留兜底，避免崩溃
                            BlackBox()
                        }
                    }
                }
            }
                }
        }
    }

    private fun applyHdrWindowColorMode(hdrDisplayEnabled: Boolean) {
        // HDR 视频全屏：开关开且设备 capable 时切窗口 HDR（D6）。Manifest 不再声明 colorMode=hdr，
        // 运行时按门控决定是否启用 HDR，关闭开关或非 capable 时窗口保持默认 SDR。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val capable = shell.hdrCapable
            android.util.Log.i(
                "LightSpot/HdrVideo",
                "onCreate hdrDisplayEnabled=$hdrDisplayEnabled isHdrCapable=$capable sdk=${Build.VERSION.SDK_INT}"
            )
            if (hdrDisplayEnabled && capable) {
                window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR
                android.util.Log.i("LightSpot/HdrVideo", "window.colorMode set to HDR")
            } else {
                android.util.Log.i("LightSpot/HdrVideo", "window.colorMode stays DEFAULT (SDR)")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shell.setSecondaryUiVisible(true)
    }

    override fun onPause() {
        shell.setSecondaryUiVisible(false)
        super.onPause()
    }

    override fun onDestroy() {
        val blockId = intent.getStringExtra(EXTRA_BLOCK_ID)
        if (!blockId.isNullOrBlank()) {
            // 位置已由 VideoPlayerView 的 DisposableEffect 回写；这里仅保证 owner 归零
            if (ActiveVideoPlayerCoordinator.isOwnerOf(blockId)) {
                ActiveVideoPlayerCoordinator.release(blockId, ActiveVideoPlayerCoordinator.savedPositionMs(blockId))
            }
        }
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun BlackBox() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
    )
}

@androidx.compose.runtime.Composable
private fun BilibiliWebPlayer(
    source: VideoSource.BilibiliEmbed,
    onCustomViewShownChange: (Boolean) -> Unit,
    exitFullscreenRef: androidx.compose.runtime.MutableState<(() -> Unit)?>
) {
    var enriched by remember(source) { mutableStateOf<VideoSource.BilibiliEmbed?>(null) }
    LaunchedEffect(source) {
        enriched = BilibiliPlayInfoResolver.enrich(source)
    }
    val ready = enriched
    if (ready == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Color.White)
        }
    } else {
        val embed = BilibiliEmbedHelper.buildPlayerPageUrl(ready)
        UnifiedWebVideoPlayer(
            embedHtml = null,
            pageBaseUrl = null,
            directUrl = embed,
            onCustomViewShownChange = onCustomViewShownChange,
            exitFullscreenRef = exitFullscreenRef,
            extraHeaders = mapOf("Referer" to "https://www.bilibili.com/"),
            userAgentOverride = BilibiliEmbedHelper.EMBED_USER_AGENT,
            onPageFinishedScripts = listOf(BilibiliPlayerTapFix.installScript),
        )
    }
}
