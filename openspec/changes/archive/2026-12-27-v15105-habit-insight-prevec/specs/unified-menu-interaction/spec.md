## ADDED Requirements

### Requirement: 组标签右侧单选菜单选中后收起

从统一组标签右侧打开的单选菜单，用户点中一项后 MUST 收起，并把当前档位换成该项。点菜单外部或按返回 MUST 收起且不改当前档位。菜单落点 MUST 走全站统一菜单，MUST NOT 按习惯页另写一套。菜单 MUST 复用现有统一菜单采样，MUST NOT 新挂采样层。

#### Scenario: 单选后收起

- **WHEN** 用户在阅读洞察组标签右侧菜单里点另一个周期
- **THEN** 菜单 MUST 收起
- **AND** 右侧 MUST 显示刚选的周期

#### Scenario: 点外部不改档位

- **WHEN** 菜单展开后用户点外部或按返回
- **THEN** 菜单 MUST 收起
- **AND** 当前周期 MUST 保持不变
