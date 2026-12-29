## ADDED Requirements

### Requirement: 统一弹窗分支收敛

应用内所有用作「弹窗」的浮层 SHALL 走 `UnifiedDialog` 家族（`UnifiedDialog`/`UnifiedConfirmDialog`/`UnifiedDeleteConfirmDialog`/`UnifiedImportExportProgressDialog`/`UnifiedProgressDialog`），禁止单独分支维护的弹窗组件。规范允许的全屏媒体 `Dialog` 例外须文档化。

#### Scenario: 无分支弹窗组件

- **WHEN** 审计应用内所有 AlertDialog/Dialog/弹窗用法
- **THEN** 所有弹窗均经 `UnifiedDialog` 家族，无单独分支维护的自定义弹窗

### Requirement: 统一弹窗背后遮罩纯暗色

`UnifiedDialog` 背后遮罩 SHALL 仅暗色 alpha（`UnifiedOverlayBackdropScrimAlpha`），不得施加窗口 `FLAG_BLUR_BEHIND` 模糊效果。系统 SHALL 移除 `applyDialogWindowEffects` 中的 `FLAG_BLUR_BEHIND` 设置。

#### Scenario: 弹窗拉起背后仅暗色遮罩

- **WHEN** 用户拉起统一弹窗
- **THEN** 弹窗背后内容仅被暗色遮罩覆盖，无窗口模糊效果

### Requirement: 统一弹窗背板毛玻璃生效

`UnifiedDialog` 背板 SHALL 生效毛玻璃模糊效果（Haze 作用在背板，解决独立 VRI 内卡死）。背板毛玻璃的 blur 半径与 tint SHALL 统一引用 `FrostedChrome` token（与 `UnifiedPanel` 一致）。禁止引入自研 AGSL（mem-040）。

#### Scenario: 弹窗背板毛玻璃可见且不卡死

- **WHEN** 用户拉起统一弹窗
- **THEN** 弹窗背板呈现毛玻璃模糊效果，且弹窗交互不卡顿

### Requirement: 统一弹窗背板色透明度模糊统一 token

`UnifiedDialog` 背板 SHALL 引用 `UnifiedPanelDialogBackdropScrimAlpha` 与 `UnifiedPanelDialogBackdropBlurRadius`（与 `UnifiedPanel` 一致）。

#### Scenario: 弹窗与面板背板视觉一致

- **WHEN** 用户先后拉起统一弹窗与统一面板
- **THEN** 二者背板颜色、透明度、模糊度一致
