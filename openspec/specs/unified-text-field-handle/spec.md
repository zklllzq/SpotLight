# unified-text-field-handle Specification

## Purpose
TBD - created by archiving change v14810-system-fixes. Update Purpose after archive.

## Requirements

### Requirement: 输入栏把手拖动触感与实心圆环

统一输入栏（`UnifiedTextFieldInput` 内核）的层内圆环把手在拖动移动光标/选区时 SHALL 在跨过字符边界时给出与系统文本选择器同源的线性马达弱振动反馈（逐像素移动不触发）；圆环 SHALL 为两层实心圆——中心按应用亮/暗主题自适应填充，外层为主题色（蓝色）环。

#### Scenario: 拖动跨字符给弱振动

- **WHEN** 用户拖动圆环把手使光标或选区端点跨过字符边界
- **THEN** 每越过一个字符给出一次系统文本选择器同源的弱振动；同一字符内逐像素移动不振动

#### Scenario: 两层实心圆亮暗自适应

- **WHEN** 输入框聚焦显示圆环把手
- **THEN** 圆环呈现为中心主题表面色实心填充 + 外层主题色环的两层实心圆，亮色与暗色主题下中心填充各自正确

### Requirement: 聚焦时描主题色边

输入框获得焦点时 MUST 用主题色描边。光标把手的拖动、跨字符振动和实心圆环 MUST 保持不变。未点名的报错、只读和深浅色 MUST 沿用该输入框现在的行为。

#### Scenario: 获得焦点

- **WHEN** 输入框获得焦点
- **THEN** 边框 MUST 显示主题色
- **AND** 拖动光标把手的振动 MUST 与改动前相同

### Requirement: 弹窗内容区不截断光标耳朵

统一弹窗里的统一输入框获得焦点后，光标定位耳朵（实心圆环）MUST 完整可见，MUST NOT 被弹窗内容区底边边界截断。系统 MUST NOT 为避免截断而改变弹窗宽度、高度或内容区尺寸。系统 MUST NOT 把内容渐隐改回直接裁切正文。滚动正文 MUST NOT 画出内容框。

#### Scenario: 弹窗内输入框聚焦

- **WHEN** 用户在统一弹窗里让统一输入框获得焦点，且光标耳朵靠近内容区底边
- **THEN** 实心圆环 MUST 完整显示
- **AND** 弹窗宽高和内容区尺寸 MUST 与改动前相同
