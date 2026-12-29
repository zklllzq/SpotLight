# LiveUpdate 文案核查表（v14810 优化4 · 任务 1.4）

统一装配链：`InferenceService.updateProgress/buildNotification` → `InferenceLiveUpdateNotification.decorate` → `composeCopy`（标题/副标题/chip）+ `smallIconRes(backendLabel)`。

**本版契约（composeCopy 强制）**：标题 = 能力名；副标题 = 阶段 + backend + 对象 + 进度；阶段文案以能力名开头时自动去前缀；副标题不得与标题同词（兜底「处理中」）。

| AI 能力 | 标题来源 | 副标题来源 | 核查结论 |
|---|---|---|---|
| 每日简报 | taskType「每日简报」 | reportPhase 阶段链（选材/分段/合并/生成中） | ✓ 标题≠副标题；首轮生成前条件化补报「生成中」（1.1） |
| 昨日简报 | 同上（SummaryHelper 复用） | 同上 | ✓ 同上 |
| 7 天档案 | taskType「7 天档案」 | 阶段链 | ✓ |
| 收藏摘要 | taskType「收藏摘要」 | 选材/分段/合并阶段 | ✓ |
| 收藏一句话+标签 | TASK_TYPE_FAVORITE_SUMMARY_FULL | 阶段 | ✓ |
| 收藏标签（速览复用） | TASK_TYPE_FAVORITE_TAGS_REUSE | 阶段 | ✓ |
| 翻译 | taskType「翻译」 | 分段/生成/重试阶段 | ✓ |
| AI 画像 | TASK_TYPE_AI_USER_PROFILE | Runner 业务阶段（收集特征/分析/生成画像总结） | ✓ 1.1 修复：基础设施阶段不再覆写业务阶段；icon 以主 LLM 为准（1.2） |
| AI 分流 | TASK_TYPE_INBOX_TRIAGE | 「分类中 (i/n)」 | ✓ |
| AI 速览 | TASK_TYPE_AI_INSIGHT / batch | batch 进度阶段 | ✓ |
| 预向量化 | taskTypeOverride=lane.taskName「预向量化」（1.3 新增） | 阶段（加载模型/向量化中/等待端侧/失败原因）+ 进度 | ✓ 1.3 修复：标题副标题去重 |
| 增强预向量化 | taskTypeOverride=lane.taskName「增强预向量化」 | 同上 | ✓ 同上 |
| 播客 | taskType 含「播客」 | 文案改写/语音合成/后处理阶段 | ✓ |
| 主题分类 | taskType | 阶段 | ✓ |
| AI 搜索 | taskType「AI 搜索」 | 阶段 | ✓ |
| 云端任务 | reportCloudTask taskType | HTTP 阶段 + 「云端」backend | ✓ icon=Cloud |

icon 契约（1.2）：running 端侧任务 > 端云协同 > 云端 > 主 LLM 实际加载后端（主 LLM 任务活跃时） > Embedding（仅纯预向量化） > 「端侧」。
