## ADDED Requirements

### Requirement: AI 能力管理设置页卡片组重构

`AiCapabilitySettingsScreen` 12 张能力卡 SHALL 重构为每能力=一卡片组（5 行连体 `UnifiedCard` First/Middle/Last）：①`UnifiedCardContainer` 标题+副标题+`UnifiedSwitch`（checked = currentChoice != DISABLED）②`UnifiedMenuSettingRow`「运行方式」③「端侧运行后端」④「端侧运行模型」⑤「云侧运行模型」。组间 SHALL 用 `UnifiedSectionLabel`（首组 `isFirstSection=true`）+ `SectionGroupGap` 16dp，替代当前 `Spacer(12.dp)`。

#### Scenario: 每能力呈 5 行连体卡片组

- **WHEN** 用户进入 AI 能力管理设置页
- **THEN** 12 个能力各呈 5 行连体卡片组，组间有组标签与 16dp 间距

### Requirement: AI 能力开关映射 DISABLED 与 last-value

能力开关 `UnifiedSwitch` SHALL 映射 `checked = currentChoice != DISABLED`。`onCheckedChange` 关闭时设 `DISABLED`，开启时恢复**上次关掉前用的运行方式**（last-value，持久化）。系统 SHALL 在 `LlmSettingsViewModel` 新增持久化「上次 choice」字段，`setModelChoice` 写入 last + 当前。能力 disable SHALL 不设 `userStopRequested`（mem-029，能力 disable ≠ 用户列表取消）。

#### Scenario: 关闭开关设 DISABLED

- **WHEN** 用户关闭某能力开关
- **THEN** 该能力 `setModelChoice(DISABLED)`，不设 `userStopRequested`

#### Scenario: 开启开关恢复上次运行方式

- **WHEN** 用户关闭后再打开某能力开关
- **THEN** 系统恢复上次关掉前用的运行方式（last-value），而非默认 choice 或 CLOUD_ONLY

### Requirement: AI 能力菜单走 UnifiedMenuSettingRow 标准管线

能力组内 4 个设置项（运行方式/端侧后端/端侧模型/云侧模型）SHALL 走 `UnifiedMenuSettingRow` 标准管线（`onCardClick` 触发 `toggleModelMenu` + `UnifiedMenu`），禁按 Screen 分叉 overlay/anchor（mem-049）。云侧模型行不可用时（`cloudPickerEnabledForRow=false`）SHALL 整行置灰（alpha 0.45，对齐按钮 disabled）。

#### Scenario: 整卡点击弹 UnifiedMenu

- **WHEN** 用户点击「端侧运行后端」卡片
- **THEN** 弹出 `UnifiedMenu`（经 `UnifiedMenuSettingRow` 标准管线），非按 Screen 分叉的自定义菜单

#### Scenario: 云侧模型行不可用置灰

- **WHEN** 某能力当前运行方式为「始终端侧」，`cloudPickerEnabledForRow=false`
- **THEN** 「云侧运行模型」卡片整行 alpha 0.45 置灰，点击无响应
