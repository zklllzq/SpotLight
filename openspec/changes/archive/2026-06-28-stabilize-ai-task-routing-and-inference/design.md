---
surface: android-native
req-deliver-change: stabilize-ai-task-routing-and-inference
version-bump-authorized: false
visual-preview-enabled: false
---

## Context

当前 AI 相关体验问题跨越四个执行域：

- 前台 AI 任务：AI 分流、AI 速览、搜索、摘要等通过 `InferenceTaskCoordinator`、`OnDeviceTaskQueue`、`LlmTaskRouter` 与业务 ViewModel 共同驱动。
- 后台预向量化：`PreVecScheduler` 依据前后台、屏幕、开关、端侧队列和 AI 摘要计数决定是否 encode。
- 资讯刷新：`HomeScreen`、`HomeViewModel`、`FeedRepository` 与冷启动稳定窗共同决定何时刷新、何时替换列表。
- 端侧 LLM/NPU：`OnDeviceTaskQueue`、`LlmTaskRouter`、`MnnNative`、`mnn_jni.cpp` 与 MNN runtime 共同影响 prefill/decode 与连续任务稳定性。

问题共同点是状态来源分裂：UI 展示状态、真实执行状态、依赖等待、资源等待、后台保活和性能统计分别由不同模块推导。后续实现必须先收敛语义，再改代码。

## Goals / Non-Goals

**Goals:**

- 统一前台 AI 任务状态语义，明确等待依赖、等待资源、准备中、生成中、完成、失败、取消。
- 保证 AI 分流在云端、端侧、混合场景中优先于 AI 速览；AI 速览等待分流时显示在排队分组，不显示生成中。
- 让预向量化在前台继续模式下低影响但可验证推进；不能推进时显示明确等待/让路/受限状态。
- 让后台/息屏预向量化在无法保活或被系统限制时可观测、可恢复，不继续假运行。
- 让资讯刷新区分网络成功、缓存更新成功、列表可见更新成功；字段变化需要触发合理的 UI 更新。
- 建立端侧 LLM NPU prefill/decode 与连续任务稳定性的基线和遥测，避免盲调参数。
- 每个实现任务遵循 RED -> GREEN -> BUILD，Android 真机验证仅允许 debug 主应用安装和 manual QA。

**Non-Goals:**

- 不改版本字段。
- 不下载或替换模型，不从 Hugging Face 拉取资源。
- 不承诺绕过芯片、驱动、MNN runtime 或 thermal 限制达到理论峰值。
- 不用改 chip padding/margin/contentPadding/行高来解决推理列表状态问题。
- 不重写整个首页或推理列表 UI 架构。

## Decisions

### D1. 引入统一 AI 任务显示状态，而不是继续由业务层直接标 Running

定义任务显示状态至少包含：

- `WaitingDependency`：等待业务依赖，例如 AI 速览等待 AI 分流。
- `Queued`：等待同 lane 资源。
- `Preparing`：worker 已接手但尚未进入真实生成。
- `Running`：真实云端请求、端侧 generate、embedding encode 或批处理正在推进。
- `Succeeded`、`PartialSucceeded`、`Failed`、`Cancelled`。

`InferenceTaskCoordinator` 作为推理列表展示权威，业务层不得在依赖未满足前直接调用“生成中”状态。AI 速览批任务可以提前注册卡片，但必须处于排队分组的 `WaitingDependency`，直到分流完成且单篇生成真正开始。

Alternatives considered:

- 只调整 AI 速览注册时机：风险是其他任务仍可复现同类状态分裂。
- 只改排序规则：能缓解视觉顺序，但不能解决“排队中实际运行”。

### D2. 使用业务优先级与依赖规则共同约束执行和展示

AI 分流优先于 AI 速览不是单纯队列数字，而是依赖关系：

- 有待分流候选或分流任务活跃时，AI 速览批任务进入 `WaitingDependency`。
- 分流失败或取消后，速览的继续/跳过/重试必须由分流结果状态驱动，不由速览 worker 自行猜测。
- 云端和端侧 lane 均遵守相同业务依赖；真实资源 lane 仍可分别串行执行。

**排队组可见顺序的唯一拓扑权威**：`InferenceTaskState.dependencyPredecessorTaskId`。凡任务在排队组内存在业务前序，入队时必须写入该字段；`InferenceTaskCoordinator` 在所有变更 `queuedTasks` 的路径（含 `taskEnqueued`、`taskStarted` lane 阻塞、`taskCompleted`/`taskFailed`/`taskCancelled` promote、`taskDependencyCleared` 等）末尾统一调用 `enforceDependencyPredecessorOrder`（经 `finalizeForegroundQueueState`）。禁止按 `taskType` 硬编码重排、禁止 Screen/ViewModel 层单独修正顺序。

Alternatives considered:

- 只让端侧队列插队 AI 分流：不能覆盖云端 AI 分流和业务层提前 Running。
- 在 HomeScreen 触发层阻止 AI 速览入队：会让用户看不到待执行任务，也不利于取消和历史记录。

### D3. 预向量化改为“运行意图 + 实际推进”双层状态

预向量化 UI 和通知状态必须区分：

- `Runnable`：当前模式允许运行。
- `WaitingForegroundWork`：让位前台 AI 或 UI 保护窗。
- `WaitingDependency`：等待 embedding mutex、native idle、模型加载或 AI 摘要窗口。
- `Encoding`：实际 batch encode 有进度。
- `Restricted`：后台/息屏保活失败、系统限制或 NPU 后台受限。
- `StalledRecovering`：watchdog 触发恢复或重试。

