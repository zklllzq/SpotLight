package com.xmankevin.lightspot.ui.article

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.mutableStateMapOf

/**
 * 文章内 [ArticleBlock.EmbedWebBlock]（如 IT 之家事件卡片）在 [LazyColumn] 中滚动出屏后
 * 原实现会销毁 WebView，再次划入时整页重载导致卡顿与闪烁。
 * 本池按 URL 复用同一 [WebView] 实例，仅做父容器 detach/attach；高度通过防抖写入快照 map 驱动重组。
 */
class ArticleEmbedWebViewPool(
    private val context: Context,
) {
    /** 已测得内容高度（px），供 Compose 读并订阅重组 */
    val heightPxByUrl = mutableStateMapOf<String, Int>()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val webViews = mutableMapOf<String, WebView>()
    private val debounceByUrl = mutableMapOf<String, Runnable>()

    fun destroyAll() {
        debounceByUrl.values.forEach { mainHandler.removeCallbacks(it) }
        debounceByUrl.clear()
        webViews.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        webViews.clear()
        heightPxByUrl.clear()
    }

    fun detachFromParent(webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun obtainWebView(url: String, isDarkTheme: Boolean): WebView {
        webViews[url]?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val wv = WebView(context)
        wv.setBackgroundColor(Color.TRANSPARENT)
        wv.isVerticalScrollBarEnabled = false
        wv.isHorizontalScrollBarEnabled = false
        wv.isNestedScrollingEnabled = false
        wv.overScrollMode = android.view.View.OVER_SCROLL_NEVER
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                val darkInject = if (isDarkTheme) {
                    "var d=document.createElement('style');" +
                        "d.appendChild(document.createTextNode('body{filter:invert(0.9) hue-rotate(180deg);}'));" +
                        "(document.head||document.documentElement).appendChild(d);"
                } else ""
                val js = """
                    (function(){
                      try {
                        var st=document.createElement('style');
                        st.appendChild(document.createTextNode(
                          'html,body{margin:0!important;padding:0!important;background:transparent!important;overflow-x:hidden;}' +
                          'body{overflow-y:hidden;}'
                        ));
                        (document.head||document.documentElement).appendChild(st);
                        $darkInject
                        function measure(){
                          var b=document.body, e=document.documentElement;
                          if(!b) return 280;
                          var h=Math.ceil(Math.max(
                            b.scrollHeight||0, b.offsetHeight||0,
                            e.scrollHeight||0, e.clientHeight||0
                          ));
                          var el=b.firstElementChild;
                          if(el && el.getBoundingClientRect){
                            var r=el.getBoundingClientRect();
                            var bottom=Math.ceil(r.bottom + (window.scrollY||window.pageYOffset||0));
                            if(bottom>=80 && bottom < h - 8) h=bottom;
                          }
                          return Math.max(h, 80);
                        }
                        function report(){ Android.onContentHeight(measure()); }
                        report();
                        var b=document.body;
                        var n=0;
                        var mo=new MutationObserver(function(){
                          if(++n>16){ try{mo.disconnect();}catch(_){} return; }
                          clearTimeout(window.__lsEmbT);
                          window.__lsEmbT=setTimeout(report,120);
                        });
                        if(b) mo.observe(b,{childList:true,subtree:true,attributes:true});
                        setTimeout(function(){ try{mo.disconnect();}catch(_){} report(); },600);
                      } catch(e) { Android.onContentHeight(280); }
                    })();
                """.trimIndent()
                view?.evaluateJavascript(js, null)
            }
        }
        wv.addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onContentHeight(px: Int) {
                    val h = px.coerceIn(80, 8000)
                    mainHandler.post { scheduleHeightCommit(url, h) }
                }
            },
            "Android",
        )
        wv.loadUrl(url)
        webViews[url] = wv
        return wv
    }

    private fun scheduleHeightCommit(url: String, px: Int) {
        debounceByUrl.remove(url)?.let { mainHandler.removeCallbacks(it) }
        val run = Runnable {
            debounceByUrl.remove(url)
            if (heightPxByUrl[url] != px) heightPxByUrl[url] = px
        }
        debounceByUrl[url] = run
        mainHandler.postDelayed(run, 120)
    }
}
