## ADDED Requirements

### Requirement: 模糊分层重新定义

系统 SHALL 将毛玻璃模糊明确分层：①顶栏/底栏/横屏 Rail（非独立 VRI）背板 Haze 正常工作 ②`UnifiedPanel`/`UnifiedDialog`（独立 VRI）背板 Haze 须解决卡死后生效 ③背后遮罩仅暗色 alpha 无模糊。禁止引入自研 AGSL（mem-040），禁止在子树 provides `LocalLiquidGlassEnabled`（mem-039）。

#### Scenario: 顶栏背板毛玻璃正常

- **WHEN** 用户在页面滚动
- **THEN** 顶栏背板 Haze 毛玻璃正常生效，无卡顿

#### Scenario: 独立 VRI 背板毛玻璃不卡死

- **WHEN** 用户拉起统一面板/弹窗
- **THEN** 背板 Haze 毛玻璃生效且交互不卡顿

### Requirement: 顶栏背板色为页面背景色

`UnifiedTopBar` frosted tint 基色 SHALL 改为 `contentAreaBackground`（#F0F1F2/#000000），保留透明度与 Haze 模糊不变。

#### Scenario: 顶栏背板色与页面背景一致

- **WHEN** 用户查看任意页面顶栏
- **THEN** 顶栏背板颜色与页面背景色一致，毛玻璃模糊仍生效

### Requirement: 横屏侧栏底板主题色蓝

`NavigationRailFrostedStrip` frosted tint 基色 SHALL 改为 `primaryContainer`（#F0F7FF/#141E38），保留 scrim alpha（亮暗色区分）与 Haze blur 20dp 毛玻璃。图标前景对比度 SHALL 复核 `rememberAdaptiveTabItemColors`，必要时调整未选中色。

#### Scenario: 横屏侧栏主题色蓝底板

- **WHEN** 用户横屏查看左侧边栏
- **THEN** 侧栏底板呈蓝调（亮色浅蓝、暗色深蓝），保留毛玻璃模糊与透明度，图标清晰可辨
