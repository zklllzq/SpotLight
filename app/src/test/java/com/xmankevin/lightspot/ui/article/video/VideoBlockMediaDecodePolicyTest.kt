package com.xmankevin.lightspot.ui.article.video

import com.xmankevin.lightspot.data.article.video.shouldFetchArticleVideoCover
import com.xmankevin.lightspot.data.article.video.shouldKeepArticleVideoCoverChrome
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoBlockMediaDecodePolicyTest {

    @Test
    fun firstMeasureDeferHidesChromeUntilFramesElapse() {
        assertFalse(
            shouldKeepArticleVideoCoverChrome(
                frameDeferDone = false,
                mediaDecodeAllowed = true,
                coverChromeAlreadyMounted = false,
            ),
        )
        assertFalse(
            shouldKeepArticleVideoCoverChrome(
                frameDeferDone = false,
                mediaDecodeAllowed = false,
                coverChromeAlreadyMounted = true,
            ),
        )
    }

    @Test
    fun firstMountWithoutCoverUrlWaitsForMediaDecodeAllowed() {
        assertFalse(
            shouldKeepArticleVideoCoverChrome(
                frameDeferDone = true,
                mediaDecodeAllowed = false,
                coverChromeAlreadyMounted = false,
                hasReadyCoverUrl = false,
            ),
        )
        assertTrue(
            shouldKeepArticleVideoCoverChrome(
                frameDeferDone = true,
                mediaDecodeAllowed = true,
                coverChromeAlreadyMounted = false,
                hasReadyCoverUrl = false,
            ),
        )
    }

    @Test
    fun listScrollMustNotUnmountAlreadyShownCover() {
        assertTrue(
            shouldKeepArticleVideoCoverChrome(
                frameDeferDone = true,
                mediaDecodeAllowed = false,
                coverChromeAlreadyMounted = true,
                hasReadyCoverUrl = false,
            ),
        )
    }

    @Test
    fun enteringViewportDuringScrollShowsReadyCoverUrl() {
        assertTrue(
            shouldKeepArticleVideoCoverChrome(
                frameDeferDone = true,
                mediaDecodeAllowed = false,
                coverChromeAlreadyMounted = false,
                hasReadyCoverUrl = true,
            ),
        )
    }

    @Test
    fun coverFetchOnlyWhenDecodeAllowedAfterDefer() {
        assertFalse(
            shouldFetchArticleVideoCover(frameDeferDone = false, mediaDecodeAllowed = true),
        )
        assertFalse(
            shouldFetchArticleVideoCover(frameDeferDone = true, mediaDecodeAllowed = false),
        )
        assertTrue(
            shouldFetchArticleVideoCover(frameDeferDone = true, mediaDecodeAllowed = true),
        )
    }
}
