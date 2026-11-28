package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectFavoriteImageUrlsTest {

    @Test
    fun `collects cover imageUrls and html img with absolute src`() {
        val articles = listOf(
            ExportedFavoriteArticle(
                link = "https://example.com/post",
                coverImageUrl = "https://cdn.example.com/cover.jpg",
                imageUrls = listOf("https://cdn.example.com/inline.jpg"),
                descriptionHtml = """<p>text</p><img src="/relative.png"/>""",
            ),
        )
        val urls = collectFavoriteImageUrls(articles)
        assertTrue(urls.contains("https://cdn.example.com/cover.jpg"))
        assertTrue(urls.contains("https://cdn.example.com/inline.jpg"))
        assertTrue(urls.any { it.contains("relative.png") })
    }

    @Test
    fun `empty articles yields empty list`() {
        assertEquals(emptyList<String>(), collectFavoriteImageUrls(emptyList()))
    }
}
