## ADDED Requirements

### Requirement: Interactive AI search embedding load is not gated

用户主动发起的 AI 搜索在加载向量模型时，系统 MUST NOT 因冷启动或推理后安静窗、界面保护窗、或「前台已有端侧工作」（含本搜索自己）而拒绝加载。已加载则 MUST 直接成功。后台预热与预计算加载 MUST 仍遵守原安静窗与保护窗。

#### Scenario: User search during quiet window

- **WHEN** 用户点 AI 搜索且当时处于冷启动或推理后安静窗
- **THEN** 系统 MUST 仍尝试加载向量模型
- **AND** MUST NOT 仅因安静窗返回未加载

#### Scenario: Search does not block itself

- **WHEN** AI 搜索已把后台任务标为暂停或自己算作前台端侧工作
- **THEN** 本次搜索的向量加载 MUST NOT 因此失败

#### Scenario: Pre-vectorization still gated

- **WHEN** 预计算或驻留预热要加载向量模型且保护窗或安静窗生效
- **THEN** 系统 MUST 仍推迟或让路
- **AND** MUST NOT 套用主动搜索豁免
