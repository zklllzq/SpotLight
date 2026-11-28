package com.xmankevin.lightspot.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleMediaUrlPolicyTest {

    @Test
    fun ithome_strips_x_bce_process() {
        val raw =
            "https://img.ithome.com/newsuploadfiles/2026/6/600fbeb8-dc8c-4d54-a0cd-15dc4dfa1c47.jpg?x-bce-process=image/format,f_auto"
        val out = ArticleMediaUrlPolicy.rewrite(raw, "www.ithome.com")
        assertEquals(
            "https://img.ithome.com/newsuploadfiles/2026/6/600fbeb8-dc8c-4d54-a0cd-15dc4dfa1c47.jpg",
            out,
        )
        assertFalse(out.contains("x-bce-process"))
    }

    @Test
    fun ifanr_strips_bang_resize_suffix() {
        val raw = "https://s3.ifanr.com/images/ep/uploads/lark2pad_upload/test.jpg!720"
        assertEquals(
            "https://s3.ifanr.com/images/ep/uploads/lark2pad_upload/test.jpg",
            ArticleMediaUrlPolicy.rewrite(raw, "www.ifanr.com"),
        )
    }

    @Test
    fun sspai_strips_imageView2_query() {
        val raw = "https://cdn.sspai.com/uploads/article/abc.jpg?imageView2/2/w/400/format/webp"
        assertEquals(
            "https://cdn.sspai.com/uploads/article/abc.jpg",
            ArticleMediaUrlPolicy.rewrite(raw, "sspai.com"),
        )
    }

    @Test
    fun sspai_strips_path_scaled_suffix() {
        val raw = "https://cdn.sspai.com/uploads/article/hero-1200x800.jpg"
        assertEquals(
            "https://cdn.sspai.com/uploads/article/hero.jpg",
            ArticleMediaUrlPolicy.rewrite(raw, "sspai.com"),
        )
    }

    @Test
    fun leiphone_strips_oss_process_and_thumb_suffix() {
        val withQuery =
            "https://static.leiphone.com/uploads/new_website/cell.jpg?x-oss-process=image/resize,w_400"
        assertEquals(
            "https://static.leiphone.com/uploads/new_website/cell.jpg",
            ArticleMediaUrlPolicy.rewrite(withQuery, "www.leiphone.com"),
        )
        val withSuffix = "https://static.leiphone.com/uploads/cell.jpg@!thumb"
        assertEquals(
            "https://static.leiphone.com/uploads/cell.jpg",
            ArticleMediaUrlPolicy.rewrite(withSuffix, "www.leiphone.com"),
        )
    }

    @Test
    fun wordpress_strips_scaled_suffix_and_resize_query() {
        val scaled =
            "https://cdn.arstechnica.net/wp-content/uploads/2026/06/macos-tahoe-clear-150x150.jpg"
        assertEquals(
            "https://cdn.arstechnica.net/wp-content/uploads/2026/06/macos-tahoe-clear.jpg",
            ArticleMediaUrlPolicy.rewrite(scaled, "arstechnica.net"),
        )
        val query =
            "https://example.com/wp-content/uploads/2026/01/photo.jpg?resize=300%2C200&ssl=1"
        assertEquals(
            "https://example.com/wp-content/uploads/2026/01/photo.jpg",
            ArticleMediaUrlPolicy.rewrite(query, "example.com"),
        )
    }

    @Test
    fun unknown_host_is_no_op() {
        val url = "https://cdn.example.com/a.jpg?w=400"
        assertEquals(url, ArticleMediaUrlPolicy.rewrite(url, "example.com"))
    }

    @Test
    fun normalizer_applies_policy_after_resolve() {
        val html = """
            <div id="paragraph">
              <p><img data-original="https://img.ithome.com/newsuploadfiles/2026/6/x.jpg?x-bce-process=image/format,f_auto" /></p>
            </div>
        """.trimIndent()
        val link = "https://www.ithome.com/0/970/583.htm"
        val parsed = com.xmankevin.lightspot.data.parser.ArticleContentParser.parse(html, link)
        val resolved = com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
            .resolveBlockMediaUrls(parsed, link)
        val image = resolved.filterIsInstance<com.xmankevin.lightspot.data.model.ArticleBlock.ImageBlock>().single()
        assertEquals("https://img.ithome.com/newsuploadfiles/2026/6/x.jpg", image.url)
    }

    @Test
    fun articleImageUrls_delegates_rewrite() {
        val raw = "https://s3.ifanr.com/a.png!720"
        assertTrue(com.xmankevin.lightspot.data.image.ArticleImageUrls.hasCdnDegradeParams(
            "https://img.ithome.com/x.jpg?x-bce-process=image/format,f_auto",
        ))
        assertEquals(
            "https://s3.ifanr.com/a.png",
            com.xmankevin.lightspot.data.image.ArticleImageUrls.rewriteForFetch(raw, "https://www.ifanr.com/1"),
        )
    }
}
