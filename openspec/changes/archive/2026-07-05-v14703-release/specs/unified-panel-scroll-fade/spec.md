## ADDED Requirements

### Requirement: 统一面板分支收敛

应用内所有用作「面板」的浮层 SHALL 走 `UnifiedPanel` 体系（`GlobalPanelHost` → `UnifiedPanelWithDialogHost` → `UnifiedPanel`），禁止单独分支维护的面板组件。规范允许的全屏媒体 `Dialog` 例外须文档化并加注释引用规范。

#### Scenario: 无分支面板组件

- **WHEN** 审计应用内所有面板/BottomSheet/Popup 用法
- **THEN** 所有面板均经 `UnifiedPanel` 体系，无单独分支维护的自定义面板

### Requirement: 统一面板背后遮罩纯暗色

`UnifiedPanel` 背后遮罩 SHALL 仅暗色 alpha（`Color.Black.copy(alpha = unifiedPanelScrimAlpha)`），不得施加任何模糊效果。系统 SHALL 移除页内 `unifiedPanelBackgroundBlur`（Compose BlurEffect 8dp）对内容根的模糊，以及窗口 `FLAG_BLUR_BEHIND`（64px）。

#### Scenario: 面板拉起背后仅暗色遮罩

- **WHEN** 用户拉起统一面板
- **THEN** 面板背后内容仅被暗色遮罩覆盖，无模糊效果

### Requirement: 统一面板背板毛玻璃生效

`UnifiedPanel` 背板 SHALL 生效毛玻璃模糊效果（Haze 作用在背板）。系统 SHALL 解决 Haze 在独立 VRI（ModalBottomSheet 独立窗口）内的卡死问题。背板毛玻璃的 blur 半径与 tint SHALL 统一引用 `FrostedChrome` token。禁止引入自研 AGSL（mem-040）。

#### Scenario: 面板背板毛玻璃可见且不卡死

- **WHEN** 用户拉起统一面板
- **THEN** 面板背板呈现毛玻璃模糊效果（背后内容经背板模糊），且面板交互不卡顿

### Requirement: 统一面板背板色透明度模糊统一 token

`FrostedChrome.kt` SHALL 提供统一 token `UnifiedPanelDialogBackdropScrimAlpha`（亮暗色）与 `UnifiedPanelDialogBackdropBlurRadius`，替代分散的 `UnifiedOverlaySurfaceScrimAlphaLight/Dark`、`unifiedOverlayContainerColor`、窗口 64 等多源。`UnifiedPanel` 与 `UnifiedDialog` 背板 SHALL 统一引用该组 token。

#### Scenario: 面板与弹窗背板视觉一致

- **WHEN** 用户先后拉起统一面板与统一弹窗
- **THEN** 二者背板颜色、透明度、模糊度一致

### Requirement: 统一面板内容高度未撑满不拉到 max

`UnifiedPanel` 内容未撑满高度上限时 SHALL 紧贴内容高度，不得拉到 `maxHeightFraction`（0.75）上限。系统 SHALL 设 `UnifiedPanelMinContentHeight`（建议 200dp）防止短内容面板过矮。

#### Scenario: 短内容面板紧贴内容高度

- **WHEN** 面板内容仅 1 项（如 1 个隐藏标签）
- **THEN** 面板高度紧贴内容 + 把手 + 标题，不拉到 75% 屏幕高，且不低于 `UnifiedPanelMinContentHeight`
