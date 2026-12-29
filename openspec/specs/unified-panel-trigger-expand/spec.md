# unified-panel-trigger-expand Specification

## Purpose
面板仍从底部升起。窗口、所有者和拖拽时的玻璃不变。真机验收后，从触发点化开已撤回。

## Requirements

### Requirement: 面板从底部升起

面板打开 MUST 从底部升起，时长 380ms。收起 MUST 使用同一时长。手机上面板 MUST 仍贴底并占满可用宽度。平板上面板宽 MUST 不超过 440。把手下拉后松手关闭的现有门槛 MUST 保持不变。拖拽全程 MUST 保持液态玻璃。面板 MUST 仍是独立窗口，所有者 MUST NOT 改变。系统 MUST NOT 为这次拉起新增嵌套采样，也 MUST NOT 从触发点缩放玻璃。

#### Scenario: 从按钮打开

- **WHEN** 用户从某个按钮打开面板
- **THEN** 面板 MUST 从底部升起
- **AND** 拖拽过程中玻璃 MUST 保持可见

#### Scenario: 平板宽度

- **WHEN** 窗口宽度至少为 600dp
- **THEN** 面板宽度 MUST NOT 超过 440dp
