## ADDED Requirements

### Requirement: 弹窗内容区不截断光标耳朵

统一弹窗里的统一输入框获得焦点后，光标定位耳朵（实心圆环）MUST 完整可见，MUST NOT 被弹窗内容区底边边界截断。系统 MUST NOT 为避免截断而改变弹窗宽度、高度或内容区尺寸。系统 MUST NOT 把内容渐隐改回直接裁切正文。滚动正文 MUST NOT 画出内容框。

#### Scenario: 弹窗内输入框聚焦

- **WHEN** 用户在统一弹窗里让统一输入框获得焦点，且光标耳朵靠近内容区底边
- **THEN** 实心圆环 MUST 完整显示
- **AND** 弹窗宽高和内容区尺寸 MUST 与改动前相同
