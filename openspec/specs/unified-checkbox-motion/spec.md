# unified-checkbox-motion Specification

## Purpose
统一勾选框改为 24×24，对勾弹性出现。页面不得再直接使用系统勾选框。

## Requirements

### Requirement: 对勾弹性出现

统一勾选框 MUST 为 24×24。勾上时对勾 MUST 弹性出现，取消时 MUST 弹性消失。业务页面 MUST 继续只使用统一勾选框。

#### Scenario: 勾上

- **WHEN** 用户把未勾选改成已勾选
- **THEN** 对勾 MUST 弹性出现
- **AND** 控件外框 MUST 保持 24×24