前台继续模式目标是 balanced-low-impact-progress：不抢前台 AI/交互，但必须通过心跳、last encode progress、gate reason 证明不是假运行。后台/息屏 `RUNNING_FULL` 要尽早建立 keep-alive 意图和可见状态，无法保活时显示受限并安排恢复。

Alternatives considered:

- 增加更多强制放行：可能提升推进，但会牺牲前台体验和功耗。
- 全部交给 WorkManager：不适合当前长时间 native encode、前台服务和端侧资源互斥模型。

### D4. 资讯刷新采用三段成功语义

刷新链路拆分为：

- `NetworkRefreshSucceeded`：RSS fetch/merge 成功。
- `CacheRefreshSucceeded`：缓存写入和可读取成功。
- `VisibleListUpdated`：首页列表状态已经体现新增、删除、排序或重要字段变化。

冷启动稳定窗继续只约束列表全量替换，不阻塞网络 fetch。启动固定等待需要改成更早发起刷新或由轻量 gate 触发，避免网络 fetch 被无条件延后。`isFeedUnchangedForRefresh` 不能只比较 link 集合，需要定义重要字段签名。

Alternatives considered:

- 直接移除稳定窗：风险是冷启动列表抖动回归。
- 保持 link-only unchanged：会继续吞掉字段/排序/封面变化。

### D5. 端侧 LLM 性能先建立基线和分项遥测，再调整执行策略

NPU 性能优化按两步推进：

1. 基线和遥测：记录设备/backend、模型槽位、prompt/gen token、冷/热加载、OP_ENCODER、warmup、wait/reset/gap、prefill/decode/sample、fallback、thermal/resource pressure。
2. 策略调整：只在指标证明瓶颈属于应用层调度或配置时，调整 gap、reset、驻留、tuning gate 或任务连续执行策略。

验收不以“理论芯片峰值”作为单一门槛，而以同设备、同模型、同 prompt 的 p50/p95 稳定性和分项提升作为门槛。

Alternatives considered:

- 直接减少 reset/gap：可能破坏 JSON 结构化输出稳定性或 NPU 垃圾输出恢复。
- 默认开启 release tuning：可能牺牲兼容性和首载体验。

### D6. 同一 change 分阶段实施，但不可拆掉系统验收

本 change 保持一个 OpenSpec change，但任务分阶段：

1. 状态与优先级契约。
2. 预向量化运行语义。
3. 资讯刷新可见性。
4. NPU 遥测和连续任务稳定性。
5. 文档、manual QA、集成验证。

每阶段可以独立 RED/GREEN，但 STOP_4 plan 必须验证跨域交互，避免各做各的。

## Risks / Trade-offs

- 统一状态机过宽 -> 通过 capability spec 限定只覆盖本次触达的 AI 前台任务和预向量化状态，不引入无调用的抽象。
- AI 速览等待分流会降低速览时效 -> 以用户确认的分流优先级为准，文案必须说明等待原因。
- 前台预向量化推进阈值与低影响目标冲突 -> 以可验证状态替代假运行，必要时显示让路或受限。
- 更早刷新可能影响首屏流畅 -> 只提前网络 fetch，列表全量替换仍受稳定窗与字段签名控制。
- NPU 性能提升不完全受应用控制 -> 验收拆分为观测完整性、连续任务稳定性、应用层瓶颈改善，不承诺驱动峰值。

## Migration Plan

- 不迁移持久化版本字段。
- 若新增任务状态字段需要持久化，旧记录缺字段时按现有状态兼容显示，但新运行任务必须使用新状态。
- 现有 AI 速览历史记录保持可读；等待分流不写成功历史，只有完成/部分完成/取消后落历史。
- 预向量化状态从运行时状态推导，不要求清空用户数据。

## Open Questions

- 视觉预览已在 STOP_3 选择跳过；后续只做文字 design/plan 审计与 manual QA。
- 真机 NPU 性能基线设备和强制档位需要在 Phase 5/6 验证时记录，不能在无设备数据时写死阈值。
- 连续任务稳定性阈值必须在实现前随测试矩阵定义；若设备数据不足，只能声明观测完整性和应用层瓶颈改善，不能声明达到芯片平台上限。

## 项目记忆合规

- 遵守 `mem-004`：推理列表 UI 若调整状态/分组，不改 chip padding、margin、contentPadding 或行高。
- 遵守 `mem-005`：资讯刷新后的缓存可见性以 Repository/DataStore 权威为准。
- 遵守 `mem-006`：若封面刷新通知受影响，继续走 Feed 封面单例 Coordinator。
- 遵守 `mem-007`：冷启动稳定窗只 defer 列表全量替换，不 defer 后台 `refreshFeeds` 网络 fetch。

## 端侧 LLM 五约束影响

| 维度 | 影响 | 说明 |
|---|---|---|
| 质量 | → | 不默认移除 reset 或结构化输出保护；性能策略需通过测试证明不降质。 |
| 负载 | → | 前台预向量化低影响，NPU tuning 不默认打开。 |
| 耗时 | ↑ | 刷新更早发起，连续任务稳定性和应用层等待成本可优化。 |
| 兼容性 | → | 保留 backend fallback、冷启动稳定窗和旧历史展示兼容。 |
| 可落地性 | ↑ | 分阶段 TDD，先契约与遥测，再优化策略。 |
