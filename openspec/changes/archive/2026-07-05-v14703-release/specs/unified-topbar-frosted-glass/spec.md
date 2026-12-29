## ADDED Requirements

### Requirement: 顶栏滚动驱动底板显隐

`UnifiedTopBar` frosted 背板 SHALL 由内容滚动驱动显隐：内容上划超 16dp 后底板柔和淡入，下划回顶部底板柔和淡出。底板 alpha SHALL 经 `animateFloatAsState`（280ms `FastOutSlowInEasing`）0→1 过渡。`LocalFrostedBackplateAlpha` SHALL 重新激活为动画值（不再 deprecated 恒 1f）。滚动判定 SHALL 带滞回 hysteresis 防抖。

#### Scenario: 内容上划 16dp 后底板淡入

- **WHEN** 用户在页面内容上划超过 16dp
- **THEN** 顶栏底板 280ms 柔和淡入至完全显示

#### Scenario: 内容下划回顶部底板淡出

- **WHEN** 用户下划回内容顶部
- **THEN** 顶栏底板 280ms 柔和淡出至透明

### Requirement: 横屏双栏各自滚动驱动各自底板

横屏双栏（左列表+右文章）下顶栏底板显隐 SHALL 各自栏独立处理：左列表滚动超 16dp 触发左列表区域顶栏底板显隐，右文章滚动超 16dp 触发右文章区域顶栏底板显隐，非整条顶栏联动。

#### Scenario: 横屏左列表滚动触发左栏底板

- **WHEN** 用户横屏下滚动左列表超过 16dp，右文章未滚动
- **THEN** 仅左列表区域顶栏底板淡入，右文章区域顶栏底板不变

### Requirement: 顶栏全盘收归 UnifiedTopBar

应用内所有页面顶栏 SHALL 走 `UnifiedTopBar` 或其封装（`HomeSearchFilterChrome`/`ArticleChrome`/`SettingsSubpageScaffold` 等），禁止单独分支维护的自写顶栏。系统 SHALL 清理无引用死代码 `FrostedLShapeChrome` 与 `UnifiedNavigationRail`。

#### Scenario: 无分支顶栏组件

- **WHEN** 审计应用内所有顶栏用法
- **THEN** 所有顶栏均经 `UnifiedTopBar` 体系，无 `TopAppBar`/`CenterAlignedTopAppBar` 或自写 Row 顶栏
