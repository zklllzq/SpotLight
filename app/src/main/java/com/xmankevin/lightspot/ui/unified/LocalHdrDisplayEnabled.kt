package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.compositionLocalOf

/**
 * HDR 显示总开关（`hdr_display_enabled`，默认 `true`）。
 *
 * - `true`（默认）→ HDR 图片/视频/按压光晕按 HDR 显示（设备 capable 前提下）
 * - `false` → 一切 HDR 回落 SDR 渲染，降低功耗与发热
 *
 * 在应用根 Composable 树顶层注入（[com.xmankevin.lightspot.MainActivity]）；所有 HDR 路径调用前先查
 * [LocalHdrDisplayEnabled.current]，关闭走 SDR 分支；子树禁止覆盖 provides。
 *
 * 与 [com.xmankevin.lightspot.data.display.HdrCapabilitiesRepository]（设备能力）
 * 两层独立门控，任一为否即 SDR。
 *
 * unified 层纯视觉，禁止 `data.*` import；值由 Screen 层从
 * [com.xmankevin.lightspot.data.prefs.HdrDisplaySettingsDataStore] collect 后注入。
 */
val LocalHdrDisplayEnabled = compositionLocalOf<Boolean> { true }

/**
 * HDR 渲染门控（D2 两层独立门控的纯函数化决策点）。
 *
 * 任一为否即 SDR：
 * - [hdrDisplayEnabled]：用户 HDR 显示总开关（[LocalHdrDisplayEnabled.current]）
 * - [isHdrCapable]：设备 HDR 能力（[com.xmankevin.lightspot.data.display.HdrCapabilitiesRepository]）
 *
 * 各 HDR 路径（光晕 overlay / HDR 图片 SurfaceView / HDR 视频 SurfaceView）调用前
 * 先查本函数；返回 `false` 走 SDR 分支。Phase 2-5 各路径落地时统一调用。
 */
internal fun shouldRenderHdr(hdrDisplayEnabled: Boolean, isHdrCapable: Boolean): Boolean =
    hdrDisplayEnabled && isHdrCapable
