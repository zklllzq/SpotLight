package com.xmankevin.lightspot.util.article
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarBuilder
import com.xmankevin.lightspot.data.media.ArticleMediaSidecarStore
import com.xmankevin.lightspot.data.model.ArticleBlock

object ArticleMediaSidecarPersistence {

    fun persistForArticle(
        link: String,
        blocks: List<ArticleBlock>,
        parseHints: Map<String, ArticleMediaSidecarStore.Entry>,
        store: ArticleMediaSidecarStore,
    ) {
        val merged = ArticleMediaSidecarBuilder.merge(link, blocks, parseHints)
        store.save(link, merged)
    }
}
