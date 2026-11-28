package com.xmankevin.lightspot.ui.unified.hdr

import android.view.SurfaceControl

/**
 * 光晕 SurfaceView 对「这一层」SurfaceControl 开 / 关 HDR headroom 的最小契约。
 * ui/unified 不得 import `data.*`，因此 per-layer HDR 的真实实现
 * （`data/display/HdrLayerController`）由 business / shell 层适配后经构造参数注入 [HdrGlowGLSurfaceView]。
 */
interface HdrGlowLayerHdr {
    /** 对 [surfaceControl] 启用 HDR headroom（SDR 白相对 HDR 白倍数）；null / 不支持时无操作。 */
    fun applyHdr(surfaceControl: SurfaceControl?, headroom: Float)

    /** 把 [surfaceControl] 的 headroom 降回 1（SDR）。 */
    fun release(surfaceControl: SurfaceControl?)
}
