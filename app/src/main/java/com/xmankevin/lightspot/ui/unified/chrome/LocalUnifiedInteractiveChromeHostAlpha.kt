package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.runtime.compositionLocalOf

/**
 * UnifiedInteractiveChromePanelHost 宿主可见度 alpha（0..1）的读取函数。
 *
 * 用于让 per-layer HDR 光晕 SurfaceView 跟随宿主的 Compose 淡入/淡出动画
 * （菜单弹出、弹窗进出场），避免 SurfaceView 独立层不参与 Compose alpha 动画
 * 导致「白色矩形残留/分离异步消失」BUG。
 *
 * 宿主动画期间该值逐帧变化，所以下发的是函数而不是数值：只许在图层 / 绘制阶段调用。
 * 在组合里读会让菜单项、弹窗内容逐帧重组（菜单、弹窗进出场掉帧根因）。
 *
 * 默认恒为 `1f`（持续可见宿主）。[UnifiedInteractiveChromePressGlow] 把它乘入光晕 alpha；
 * `0f` 时光晕完全透明，宿主消失时光晕同步消失，无残留。
 */
val LocalUnifiedInteractiveChromeHostAlpha = compositionLocalOf<() -> Float> { FullyVisibleHostAlpha }

internal val FullyVisibleHostAlpha: () -> Float = { 1f }
