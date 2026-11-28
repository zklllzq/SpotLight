package com.xmankevin.lightspot.ui.article
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.model.ArticleBlock
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
internal fun EmbedWebBlockView(
    block: ArticleBlock.EmbedWebBlock,
    modifier: Modifier = Modifier,
    embedWebViewPool: ArticleEmbedWebViewPool? = null,
) {
    if (embedWebViewPool != null) {
        EmbedWebBlockViewPooled(block, modifier, embedWebViewPool)
    } else {
        EmbedWebBlockViewLegacy(block, modifier)
    }
}

@Composable
internal fun EmbedWebBlockViewPooled(
    block: ArticleBlock.EmbedWebBlock,
    modifier: Modifier,
    pool: ArticleEmbedWebViewPool,
) {
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    pool.heightPxByUrl[block.url]
    val measuredPx = pool.heightPxByUrl[block.url]
    val defaultPx = ((block.estimatedHeight ?: 280) * density.density).toInt()
    val heightDp = ((measuredPx ?: defaultPx) / density.density)
        .toInt()
        .coerceIn(80, 4000)
        .dp
    val shape = ArticleImageShape
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .shadow(6.dp, shape, spotColor = Color.Black.copy(alpha = 0.2f))
            .clip(shape),
        shape = shape,
        color = LocalCardPanelBackground.current,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    val wv = pool.obtainWebView(block.url, isDark)
                    addView(
                        wv,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp),
            onRelease = { container ->
                val vg = container as ViewGroup
                val child = vg.getChildAt(0) as? WebView ?: return@AndroidView
                pool.detachFromParent(child)
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun EmbedWebBlockViewLegacy(
    block: ArticleBlock.EmbedWebBlock,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val isDark = isSystemInDarkTheme()
    var webViewHeightDp by remember(block.url) { mutableStateOf((block.estimatedHeight ?: 280).dp) }
    val webView = remember(block.url) { WebView(context) }

    DisposableEffect(block.url) {
        onDispose { webView.destroy() }
    }

    val shape = ArticleImageShape
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .shadow(6.dp, shape, spotColor = Color.Black.copy(alpha = 0.2f))
            .clip(shape),
        shape = shape,
        color = LocalCardPanelBackground.current,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        AndroidView(
            factory = {
                webView.apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onContentHeight(px: Int) {
                                val newDp = (px / density).toInt().coerceAtLeast(100)
                                webViewHeightDp = newDp.dp
                            }
                        },
                        "Android",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            val darkInject = if (isDark) {
                                "var d=document.createElement('style');" +
                                    "d.appendChild(document.createTextNode('body{filter:invert(0.9) hue-rotate(180deg);}'));" +
                                    "(document.head||document.documentElement).appendChild(d);"
                            } else ""
                            val js = """
                                (function(){
                                  try {
                                    var st=document.createElement('style');
                                    st.appendChild(document.createTextNode(
                                      'html,body{margin:0!important;padding:0!important;background:transparent!important;overflow-x:hidden;}'+
                                      'body{overflow-y:hidden;}'));
                                    (document.head||document.documentElement).appendChild(st);
                                    $darkInject
                                    function measure(){
                                      var b=document.body,e=document.documentElement;
                                      if(!b) return 280;
                                      return Math.ceil(Math.max(
                                        b.scrollHeight||0,b.offsetHeight||0,
                                        e.scrollHeight||0,e.clientHeight||0));
                                    }
                                    function report(){ Android.onContentHeight(measure()); }
                                    report();
                                    setTimeout(report,400);
                                  } catch(e) { Android.onContentHeight(280); }
                                })();
                            """.trimIndent()
                            view?.evaluateJavascript(js, null)
                        }
                    }
                    loadUrl(block.url)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(webViewHeightDp),
        )
    }
}

@Composable
internal fun MiniProgramPreviewCard(
    block: ArticleBlock.MiniProgramBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null
) {
    val label = block.title?.takeIf { it.isNotBlank() } ?: "打开小程序"
    UnifiedCard(
        onClick = { onLinkClick?.invoke(block.url) },
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(ArticleImageShape),
        groupPosition = UnifiedCardGroupPosition.Single,
        content = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Launch,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    )
}

