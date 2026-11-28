package com.xmankevin.lightspot.ui.business

import android.view.SurfaceControl
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.data.display.HdrLayerController
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowLayerHdr

/**
 * 把 data 层 [HdrLayerController] 适配成 ui/unified 的 [HdrGlowLayerHdr]，
 * 供 [com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayRoot] 注入光晕 SurfaceView。
 */
class HdrLayerControllerGlowLayerHdr(
    private val controller: HdrLayerController = HdrLayerController(),
) : HdrGlowLayerHdr {
    override fun applyHdr(surfaceControl: SurfaceControl?, headroom: Float) =
        controller.applyHdr(surfaceControl, headroom)

    override fun release(surfaceControl: SurfaceControl?) = controller.release(surfaceControl)
}

/** Activity / 面板壳挂 [com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayRoot] 时用。 */
@Composable
fun rememberHdrGlowLayerHdr(): HdrGlowLayerHdr = remember { HdrLayerControllerGlowLayerHdr() }
