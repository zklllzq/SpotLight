## ADDED Requirements

### Requirement: 聚焦时描主题色边

输入框获得焦点时 MUST 用主题色描边。光标把手的拖动、跨字符振动和实心圆环 MUST 保持不变。未点名的报错、只读和深浅色 MUST 沿用该输入框现在的行为。

#### Scenario: 获得焦点

- **WHEN** 输入框获得焦点
- **THEN** 边框 MUST 显示主题色
- **AND** 拖动光标把手的振动 MUST 与改动前相同
