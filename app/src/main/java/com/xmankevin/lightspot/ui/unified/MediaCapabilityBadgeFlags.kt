package com.xmankevin.lightspot.ui.unified

/**
 * 媒体能力角标策略。
 *
 * [willRenderHdr] 必须与真实渲染路径一致：门控已开且解码后确认 gainmap，
 * 禁止用 URL 扩展名或 `isHdrSource(null, url)` 猜测（Ultra HDR JPEG 几乎都是 `.jpg`）。
 */
data class MediaCapabilityBadgeFlags(
    val showHdr: Boolean,
    val showLive: Boolean,
) {
    companion object {
        fun resolve(
            isVideoComponent: Boolean,
            willRenderHdr: Boolean,
            isLivePhoto: Boolean,
        ): MediaCapabilityBadgeFlags {
            if (isVideoComponent) {
                return MediaCapabilityBadgeFlags(showHdr = false, showLive = false)
            }
            return MediaCapabilityBadgeFlags(
                showHdr = willRenderHdr,
                showLive = isLivePhoto,
            )
        }

        /** 与渲染同一条件：门控开且解码后确认 gainmap。 */
        fun willRenderHdrStill(hdrGateOpen: Boolean, decodedHasGainmap: Boolean): Boolean =
            hdrGateOpen && decodedHasGainmap
    }
}
