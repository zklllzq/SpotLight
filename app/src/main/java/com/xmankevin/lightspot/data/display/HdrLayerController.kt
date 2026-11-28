package com.xmankevin.lightspot.data.display

import android.os.Build
import android.view.SurfaceControl
import androidx.annotation.RequiresApi

/**
 * Per-layer HDR 控制器（D8）。
 *
 * 封装 Android per-layer HDR API，对单个 [Surface]/[SurfaceControl] 启用 HDR headroom，
 * 主窗口保持 SDR，实现局部 HDR（光晕 overlay / HDR 图片 SurfaceView / HDR 视频 SurfaceView）。
 *
 * - API 35+：[SurfaceControl.Transaction.setDesiredHdrHeadroom]
 * - API 34：[SurfaceControl.Transaction.setExtendedRangeBrightness]（headroom 降级）
 * - API < 34：无 per-layer HDR，[isPerLayerHdrSupported] 返回 false，调用方降级 SDR
 *
 * Surface 生命周期绑定（eng 审计 7.4）：[bindToHolder] 在 [SurfaceHolder.Callback.surfaceCreated]
 * 调用 [applyHdr]；[surfaceDestroyed] 调用 [release]。避免 Surface 回收后写 Transaction 崩溃。
 */
class HdrLayerController {

    fun isPerLayerHdrSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /**
     * 对 [surfaceControl] 启用 HDR headroom（[headroom] 为 SDR 白相对 HDR 白倍数）。
     * API 34 用 setExtendedRangeBrightness 降级；API < 34 无操作。
     * [surfaceControl] 由 SurfaceView.getSurfaceControl()（API 34+）获取后传入。
     */
    fun applyHdr(surfaceControl: SurfaceControl?, headroom: Float = 4.0f) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || surfaceControl == null) {
            // ColorOS 常滤 Log.i；用 W 便于真机确认视频 HDR 是否真正 apply
            android.util.Log.w("LightSpot/HdrLayer", "applyHdr SKIP sc=$surfaceControl sdk=${Build.VERSION.SDK_INT}")
            return
        }
        android.util.Log.w("LightSpot/HdrLayer", "applyHdr sc=$surfaceControl headroom=$headroom sdk=${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Api35Plus.setDesiredHdrHeadroom(surfaceControl, headroom)
        } else {
            Api34.setExtendedRangeBrightness(surfaceControl, headroom)
        }
    }

    fun release(surfaceControl: SurfaceControl?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || surfaceControl == null) {
            android.util.Log.i("LightSpot/HdrLayer", "release SKIP sc=$surfaceControl sdk=${Build.VERSION.SDK_INT}")
            return
        }
        android.util.Log.i("LightSpot/HdrLayer", "release sc=$surfaceControl sdk=${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Api35Plus.setDesiredHdrHeadroom(surfaceControl, 1.0f)
        } else {
            Api34.setExtendedRangeBrightness(surfaceControl, 1.0f)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private object Api34 {
        fun setExtendedRangeBrightness(sc: SurfaceControl, headroom: Float) {
            // API 34: setExtendedRangeBrightness(currentBufferRatio, desiredRatio)
            try {
                SurfaceControl.Transaction()
                    .setExtendedRangeBrightness(sc, 1.0f, headroom)
                    .apply()
            } catch (_: Throwable) {
                // OEM 不支持则降级 SDR
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private object Api35Plus {
        fun setDesiredHdrHeadroom(sc: SurfaceControl, headroom: Float) {
            try {
                SurfaceControl.Transaction()
                    .setDesiredHdrHeadroom(sc, headroom)
                    .apply()
            } catch (_: Throwable) {
                // OEM 不支持则降级 SDR
            }
        }
    }
}
