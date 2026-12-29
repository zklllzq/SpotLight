## ADDED Requirements

### Requirement: Dual running cards stay unique

推理任务列表 MUST 允许同时展示一张正在生成的卡片和一张正在进行的 AI 搜索卡片。系统 MUST 在状态层入队与列表结构两层去掉重复 taskId。刷新 AI 搜索 MUST NOT 再插入一张相同 key 的进行中卡片。

#### Scenario: Two running cards

- **WHEN** 端侧摘要正在生成且用户开始端侧 AI 搜索
- **THEN** 进行中分组 MUST 同时出现两张卡片
- **AND** 两张卡片的列表 key MUST 不同
- **AND** 列表 MUST NOT 因重复 key 崩溃

#### Scenario: Refresh does not duplicate

- **WHEN** 用户在同一次 AI 搜索仍在进行时点刷新
- **THEN** 进行中分组 MUST 仍只有一张该搜索卡片
- **AND** 历史预览与运行态竞态 MUST 仍被去重守卫挡住
