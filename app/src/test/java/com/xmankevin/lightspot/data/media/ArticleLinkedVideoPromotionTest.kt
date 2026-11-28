package com.xmankevin.lightspot.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleLinkedVideoPromotionTest {

    @Test
    fun known_youtube_wrap_is_video_even_with_poster() {
        val d = ArticleLinkedVideoPromotion.decide(
            href = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            posterUrl = "https://cdn.example.com/thumb.jpg",
            hintText = "",
        )
        assertEquals(ArticleLinkedVideoPromotion.Decision.Video, d)
    }

    @Test
    fun leftover_stub_src_plus_player_token_is_still_video() {
        val d = ArticleLinkedVideoPromotion.decide(
            href = "https://social.example.com/user/status/abc",
            posterUrl = "https://img.example.com/images/v2/t.png",
            hintText = "cms_super_player",
        )
        assertEquals(ArticleLinkedVideoPromotion.Decision.Video, d)
    }

    @Test
    fun unusable_poster_plus_player_token_is_video() {
        val d = ArticleLinkedVideoPromotion.decide(
            href = "https://social.example.com/user/status/abc",
            posterUrl = "undefined",
            hintText = "cms_super_player",
        )
        assertEquals(ArticleLinkedVideoPromotion.Decision.Video, d)
        assertTrue(ArticleLinkedVideoPromotion.hasPlayerOrVideoHint("cms_super_player"))
    }

    @Test
    fun social_status_without_player_hint_stays_image_when_poster_ok() {
        val d = ArticleLinkedVideoPromotion.decide(
            href = "https://social.example.com/4073292684/RgPj1jnKv",
            posterUrl = "https://cdn.example.com/shot.jpg",
            hintText = "",
        )
        assertEquals(ArticleLinkedVideoPromotion.Decision.Image, d)
        assertFalse(ArticleLinkedVideoPromotion.isKnownVideoPage("https://social.example.com/4073292684/RgPj1jnKv"))
    }

    @Test
    fun unusable_poster_without_signal_is_skip() {
        val d = ArticleLinkedVideoPromotion.decide(
            href = "https://social.example.com/4073292684/RgPj1jnKv",
            posterUrl = "undefined",
            hintText = "",
        )
        assertEquals(ArticleLinkedVideoPromotion.Decision.Skip, d)
    }

    @Test
    fun blank_href_and_dead_poster_is_skip() {
        val d = ArticleLinkedVideoPromotion.decide(
            href = "",
            posterUrl = "null",
            hintText = "",
        )
        assertEquals(ArticleLinkedVideoPromotion.Decision.Skip, d)
    }

    @Test
    fun weibo_video_page_is_known_status_is_not() {
        assertTrue(ArticleLinkedVideoPromotion.isKnownVideoPage("https://weibo.com/tv/show/1034:1"))
        assertFalse(ArticleLinkedVideoPromotion.isKnownVideoPage("https://weibo.com/4073292684/RgPj1jnKv"))
    }
}
