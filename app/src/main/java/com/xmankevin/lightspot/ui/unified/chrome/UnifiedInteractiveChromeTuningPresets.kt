package com.xmankevin.lightspot.ui.unified.chrome
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize

/**
 * [UnifiedInteractiveChrome] 各统一视觉组件的默认微调预设（[UnifiedInteractiveChromeTuning] 常量）。
 * Profile / Spec / Host 编排见 [UnifiedInteractiveChrome.kt]；缩放地板常量见 [UnifiedInteractiveChromePhysics.kt]。
 */

/** 与 [UnifiedInteractiveChromePressGlow] 圆钮补偿一致，供 profile 引用。 */
internal const val UnifiedInteractiveChromeCircleGlowEdgeScale = 1.58f

/** 底栏 / 横屏左栏 frosted 底板顶/底缘光默认略弱于按钮。菜单静止缘光改走菜单档 overlay。 */
private const val UnifiedFrostedPanelEdgeLightingStrength = 0.72f

/**
 * 底栏 / 横屏左栏：按压光晕相对默认体积的倍率。只缩小体积，不改跟手几何。
 */
internal const val UnifiedFrostedPanelGlowSpreadScale = 0.68f

/** 菜单面板光晕再略小于底栏/左栏。 */
internal const val UnifiedMenuPanelGlowSpreadScale = 0.60f

/** [UnifiedMenu] 面板 frosted 底板。静止描边/缘光走菜单档 [UnifiedOverlayChromeOverlays]，此处只保留按压光晕与形变。 */
val UnifiedMenuPanelChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = 1.02f,
    pressedScaleMax = 1.06f,
    edgeLighting = false,
    pressGlow = true,
    glowSpreadScale = UnifiedMenuPanelGlowSpreadScale,
)

/** [UnifiedTag] Large：按压缩放与按钮同源 [UnifiedInteractiveChromePressedScaleMin/Max]。 */
val UnifiedSelectableTagLargeChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax = UnifiedInteractiveChromePressedScaleMax,
)

/** [UnifiedTag] Normal：与 Large / 按钮同一套缩放地板。 */
val UnifiedSelectableTagNormalChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax = UnifiedInteractiveChromePressedScaleMax,
)

/** [UnifiedTag] 渐变卡 frosted 未选标签：加强缘光与光晕；缩放仍与按钮同源。 */
val UnifiedTagGradientCardChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax = UnifiedInteractiveChromePressedScaleMax,
    edgeLighting = true,
    pressGlow = true,
)

/** [UnifiedTip] 可点击提示条：与按钮/标签同源缩放地板 + 缘光/按压光晕。 */
val UnifiedTipChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax = UnifiedInteractiveChromePressedScaleMax,
    edgeLighting = true,
    pressGlow = true,
)

/**
 * 迷你播放器圆。光晕比普通圆钮收一圈，形变幅度仍和按钮一样。
 * 不改全局圆钮光晕，也不改底岛光晕。
 */
val UnifiedMiniPlayerBeadChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax = UnifiedInteractiveChromePressedScaleMax,
    edgeLighting = true,
    pressGlow = true,
    glowSpreadScale = 0.68f,
)

/** [UnifiedBottomToolbar] frosted 胶囊底板。 */
val UnifiedBottomToolbarPanelChromeTuning = UnifiedInteractiveChromeTuning(
    edgeLighting = true,
    edgeLightingStrength = UnifiedFrostedPanelEdgeLightingStrength,
    pressedScaleMin = 1.02f,
    pressedScaleMax = 1.06f,
    glowSpreadScale = UnifiedFrostedPanelGlowSpreadScale,
)

/**
 * 底栏选中岛：形变/光晕挂岛，不挂外条。
 * 光晕必须走统一 [UnifiedInteractiveChromePressGlow]（HDR 开时窗口 overlay）。
 * [confineGlowToHostShape] 为 true 会退出唯一的 HDR 窗口光晕。分割线把手不得打开。
 */
val UnifiedBottomCapsuleIslandChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = UnifiedInteractiveChromePressedScaleMin,
    pressedScaleMax = UnifiedInteractiveChromePressedScaleMax,
    edgeLighting = false,
    pressGlow = true,
    confineGlowToHostShape = false,
)

/**
 * HDR 验证页按压区：走统一 [UnifiedInteractiveChromeHost] + [UnifiedInteractiveChromePressGlow]，
 * 禁形变（卡片内不再二次缩放）；禁止 Screen 直调全局 HDR overlay（须经 [UnifiedInteractiveChromePressGlow]）。
 */
val HdrVerificationPressGlowChromeTuning = UnifiedInteractiveChromeTuning(
    pressGlow = true,
    edgeLighting = false,
    suppressPressTransform = true,
    pressedScaleMin = 1f,
    pressedScaleMax = 1f,
)

/**
 * [UnifiedTextField] / [UnifiedSearchField] / [UnifiedFormField] 容器按压 chrome。
 * 字与胶囊同一层 OuterTransform，点击/按压/拖拽一起缩放、位移、拉伸。
 */
val UnifiedFormFieldChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = 1.02f,
    pressedScaleMax = 1.05f,
    edgeLighting = true,
    pressGlow = true,
)

/** 横屏父子级 [ResizablePaneDividerOverlay] 拖动手柄 chrome。 */
val UnifiedPaneDividerHandleChromeTuning = UnifiedInteractiveChromeTuning(
    pressedScaleMin = 1.03f,
    pressedScaleMax = 1.08f,
    edgeLighting = true,
    pressGlow = true,
)

/** 按 [UnifiedTag] 尺寸与 frosted 场景解析默认微调。 */
fun unifiedTagInteractiveChromeTuning(
    size: UnifiedTagSize,
    gradientCardFrosted: Boolean,
): UnifiedInteractiveChromeTuning = when {
    gradientCardFrosted -> UnifiedTagGradientCardChromeTuning
    size == UnifiedTagSize.Large -> UnifiedSelectableTagLargeChromeTuning
    else -> UnifiedSelectableTagNormalChromeTuning
}
