package com.xmankevin.lightspot.util.video

import android.webkit.JavascriptInterface

/**
 * YouTube 嵌入文档。
 * 播放器文档基址用文章页。文章页或回退地址落在 YouTube 自己的域名上时不用它做基址，
 * 否则嵌入播放器报错，全屏页只剩外部打开。
 * iframe 用 www.youtube.com/embed，已登录 Cookie 能进播放器；不用 nocookie。
 */
object YoutubeEmbedPolicy {

    val playerErrorCodes = setOf(100, 101, 150, 152, 153)

    fun baseUrl(articlePageUrl: String?): String {
        val page = articlePageUrl?.trim().orEmpty()
        return if (page.startsWith("http://") || page.startsWith("https://")) page else ""
    }

    /** 文章页优先。YouTube 域名和无法解析的地址都返回空，禁止用嵌入地址或首页当文档基址。 */
    fun playbackDocumentBase(articlePageUrl: String?, fallbackUrl: String): String {
        val article = baseUrl(articlePageUrl)
        if (article.isNotEmpty() && !isYoutubeDocumentHost(article)) return article
        val fallback = baseUrl(fallbackUrl)
        if (fallback.isNotEmpty() && !isYoutubeDocumentHost(fallback)) return fallback
        return ""
    }

    private fun isYoutubeDocumentHost(url: String): Boolean {
        val host = runCatching { java.net.URI(url.trim()).host?.lowercase() }.getOrNull() ?: return false
        return host == "youtu.be" ||
            host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com")
    }

    fun embedPageUrl(videoId: String): String =
        "https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&rel=0&modestbranding=1&fs=1&enablejsapi=1"

    fun iframeHtml(videoId: String, documentBase: String): String {
        val origin = pageOrigin(documentBase)
        val src = if (origin == null) {
            embedPageUrl(videoId)
        } else {
            embedPageUrl(videoId) + "&origin=" + java.net.URLEncoder.encode(origin, Charsets.UTF_8)
        }
        return """
            <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
            <body style="margin:0;background:#000">
            <iframe id="yt" width="100%" height="100%" src="$src"
              allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen
              style="position:fixed;inset:0;width:100%;height:100%;border:0"></iframe>
            <script>
            var yt = document.getElementById('yt');
            yt.addEventListener('load', function() {
              var hello = JSON.stringify({ event: 'listening', id: 'yt', channel: 'widget' });
              var tries = 0;
              var timer = setInterval(function() {
                if (yt.contentWindow) yt.contentWindow.postMessage(hello, '*');
                if (++tries >= 10) clearInterval(timer);
              }, 300);
            });
            window.addEventListener('message', function(e) {
              var data = e.data;
              if (typeof data === 'string') { try { data = JSON.parse(data); } catch (err) { return; } }
              if (!data) return;
              var code = data.info;
              if (data.event === 'onError' && window.LightSpotYt) window.LightSpotYt.onError(String(code));
            });
            </script>
            </body></html>
        """.trimIndent()
    }

    fun isPlayerError(code: Int): Boolean = code in playerErrorCodes

    private fun pageOrigin(url: String): String? {
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host ?: return null
        if (scheme != "http" && scheme != "https") return null
        return if (uri.port > 0) "$scheme://$host:${uri.port}" else "$scheme://$host"
    }
}

class YoutubeEmbedErrorGate(
    private val onError: (Int) -> Unit,
) {
    @JavascriptInterface
    fun onError(code: String) {
        val parsed = code.toIntOrNull() ?: return
        if (YoutubeEmbedPolicy.isPlayerError(parsed)) onError(parsed)
    }
}
