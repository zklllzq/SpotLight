package com.xmankevin.lightspot.ui.business

import androidx.compose.runtime.staticCompositionLocalOf
import com.xmankevin.lightspot.data.podcast.PodcastPlaybackCoordinator

/** Activity [com.xmankevin.lightspot.ui.shell.LightSpotShellRoot] 提供；业务卡禁止直读 AppContainer。 */
val LocalPodcastPlayback = staticCompositionLocalOf<PodcastPlaybackCoordinator> {
    error("LocalPodcastPlayback 必须由 Activity 提供")
}
