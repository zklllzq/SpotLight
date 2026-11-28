package com.xmankevin.lightspot.ui.unified.hdr

import androidx.compose.runtime.Composable

/**
 * 曾尝试把 UltraHdr 挂到 Activity 根级 Overlay 以抗横竖 remount 闪一下；
 * 真机上 mediaOverlay 错位/空窗把内联图盖成全黑，已撤回渲染路径。
 *
 * 保留空 Provider 以免 MainActivity 拆包失败；不再注册 Surface。
 */
@Composable
fun HdrImageSurfaceOverlayProvider(content: @Composable () -> Unit) {
    content()
}
