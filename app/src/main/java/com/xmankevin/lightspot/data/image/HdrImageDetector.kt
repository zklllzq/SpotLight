package com.xmankevin.lightspot.data.image

import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * HDR 图片检测器（D7）。
 *
 * 判定图片源是否为 HDR（需走 [HdrImageSurfaceView] 局部 HDR 路径）：
 * - API 34+：[Bitmap.hasGainmap]（Ultra HDR JPEG / gainmap HEIC/AVIF）
 * - HDR colorSpace（ExtendedSrgb/DisplayP3 等 peak > 1，API 26+）
 * - URL 扩展名 heic/avif/jpeg_r（best-effort，URL 无法判 gainmap）
 *
 * 与 [com.xmankevin.lightspot.data.display.HdrCapabilitiesRepository]（设备能力）、
 * [com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore]（用户开关）三层独立门控，
 * 任一为否即 SDR（见 [com.xmankevin.lightspot.ui.unified.shouldRenderHdr]）。
 */
object HdrImageDetector {

    fun hasGainmap(bitmap: Bitmap?): Boolean {
        if (bitmap == null) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            bitmap.hasGainmap()
        } else {
            false
        }
    }

    fun isHdrColorSpace(bitmap: Bitmap?): Boolean {
        if (bitmap == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return isHdrColorSpaceApi33(bitmap)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun isHdrColorSpaceApi33(bitmap: Bitmap): Boolean {
        val cs = bitmap.colorSpace ?: return false
        return cs.dataSpace != android.hardware.DataSpace.DATASPACE_SRGB
    }

    fun isLikelyHdrByExtension(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val path = url.substringBefore('?').substringBefore('#').substringAfterLast('/').lowercase()
        return path.endsWith(".heic") || path.endsWith(".avif") || path.endsWith(".jpeg_r")
    }

    fun isHdrSource(bitmap: Bitmap?, url: String? = null): Boolean {
        return hasGainmap(bitmap) || isHdrColorSpace(bitmap) || isLikelyHdrByExtension(url)
    }
}
