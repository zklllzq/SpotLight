# unified-tip-motion Specification

## Purpose
提示出现时带弹性。提示的文案、按钮和收起规则不变。

## Requirements

### Requirement: 提示弹性冒出

提示变为可见时 MUST 弹性冒出。提示上的操作和文案规则 MUST NOT 因这次动画改变。

#### Scenario: 提示出现

- **WHEN** 一条提示从不可见变为可见
- **THEN** 它 MUST 弹性冒出
- **AND** 原有的操作按钮 MUST 仍可点
