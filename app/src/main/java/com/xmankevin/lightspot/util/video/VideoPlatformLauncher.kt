package com.xmankevin.lightspot.util.video

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log

/**
 * 视频外链：优先打开已安装平台 App（deep link / 包名 Intent），失败则浏览器打开 HTTPS 原文。
 */
object VideoPlatformLauncher {

    private const val TAG = "VideoPlatformLauncher"
    private const val TENCENT_VIDEO_PACKAGE = "com.tencent.qqlive"

    fun launch(context: Context, source: VideoSource): Boolean {
        for (intent in appIntentsFor(context, source)) {
            if (intent.resolveActivity(context.packageManager) == null) continue
            val ok = runCatching {
                context.startActivity(intent)
            }.onFailure { e ->
                Log.w(TAG, "startActivity failed uri=${intent.data} pkg=${intent.`package`}", e)
            }.isSuccess
            if (ok) {
                Log.d(TAG, "launch ok kind=${source::class.simpleName} uri=${intent.data}")
                return true
            }
        }
        val browserUrl = browserUrlFor(source) ?: return false
        Log.d(TAG, "launch browser fallback url=$browserUrl kind=${source::class.simpleName}")
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(browserUrl)))
        }.isSuccess
    }

    fun launchUrl(context: Context, url: String, providerHint: String? = null): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        return launch(context, VideoSourceResolver.resolve(trimmed, providerHint))
    }

    internal fun browserUrlFor(source: VideoSource): String? = when (source) {
        is VideoSource.YoutubeEmbed -> source.originalUrl
        is VideoSource.VimeoEmbed -> source.originalUrl
        is VideoSource.BilibiliEmbed -> source.originalUrl
        is VideoSource.TencentVideoEmbed -> source.originalUrl
        is VideoSource.YoukuEmbed -> source.originalUrl
        is VideoSource.IqiyiEmbed -> source.originalUrl
        is VideoSource.GenericIframe -> source.originalUrl.ifBlank { source.embedUrl }
        is VideoSource.DiantvEmbed -> source.playerUrl
        is VideoSource.DirectStream -> source.url
        is VideoSource.Unsupported -> source.url.takeIf { it.startsWith("http", ignoreCase = true) }
    }

    /**
     * 腾讯视频 App URI：优先 VideoDetailActivity（SplashVideoDetailActivity 直达播放页）；
     * `txvideo://v.qq.com/x/page/` 仅打开 QQLiveOpenActivity 首页，不能进指定视频。
     */
    internal fun tencentAppLaunchUris(
        videoId: String?,
        coverId: String?,
        originalUrl: String,
    ): List<String> = buildList {
        videoId?.takeIf { it.isNotBlank() }?.let { vid ->
            add("txvideo://v.qq.com/VideoDetailActivity?vid=$vid")
            add("tenvideo2://?action=10&vid=$vid")
            add("tenvideo2://?action=66&vid=$vid")
        }
        coverId?.takeIf { it.isNotBlank() }?.let { cid ->
            add("txvideo://v.qq.com/VideoDetailActivity?cid=$cid")
        }
        if (originalUrl.startsWith("https://", ignoreCase = true)) {
            add(originalUrl)
        }
    }

    internal fun appIntentsFor(context: Context, source: VideoSource): List<Intent> = when (source) {
        is VideoSource.BilibiliEmbed -> {
            val bvid = source.bvid?.takeIf { it.isNotBlank() }
            buildList {
                if (bvid != null) {
                    add(viewIntent("bilibili://video/$bvid"))
                    add(viewIntent("https://www.bilibili.com/video/$bvid"))
                }
                add(viewIntent(source.originalUrl))
            }
        }
        is VideoSource.YoutubeEmbed -> listOf(
            viewIntent("vnd.youtube://${source.videoId}"),
            viewIntent("https://www.youtube.com/watch?v=${source.videoId}"),
        )
        is VideoSource.TencentVideoEmbed -> {
            val uris = tencentAppLaunchUris(source.videoId, source.coverId, source.originalUrl)
            val appSchemes = uris.filter { !it.startsWith("https://", ignoreCase = true) }
            val httpsUrls = uris.filter { it.startsWith("https://", ignoreCase = true) }
            buildList {
                if (isPackageInstalled(context, TENCENT_VIDEO_PACKAGE)) {
                    appSchemes.forEach { uri ->
                        add(
                            viewIntent(uri).apply {
                                setPackage(TENCENT_VIDEO_PACKAGE)
                            },
                        )
                    }
                }
                appSchemes.forEach { uri -> add(viewIntent(uri)) }
                httpsUrls.forEach { uri -> add(viewIntent(uri)) }
            }
        }
        is VideoSource.YoukuEmbed -> {
            val vid = source.videoId?.takeIf { it.isNotBlank() }
            buildList {
                if (vid != null) {
                    add(viewIntent("youku://play?vid=$vid"))
                }
                add(viewIntent(source.originalUrl))
            }
        }
        is VideoSource.IqiyiEmbed -> {
            val vid = source.videoId?.takeIf { it.isNotBlank() }
            buildList {
                if (vid != null) {
                    add(viewIntent("iqiyi://mobile/player?tvid=$vid"))
                }
                add(viewIntent(source.originalUrl))
            }
        }
        is VideoSource.VimeoEmbed -> listOf(
            viewIntent("vnd.vimeo.video/${source.videoId}"),
            viewIntent(source.originalUrl),
        )
        is VideoSource.GenericIframe,
        is VideoSource.DiantvEmbed,
        is VideoSource.DirectStream,
        is VideoSource.Unsupported -> emptyList()
    }

    private fun viewIntent(uri: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(packageName, PackageManager.MATCH_DEFAULT_ONLY)
            true
        }.getOrDefault(false)
}
