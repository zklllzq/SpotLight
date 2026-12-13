package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.media.ArticleMediaSidecarBuilder
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleMediaSidecarParserTest {

    @Test
    fun emptyAttributesAndSelfLinksNeverBecomePhotosOrMaskRealSources() {
        val link = "https://news.example/story/"
        val html = """
            <article>
              <img data-src="" src="actual.jpg">
              <img src=" ">
              <img src="#credit">
              <img src="$link">
              <img data-original="$link#skip" src="/other.png">
              <img src="" data-srcset="small.jpg 320w, full.jpg 1280w">
              <img src="${link}?asset=1">
            </article>
        """.trimIndent()
        val images = ArticleContentParser.parse(html, link).filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(
            listOf("${link}actual.jpg", "https://news.example/other.png", "${link}full.jpg", "${link}?asset=1"),
            images.map { it.url },
        )
    }

    @Test
    fun pictureFiltersInvalidCandidatesBeforeRankingAndResolvesAgainstDocumentBase() {
        val page = "https://news.example/story/123"
        val html = """
            <base href="/pictures/">
            <picture><source srcset="" data-srcset="small.jpg 300w, large.jpg 900w, $page 1800w">
              <img src="">
            </picture>
            <video src="" poster=""><source src=""><source src="movie.mp4"></video>
            <audio src="#"><source src="sound.mp3"></audio>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, page)
        val base = "https://news.example/pictures/"
        assertEquals("${base}large.jpg", blocks.filterIsInstance<ArticleBlock.ImageBlock>().single().url)
        val video = blocks.filterIsInstance<ArticleBlock.VideoBlock>().single()
        assertEquals("${base}movie.mp4", video.url)
        assertEquals(null, video.poster)
        assertEquals("${base}sound.mp3", blocks.filterIsInstance<ArticleBlock.AudioBlock>().single().url)
    }

    @Test
    fun srcsetKeepsCommasInsideUrlsAndSkipsInlinePlaceholders() {
        val page = "https://news.example/article?id=4"
        val html = """
            <img srcset="data:image/gif;base64,AAAA 2000w, data:image/png;base64,BBBB 1800w, /resize/800,600/photo.jpg 800w">
            <img srcset="?id=4 1000w, ?image=5 500w">
        """.trimIndent()
        val images = ArticleContentParser.parse(html, page).filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(
            listOf("https://news.example/resize/800,600/photo.jpg", "https://news.example/article?image=5"),
            images.map { it.url },
        )
    }

    @Test
    fun knownVideoPageSurvivesButCannotServeAsItsOwnPoster() {
        val page = "https://www.youtube.com/watch?v=abcdefghijk"
        val video = ArticleBlock.VideoBlock(url = page, poster = page, provider = "youtube")
        assertEquals(
            listOf(video.copy(poster = null)),
            ArticleContentNormalizer.resolveBlockMediaUrls(listOf(video), page),
        )
    }

    @Test
    fun oldSnapshotDropsOnlySelfMediaIncludingNestedImagesNotArticleLinks() {
        val page = "https://site.example/post?id=42"
        val text = SpanSegment.TextSpan("原文", link = page)
        val real = ArticleBlock.ImageBlock("https://site.example/post?id=43")
        val quote = ArticleBlock.QuoteBlock(
            spans = listOf(text, SpanSegment.InlineImageSpan("$page#tracking")),
            children = listOf(real, ArticleBlock.ImageBlock(page)),
        )
        val sanitized = ArticleContentNormalizer.resolveBlockMediaUrls(
            listOf(ArticleBlock.ImageBlock(page), quote), page,
        )
        assertEquals(listOf(ArticleBlock.QuoteBlock(listOf(text), children = listOf(real))), sanitized)
    }

    @Test
    fun lazy_data_original_preferred_over_placeholder_src() {
        val html = """
            <div class="post-content">
              <img src="https://cdn.example.com/placeholder.svg"
                   data-original="https://cdn.example.com/uploads/hero-1200.jpg"/>
            </div>
        """.trimIndent()
        val link = "https://example.com/post"
        val parsed = ArticleContentParser.parseWithMediaHints(html, link)
        val image = parsed.blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://cdn.example.com/uploads/hero-1200.jpg", image.url)
    }

    @Test
    fun heic_parent_chain_records_fetch_url_in_hints() {
        val html = """
            <figure>
              <a href="https://cdn.example.com/album/shot.heic">
                <img src="https://cdn.example.com/album/shot-640.jpg"/>
              </a>
            </figure>
        """.trimIndent()
        val link = "https://example.com/live"
        val parsed = ArticleContentParser.parseWithMediaHints(html, link)
        val image = parsed.blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        val hint = parsed.mediaHints[image.url]
        assertNotNull(hint)
        assertEquals("https://cdn.example.com/album/shot.heic", hint?.fetchUrl)
        assertTrue(hint?.heicHint == true)
    }

    @Test
    fun paired_heic_and_mov_stored_in_sidecar_builder() {
        val html = """
            <figure>
              <img src="https://cdn.example.com/live/still.heic"/>
              <a href="https://cdn.example.com/live/still.mov">Download</a>
            </figure>
        """.trimIndent()
        val link = "https://example.com/pair"
        val parsed = ArticleContentParser.parseWithMediaHints(html, link)
        val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(parsed.blocks, link)
        val sidecar = ArticleMediaSidecarBuilder.merge(link, resolved, parsed.mediaHints)
        val image = resolved.filterIsInstance<ArticleBlock.ImageBlock>().single()
        val entry = sidecar[image.url]
        assertNotNull(entry)
        assertEquals("https://cdn.example.com/live/still.mov", entry?.pairedVideoUrl)
        assertTrue(entry?.heicHint == true)
    }

    @Test
    fun densityDescriptorsRankByMultiplierAndSrcsetBeatsSmallerSrc() {
        val html = """
            <img srcset="https://cdn.example.com/b-very-long-file-name-1x.jpg 1x, https://cdn.example.com/b@2x.jpg 2x">
            <img src="https://cdn.example.com/c-small.jpg" srcset="https://cdn.example.com/c-640.jpg 640w, https://cdn.example.com/c-1600.jpg 1600w">
            <img src="https://cdn.example.com/d.jpg" srcset="https://cdn.example.com/d@2x.jpg 2x">
            <img src="https://cdn.example.com/e-1600x900.jpg" srcset="https://cdn.example.com/e-small.jpg 800w">
        """.trimIndent()
        val images = ArticleContentParser.parse(html, "https://example.com/").filterIsInstance<ArticleBlock.ImageBlock>()
        assertEquals(
            listOf(
                "https://cdn.example.com/b@2x.jpg",
                "https://cdn.example.com/c-1600.jpg",
                "https://cdn.example.com/d@2x.jpg",
                "https://cdn.example.com/e-1600x900.jpg",
            ),
            images.map { it.url },
        )
    }

    @Test
    fun picture_prefers_largest_srcset_candidate() {
        val html = """
            <picture>
              <source srcset="https://cdn.example.com/a-640.jpg 640w, https://cdn.example.com/a-1600.jpg 1600w"/>
              <img src="https://cdn.example.com/placeholder.svg"/>
            </picture>
        """.trimIndent()
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val image = blocks.filterIsInstance<ArticleBlock.ImageBlock>().single()
        assertEquals("https://cdn.example.com/a-1600.jpg", image.url)
    }
}
