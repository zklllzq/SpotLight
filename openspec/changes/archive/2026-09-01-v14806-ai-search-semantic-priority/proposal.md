---
type: Proposal
title: Proposal — v14806-ai-search-semantic-priority
description: AI 搜索立刻执行、语义回落根治、组标签分形态、能力管理部署阻挡。
tags: [req-to-deliver, proposal, phase-3]
timestamp: 2026-08-31T11:45:00+08:00
change: v14806-ai-search-semantic-priority
---

# Proposal: AI 搜索语义优先与立刻执行

## Why

端侧 AI 搜索经常等很久仍落到关键词，排序也像字面匹配。根因是超时包住扩词、加载被安静窗/自身队列挡住、全表扫向量、以及标题加分压过向量分。用户要：一点就搜、不打断正在生成的、结果组能看出这次怎么搜的，并且没装好端侧模型时不能假装在端侧搜。

## What Changes

- **立刻执行**：无正在生成时，按设置立刻跑（本地向量 / 本地向量+扩词 / 云端）。有正在生成时也立刻跑（本地只向量，或云端；设置是「向量+扩词」则本次只向量）。不打断正在生成的。不再「插到队首干等当前生成结束」。
- **并行例外（书面覆盖 mem-138）**：允许同时「1 个正在生成 + 1 个 AI 搜索向量」。后台预计算**仍不能**和任何前台任务叠成第三件。
- **争用**：预计算仍只走 `NativeInferenceContentionPolicy`。交互搜索并行时同档不等整段生成结束（覆盖 mem-034 的等待调用，不另写档位）。
- **加载豁免**：用户主动搜索不看安静窗 / 界面保护窗 / 自己挡自己（对齐 mem-101）。
- **检索**：只用已落盘向量；没有就关键词匹配。不现场补算。新预计算资格仍是近 24 小时+收藏。排序先向量 top N 再子集内轻量重排。
- **P2**：SQLite 仍是真相源；查找改 native 连续扫描。不上自带库、不上扩展静态编、不上另一套索引。
- **组标签**（已拍板，四档互斥）：端侧语义搜索结果 / 端侧增强语义搜索结果 / 云侧搜索结果 / 关键词匹配搜索结果。禁止字符串相等识别。
- **能力管理**：端侧一个选项两个值 `Embedding` / `Embedding + Main`；未部署须挡住并 toast；卸部署后始终云侧。
- **任务列表**：两张进行中卡片必须不崩（mem-033 双层去重）。
- 版本：`1.4.8.05`/`14805` → **`1.4.8.06`/`14806`**（已授权）。README + UPGRADE 本版刷新。

## Capabilities

### New Capabilities

- `ai-search-semantic`：AI 搜索调度、检索、排序、组标签、关键词回落、能力管理部署阻挡。（对照 index：无同名既有 capability。）

### Modified Capabilities

- `ai-task-orchestration`：端侧同时 running 的例外（仅 1 生成 + 1 AI 搜索向量）；搜索不占用「等队首」；云端搜索不插端侧队。
- `inference-task-list-ui`：允许两张进行中卡片；taskId 去重双层防御必须覆盖本例外。
- `on-device-mnn-inference`：用户主动搜索的向量加载豁免安静窗/保护窗/自挡。
- `pre-vectorization-runtime`：前台有生成或 AI 搜索向量时，后台预计算仍必须让路，不得成第三件并行。

## Impact

- `SearchHelper` / `HomeViewModel` / `HomeScreen` / `AiSearchResultScreen` / 组标签与全量页顶栏。
- `OnDeviceTaskQueue` / `InferenceTaskCoordinator` / 推理任务列表。
- `LlmTaskRouter.ensureEmbeddingLoaded`、`EmbeddingNpuGate`（仅交互搜索调用方豁免等待）。
- `SqliteVectorStore` + 新 JNI 连续扫描；预计算资格与清理不变。
- `AiCapabilitySettingsScreen` / `LlmSettingsViewModel`：AI 搜索端侧模型与部署降级。
- 单测：调度、豁免、组标签、排序、去重、向量 JNI 契约。真机：installDebug + 手测。禁 androidTest。
- 不改玻璃/按压/岛/chip 边距。不缩短 LLM 正文换快。

## 项目记忆合规

| 条目 | 本 change 如何遵守 |
|------|-------------------|
| mem-138 | 用户书面覆盖：仅允许 1 生成 + 1 AI 搜索向量；预计算不得第三件并行 |
| mem-034 | 预计算仍只走 Policy；交互搜索只豁免 `waitForGenerationIdle`，不另写档位 |
| mem-101 | 保护窗只挡预计算；主动搜索加载必须豁免 |
| mem-033 | 写方案前必须先定：状态层入队守卫 + UI 去重，覆盖双 running |
| mem-076 / mem-141 / mem-087 | 禁止借并行卡顿拆 Backdrop / 形变 / tint-only |
| mem-010 | 扩词移出首屏，不砍 Embedding 文本 |
| mem-062 | 搜索抢锁须走既有 cancel/清标志，禁止僵尸 encode |
| mem-132 | P2 mmap 禁止整文件触页预热 LLM 权重 |
| mem-058 | 组标签走 DisplayText；固定字源码写死 |
| mem-017 | 前台仍经租约；搜索向量租约不得当成第二份摘要生成 |
| mem-083 | UPGRADE/README 须写调度、标签、检索、能力管理，禁止一句「优化搜索」 |
| mem-182 | 新守卫须有本 change 记忆或漂移记录 |
| mem-042 | 禁止擅自回滚 |
| mem-151 | 实现阶段单变体编译 |

## Critic 待解决如何收口

| 项 | 用户口径 | 方案约束 |
|----|----------|----------|
| 刚刷新没向量 | 用已落盘的搜；没有就关键词 | N=0；禁止搜索侧再滤 24h |
| 搜索拖慢摘要 | 接受风险 | 并行只向量；同档短等锁、不等整段生成 |
| 「高于所有前台」 | 立刻跑、不打断 | 删除「插队干等」；有生成则扩词回落只向量 |
| 组标题行话 | 写方案前必须先改 | 形态枚举锁定；**文案 unanswered** |
| 历史无标记 | 接受风险 | 尽量从旧记录恢复；没有则不得假装扩过词 |
| 模型没装好 | 能力管理要选模型、挡+toast、卸部署改云侧 | 未部署禁止走端侧；卸掉后始终云侧 |
| 两张进行中卡片 | 写方案前必须先改 | mem-033 双层去重为本期必做 |
| 预计算第三件 | 不能 | 前台有生成或搜索向量时预计算必须停 |
