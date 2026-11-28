package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.PodcastEntry

/**
 * 判定各 Tab 在横屏双栏下是否已有「非空子页」，用于旋转到竖屏时自动打开全屏 overlay。
 */
object TabChildContentDetector {

    fun homeHasChild(selectedArticle: FeedItem?): Boolean = selectedArticle != null

    fun podcastHasChild(
        expandedPodcastEntry: PodcastEntry?,
        podcastChildStack: ChildPaneStackState,
    ): Boolean = expandedPodcastEntry != null || podcastChildStack.overlayRouteOrNull() != null

    fun settingsHasChild(
        openSubPage: String?,
        settingsChildStack: ChildPaneStackState,
    ): Boolean = openSubPage != null || settingsChildStack.overlayRouteOrNull() != null
}
