## ADDED Requirements

### Requirement: 统一输入框底板色与阴影

`UnifiedTextField`/`UnifiedSearchField`/`UnifiedFormField` 容器色 SHALL 对齐 `UnifiedButton` scrim（`frostedChromeBarColor × unifiedButtonScrimAlpha` 0.62/0.45），与嵌入背板（弹窗/顶栏）有区分。系统 SHALL 移除输入框 1dp 阴影（`unifiedTextFieldElevation` = 0），参考统一底部组件阴影规范。

#### Scenario: 输入框在弹窗内与背板区分

- **WHEN** 用户在统一弹窗内查看 `UnifiedFormField`
- **THEN** 输入框底板色与弹窗背板有区分（对齐按钮 scrim），无 1dp 阴影

#### Scenario: 输入框在顶栏内对齐按钮

- **WHEN** 用户在顶栏查看 `CompactToolbarSearchField`
- **THEN** 输入框底板色与顶栏内 `UnifiedButton` 颜色透明度对齐

### Requirement: 统一按钮 disabled 置灰

`UnifiedButton` 系列（`UnifiedCircleButton`/`UnifiedCapsuleButton`/`UnifiedTextActionButton`）disabled 时 SHALL 将 icon 与文字 alpha 置为 0.45（对齐 `ReadDimAlpha`），明示不可点击。系统 SHALL 保持 disabled 态仅改 alpha，禁换 shadow 方案（mem-044）。

#### Scenario: UnifiedCapsuleButton disabled 置灰

- **WHEN** `UnifiedCapsuleButton` 处于 disabled 态
- **THEN** 按钮内 icon 与文字 alpha 0.45 置灰，shadow 方案不变

#### Scenario: UnifiedCircleButton disabled 置灰

- **WHEN** `UnifiedCircleButton` 处于 disabled 态
- **THEN** 按钮整体 alpha 0.45 置灰，icon 随父 alpha 淡化，shadow 方案不变
