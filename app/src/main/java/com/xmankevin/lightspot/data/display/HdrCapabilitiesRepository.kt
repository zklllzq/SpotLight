package com.xmankevin.lightspot.data.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.annotation.RequiresApi

/**
 * HDR 能力检测仓库（D8）。
 *
 * 封装 [Display] 的 HDR 能力查询，供 HDR 显示总开关门控、per-layer HDR 控制器、
 * HDR 图片/视频渲染路径复用。API 34+ 用 [Display.Mode.getSupportedHdrTypes]，
 * API 26-33 降级 [Display.getHdrCapabilities]；API < 26 视为不支持。
 *
 * 与 [com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore]（用户开关）两层
 * 独立门控，任一为否即 SDR（见 [com.xmankevin.lightspot.ui.unified.shouldRenderHdr]）。
 *
 * 用 [DisplayManager] 而非 [android.view.WindowManager] 获取 Display，避免 Application
 * Context 访问 WindowManager 触发 StrictMode IncorrectContextUseViolation（HDR glow 路径高频调用）。
 */
class HdrCapabilitiesRepository(private val context: Context) {

    @Volatile private var cached: Boolean? = null

    /**
     * 当前设备屏幕是否支持任意 HDR 类型（DolbyVision/HDR10/HDR10+/HLG 等）。
     *
     * 设备 HDR 能力在运行期不变（除非外接显示器），首次计算后缓存，避免每次 recomposition
     * 都查 [DisplayManager]（[UnifiedInteractiveChrome] 按压路径高频调用）。
     */
    fun isHdrCapable(): Boolean {
        cached?.let { return it }
        val result = computeIsHdrCapable()
        cached = result
        return result
    }

    /** 单测隔离/配置变化时重置缓存。 */
    internal fun resetCache() {
        cached = null
    }

    private fun computeIsHdrCapable(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val displayManager = context.getSystemService(DisplayManager::class.java) ?: return false
        val display = displayManager.displays.firstOrNull() ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Api34Plus.isHdrCapable(display)
        } else {
            @Suppress("DEPRECATION")
            val caps = display.getHdrCapabilities()
            @Suppress("DEPRECATION")
            val types = caps?.supportedHdrTypes
            types != null && types.isNotEmpty()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private object Api34Plus {
        fun isHdrCapable(display: Display): Boolean {
            val types = display.mode.supportedHdrTypes
            return types.isNotEmpty()
        }
    }
}
