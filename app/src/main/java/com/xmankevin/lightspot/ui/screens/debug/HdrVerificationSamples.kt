package com.xmankevin.lightspot.ui.screens.debug

/**
 * HDR 验证页样本资源常量（与宿主无关：L2 子页 / 可选 Debug Activity 共用）。
 */
object HdrVerificationSamples {
    const val HDR_IMAGE_URL_01 = "file:///android_asset/hdr_samples/hdr_sample_01.jpg"
    const val HDR_IMAGE_URL_02 = "file:///android_asset/hdr_samples/hdr_sample_02.jpg"
    const val SDR_IMAGE_URL = "file:///android_asset/hdr_samples/sdr_sample.jpg"

    /** HDR10 视频样本（Google ExoPlayer 测试媒体）。 */
    const val HDR_VIDEO_URL =
        "https://storage.googleapis.com/exoplayer-test-media-1/mp4/samsung-s21-hdr-hdr10.mp4"

    /** ChildPane L3 路由编码（压在 more_settings L2 之上，勿当作 openSubPage）。 */
    const val CHILD_ROUTE = "hdr_verification"
}
