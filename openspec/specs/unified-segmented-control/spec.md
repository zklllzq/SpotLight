# unified-segmented-control Specification

## Purpose
新增分段切换。外观参照现有液态玻璃，但不改开关和底栏岛。

## Requirements

### Requirement: 分段切换独立于开关和底栏

系统 MUST 提供统一分段控件。高度 MUST 为 40，内边距 MUST 为 4。选中高亮 MUST 弹性滑到当前项。该高亮 MUST NOT 是开关拇指。控件的玻璃 MUST 复用现有采样会话。系统 MUST NOT 新增可与开关轨道或底栏岛合并的采样点。开关实现和底栏岛的采样、拖动、吸附 MUST 保持不变。

#### Scenario: 切换选项

- **WHEN** 用户点到另一项
- **THEN** 高亮块 MUST 弹性滑到该项
- **AND** 开关和底栏岛的外观与拖动 MUST 与改动前相同

#### Scenario: 不并进既有采样点

- **WHEN** 检查分段控件的采样实现
- **THEN** MUST NOT 把分段的采样并进开关轨道或底栏岛的采样点
