package com.xmankevin.lightspot.data.parser

/**
 * 正文容器选择器：全文规范化（[ArticleContentParser]）与 WAF WebView 就绪探针共用，
 * 避免 Ars 专用选择器与解析器分叉；新 RSS 源只要落在常见正文容器即可被解锁链路识别。
 */
object ArticleBodyContentSelectors {

    /**
     * 常见正文容器（ifanr / tmtpost / IT之家 / Ars 等）。
     * 顺序：站点特化 → 通用 class / main。与历史 [ArticleContentParser] 列表一致，避免改解析行为。
     */
    val cssSelectors: List<String> = listOf(
        "article.c-article-content.s-single-article",
        "article.c-article-content",
        ".c-article-content.s-single-article",
        ".ep-article__body",
        ".o-article__body",
        "div.ep-article",
        "section.ep-article",
        "#paragraph",
        ".editor-content",
        ".tmt-post-content",
        ".article__content",
        "article .content",
        "article .article-content",
        "article .post-content",
        "article .entry-content",
        "#content",
        ".postcontent",
        ".post-content",
        ".post_content",
        "main .content",
        "main",
        "[data-role=\"content\"]",
        ".article-body",
        ".post-body",
        ".content-body",
        ".js-article-content",
        ".article-content",
        ".entry-content",
        ".content",
        "div.article",
    )

    /**
     * WAF 探针选择器：解析器列表 + 裸 `article`（Ars 等壳节点；文本量门槛仍防骨架误采）。
     * 不并入 [cssSelectors]，以免改变全文规范化的容器优选顺序。
     */
    val probeCssSelectors: List<String> = buildList {
        addAll(cssSelectors)
        if ("article" !in cssSelectors) add("article")
    }

    /**
     * HTML 粗检标记：比裸 `.content` 更有区分度，避免 challenge 页误命中。
     * 与 [cssSelectors] 同源维护；探针用完整选择器，验收用标记即可。
     */
    val htmlBodyMarkers: List<String> = listOf(
        "<article",
        "c-article-content",
        "ep-article",
        "o-article__body",
        "tmt-post-content",
        "editor-content",
        "article__content",
        "post-content",
        "entry-content",
        "article-content",
        "article-body",
        "post-body",
        "content-body",
        "js-article-content",
        "postcontent",
        "post_content",
        "id=\"paragraph\"",
        "data-role=\"content\"",
        "<main",
        "div class=\"article\"",
        "class=\"article\"",
    )

    fun htmlContainsBodyMarker(html: String): Boolean {
        val lower = html.lowercase()
        return htmlBodyMarkers.any { lower.contains(it) }
    }

    /**
     * WebView 探针：对选择器取最长 `textContent` 长度；达到 [ADEQUATE_TEXT_LEN] 即提前返回。
     * 只用 textContent（避免 innerText 触发布局）；无命中返回 `-1`。
     */
    fun textLengthProbeScript(): String {
        val quoted = probeCssSelectors.joinToString(",") { sel ->
            "'${sel.replace("\\", "\\\\").replace("'", "\\'")}'"
        }
        return """
            (function(){
              var sels=[$quoted];
              var max=-1;
              var thresh=$ADEQUATE_TEXT_LEN;
              for(var i=0;i<sels.length;i++){
                try{
                  var nodes=document.querySelectorAll(sels[i]);
                  for(var j=0;j<nodes.length;j++){
                    var raw=nodes[j].textContent||'';
                    if(raw.length<max)continue;
                    var n=raw.replace(/\s+/g,' ').trim().length;
                    if(n>max)max=n;
                    if(max>=thresh)return String(max);
                  }
                }catch(e){}
              }
              if(max<thresh && document.body){
                var n=(document.body.textContent||'').replace(/\s+/g,' ').trim().length;
                var code=document.body.querySelectorAll('script,style,noscript,template');
                for(var c=0;c<code.length;c++){
                  n-=(code[c].textContent||'').replace(/\s+/g,' ').trim().length;
                }
                var all=document.querySelectorAll('*');
                for(var s=0;s<all.length;s++){
                  var root=all[s].shadowRoot;
                  if(root) n+=(root.textContent||'').replace(/\s+/g,' ').trim().length;
                }
                if(n>max)max=n;
              }
              return String(max);
            })()
        """.trimIndent().replace("\n", "")
    }

    /** 与 [ArticleWafUnlockPolicy] 判定「正文已出现」同源阈值。 */
    const val ADEQUATE_TEXT_LEN = 1500
}
