# unified-dialog-scroll-fade

## Purpose

Overflow-only vertical edge fade for `UnifiedDialog` scroll content, aligned with `VerticalScrollWithFadeEdge` overlay semantics.
## Requirements
### Requirement: UnifiedDialog overflow-only vertical edge fade

When `UnifiedDialog` scrollable content exceeds its maximum height, the dialog MUST show top and/or bottom 16dp overlay fades using the same overflow-only rules as `VerticalScrollWithFadeEdge`.

#### Scenario: Short dialog content

- **WHEN** dialog title, body, and custom content fit within the scroll area without scrolling
- **THEN** no top or bottom fade overlays MUST be visible

#### Scenario: Long dialog content scrolled

- **WHEN** the user can scroll dialog content vertically
- **THEN** fade overlays MUST appear only at edges where additional content exists off-screen
- **AND** overlays MUST NOT use DstIn content clipping

#### Scenario: Keyboard changes scroll extent

- **WHEN** the software keyboard opens or closes and changes scroll max value
- **THEN** fade visibility MUST update according to the current scroll state without crashing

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

### Requirement: Nested dialog overlay capture stack

UnifiedDialog SHALL support nested overlay capture via a stack. When a second UnifiedDialog opens over a first, the second SHALL capture the first's overlay backdrop as its page backdrop and inject it into `LocalPageContentBackdrop` for the second dialog's subtree. The capture stack SHALL be bounded at depth 2; beyond that, TintOnly fallback with a warning log.

#### Scenario: Second dialog captures first dialog backdrop

- **WHEN** a UnifiedDialog opens while another UnifiedDialog is visible
- **THEN** the second dialog's backdrop SHALL sample the first dialog's overlay backdrop
- **AND** the second dialog's inner chrome SHALL render glass-on-glass over the first dialog

#### Scenario: Depth exceeds 2

- **WHEN** a third nested dialog opens
- **THEN** the third dialog's chrome SHALL fall back to TintOnly
- **AND** a warning SHALL be logged

### Requirement: Progress dialog uses UnifiedDialog shell

`UnifiedProgressDialog` and `UnifiedImportExportProgressDialog` MUST compose `UnifiedDialog(` (not a private `UnifiedDialogHost` plus a custom card). They MUST use the shared dialog card width (padding 24 then widthIn 280–560 then fillMaxWidth). Visible copy MUST go through `DisplayText` or Gateway. Entering alpha MUST use the overlay compositing that keeps the backdrop sample valid. They MUST NOT use platform `Dialog` with `usePlatformDefaultWidth = false` except documented fullscreen media. They MUST NOT go full-bleed. They MUST NOT disable live blur or press transform to hide jank.

#### Scenario: Upgrade progress is a unified dialog

- **WHEN** the covering-install upgrade dialog is shown
- **THEN** the progress UI MUST be built through `UnifiedDialog(`
- **AND** the card width MUST follow the shared 24 / 280–560 / fillMaxWidth order
- **AND** visible strings MUST NOT be bare Material3 `Text` outside display wrappers

#### Scenario: Progress dialog is not full-bleed

- **WHEN** the upgrade progress dialog is measured on a tablet-width window
- **THEN** the card MUST NOT stretch to the full window width

