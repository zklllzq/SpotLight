# design-refresh-guard-baseline Specification

## Purpose
五个检查先于这次外观合入。基线取开始改外观之前的源码。

## Requirements

### Requirement: 五个检查先绿

设计变更登记、视觉字面量、动效单点、手势归属、光效单后端这五个检查 MUST 在合入胶囊按钮、圆形按钮、筛选胶囊、分段切换、标签、勾选、输入框、菜单、面板、提示的外观之前存在并且为绿。计数基线 MUST 取本分支开始修改这些外观之前的源码。这些检查 MUST NOT 借机放宽现有玻璃、形变或边距断言。

#### Scenario: 外观合入前

- **WHEN** 准备合入上述任一外观改动
- **THEN** 五个检查 MUST 已经为绿
- **AND** 基线 MUST 不是外观改完之后的计数
