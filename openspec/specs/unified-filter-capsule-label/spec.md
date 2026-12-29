# unified-filter-capsule-label Specification

## Purpose
筛选胶囊选完后交换文字，尺寸和边距保持冻结值。

## Requirements

### Requirement: 筛选胶囊只换文字不改尺寸

筛选胶囊高度 MUST 保持 40，胶囊间距 MUST 保持 8，首尾边距 MUST 保持 16。选中值变化时，文字 MUST 上下交换。交换 MUST NOT 改变这些尺寸和边距。

#### Scenario: 选完一项

- **WHEN** 用户在筛选胶囊里选定一个新值
- **THEN** 胶囊上的文字 MUST 上下交换到新值
- **AND** 高度、间距、首尾边距 MUST 仍是 40、8、16
