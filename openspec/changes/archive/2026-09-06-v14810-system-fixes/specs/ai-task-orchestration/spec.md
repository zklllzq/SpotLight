## ADDED Requirements

### Requirement: AI 画像端侧阶段不被队列覆写

AI 画像等以外部协调器生命周期运行的端侧任务，其阶段文案 SHALL 由业务 Runner 推进；队列 worker 的占位阶段（如「准备中」）与模型加载阶段 SHALL NOT 覆写业务阶段；首轮生成开始前 SHALL 上报生成类阶段，使卡片与 LiveUpdate 不停留在「加载模型中」。

#### Scenario: 画像全程阶段可见

- **WHEN** 用户触发端侧 AI 画像
- **THEN** 推理卡片与 LiveUpdate 依次展示收集特征、分析、生成总结等真实阶段，不全程停留「加载模型中」

### Requirement: LiveUpdate icon 以主任务 pipeline 为准

AI 画像等主 LLM 任务的 LiveUpdate 图标 SHALL 以该任务主 LLM 的实际推理 backend 为准；SHALL NOT 仅因 Embedding 预向量化使用 OpenCL 而显示 OpenCL 图标。

#### Scenario: NPU 画像不显示 OpenCL 图标

- **WHEN** 画像主 LLM 走 NPU 而 Embedding 走 OpenCL
- **THEN** LiveUpdate 图标对应 NPU，而非 OpenCL
