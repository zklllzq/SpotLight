# home-search-exit-motion Specification

## Purpose
TBD - created by archiving change v15001-design-refresh. Update Purpose after archive.

## Requirements

### Requirement: 退出搜索时列表跟着顶栏高度走

资讯页退出搜索时，摘要卡、其下分页符和列表 MUST 随顶栏实测高度移动。系统 MUST NOT 用筛选行完全展开后的估算高度抢先把列表顶距拉满。进入搜索时列表 MUST 仍随顶栏收起而移动。

#### Scenario: 退出搜索

- **WHEN** 用户退出资讯页搜索模式，筛选行正在展开
- **THEN** 摘要卡、分页符和列表 MUST 随顶栏当前高度下移
- **AND** MUST NOT 在筛选行尚未展开完时先跳到最终位置

### Requirement: 资讯顶栏默认是大标题和搜索圆钮

资讯顶栏在未搜索时 MUST 左侧显示「聚光」大标题，右侧显示一枚搜索圆钮。用户点搜索圆钮时，MUST 过渡到现有的搜索输入框，输入框 MUST 获得焦点并拉起输入法，大标题 MUST 淡出。取消焦点后，输入框 MUST 过渡回搜索圆钮，大标题 MUST 淡入。「选择标签」MUST NOT 出现在默认顶栏，MUST 只在点开搜索之后出现。过渡 MUST NOT 改芯片边距。退出搜索时列表 MUST 仍随顶栏实测高度移动。

#### Scenario: 默认顶栏

- **WHEN** 用户打开资讯且不在搜索模式
- **THEN** 顶栏左侧 MUST 是「聚光」大标题
- **AND** 顶栏右侧 MUST 是搜索圆钮
- **AND** 「选择标签」MUST NOT 出现

#### Scenario: 点开搜索

- **WHEN** 用户点搜索圆钮
- **THEN** 搜索输入框 MUST 出现并获得焦点
- **AND** 大标题 MUST 淡出
- **AND** 「选择标签」MAY 在搜索展开后出现

#### Scenario: 取消焦点

- **WHEN** 搜索输入框失去焦点
- **THEN** 顶栏 MUST 回到大标题加搜索圆钮
- **AND** 「选择标签」MUST NOT 留在默认顶栏
