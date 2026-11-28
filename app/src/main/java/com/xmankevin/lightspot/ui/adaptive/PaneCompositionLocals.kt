package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.runtime.compositionLocalOf

/** 窗格是否处于前台活动（被叠载 / 横屏未选中 TAB 保活时为 false，以便卸 HDR Surface）。 */
val LocalPaneActive = compositionLocalOf { true }

/** 仅提供给被设置子栈 overlay 盖住的 L2；overlay 页自身与横屏左栏必须 provides false。 */
val LocalSettingsChildOverlayActive = compositionLocalOf { false }

/** 设置 L2 系统返回让位给 L3；只由 MainActivity 按 settingsChildOverlayActive 注入。 */
val LocalSettingsL2SystemBackCovered = compositionLocalOf { false }
