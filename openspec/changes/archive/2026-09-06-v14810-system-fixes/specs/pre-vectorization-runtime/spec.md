## ADDED Requirements

### Requirement: 预向量化 LiveUpdate 文案去重

预向量化（含增强预向量化）的 LiveUpdate 卡片标题与副标题 SHALL NOT 重复显示「预向量化」；标题固定为能力名，副标题只展示阶段与进度；全部 AI 能力的 LiveUpdate 文案 SHALL 逐项核查满足同一契约。

#### Scenario: 预向量化卡片标题副标题不同

- **WHEN** 预向量化运行中查看 LiveUpdate
- **THEN** 标题为能力名，副标题为当前阶段/进度，两者不重复
