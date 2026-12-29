---
type: Explore Notes
title: Explore — stabilize-ai-task-routing-and-inference
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-06-28T11:41:00+08:00
change: stabilize-ai-task-routing-and-inference
---

# Explore — stabilize-ai-task-routing-and-inference

## 范围

用户反馈集中在五条体验问题：

1. 处于排队中的 AI 分流实际上在运行并运行成功。
2. AI 分流在排队系统中优先级被 AI 速览超过。
3. 预向量化在后台/息屏概率性不继续推理；前台开启继续预向量化后概率性卡在运行中但无实际推理。
4. 应用冷/热启动资讯刷新前序等待较久；刷新成功后列表未立即刷新，甚至不刷新。
5. 端侧 LLM 的 prefill/decode NPU 推理速度未达芯片平台预期；多个任务连续执行时速度不稳定。

用户明确要求系统性解决，禁止通过局部补丁把调度、状态、性能链路继续复杂化。

## Phase 1 执行摘要

- `graphify_bootstrap: exists`：已有 `graphify-out/graph.json`，未执行 `graphify update`。
- `graphify query`：查询未收敛到相关业务模块，结果偏向 tokenizer/req-to-deliver 文档节点。
- `investigator: used`：graphify 未收敛，按 Phase 1 规则使用只读探索兜底，分四条链路调查：AI 队列/分流、预向量化、资讯启动刷新、端侧 LLM/NPU 性能。
- 业务代码：只读探索，未改业务实现。

## 历史记忆核对

- `mem-001 unified-dialog-fade`：不适用，本需求暂不涉及 UnifiedDialog 渐隐。
- `mem-002 unified-image-crossfade`：不适用，本需求暂不涉及 `UnifiedAnimatedImage` crossfade。
- `mem-003 topbar-frosted-glass`：不适用，本需求暂不涉及 TopBar 毛玻璃。
- `mem-004 chip-layout-margins`：不适用，本需求暂不涉及 chip 按压/边距。
- `mem-006 feed-cover-coordinator`：待确认，资讯刷新后列表/封面刷新链路若触及封面加载，后续须保持单例 Coordinator 与 Repository-first。
- `mem-007 cold-start-feed-stable`：已核对。当前实现确实只 defer UI 列表替换，不 defer `refreshFeeds` 网络 fetch；但启动前固定延迟和 pending flush 策略仍会造成用户感知延迟。

## 代码探索结论

### 1. AI 分流排队但实际运行成功

关键文件：

- `app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/OnDeviceTaskQueue.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt`
- `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt`

关键事实：

- `InferenceTaskCoordinator.taskEnqueued()` 会根据同后端 Running 占用，把任务放入 `runningTasks` 的“准备中”占位，或放入 `queuedTasks` 的“排队中”。
- `taskStarted()` 允许从 `queuedTasks` 或 `runningTasks` 找到任务并迁移到 Running；还会把同后端 stale placeholder 降回排队。
- `activeTaskIds` 是真实 Running 判定的一部分，但 UI 列表同时存在“准备中/排队中”的展示占位。
- `OnDeviceTaskQueue` worker 真正执行时才调用 `coordinator.taskStarted(taskId, "准备中")`，真实执行顺序由 worker/channel 决定。

初步判断：

- 当前“展示队列”和“真实执行队列”不是同一个权威来源。Coordinator 有 UI 占位逻辑，OnDeviceTaskQueue 有真实 worker 顺序，云端还有 `LlmTaskRouter` 的 cloud task 逻辑。
- 用户看到“AI 分流仍在排队”但任务实际运行成功，可能来自 coordinator 展示占位/activeTaskIds 与真实 worker 状态短暂不一致，或同后端 stale placeholder 的降级/提升时序没有被业务优先级规则覆盖。

### 2. AI 分流优先级被 AI 速览超过

关键文件：

- `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt`
- `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt`

关键事实：

- AI 速览批任务在 `runAiInsightBatchWorker()` 开始时调用 `registerAiInsightBatchForegroundTask()`。
- `registerAiInsightBatchForegroundTask()` 立即 `taskEnqueued("AI 速览")`，随后立即 `taskStarted(batchRecordId, "生成中 0/N")`。
- 单篇速览实际生成前才调用 `awaitInboxTriageBeforeAiInsightBatchItem()` 等 AI 分流结束。
- 因此 AI 速览虽然“实际生成”会等分流，但“推理列表前台任务卡”会先进入 Running。

初步判断：

- 这不是单纯优先级数值问题，而是“AI 速览批任务卡生命周期早于真实推理生命周期”。用户感知上，AI 速览已 Running，AI 分流被超过；执行上，AI 速览单篇仍可能等待分流。
- 后续应统一前台推理任务状态机：等待依赖、排队、准备、真实生成、完成应由同一调度权威产出，避免业务层手动提前 `taskStarted()`。

### 3. 预向量化后台/息屏/前台继续时卡住

关键文件：

- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVecScheduler.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVecLaneExecutor.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVecRunModeGate.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVecWorkBlockers.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/EmbeddingNpuGate.kt`
- `app/src/main/java/com/xmankevin/lightspot/AppContainer.kt`
- `app/src/main/java/com/xmankevin/lightspot/service/InferenceService.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVectorizationWakeLock.kt`

关键事实：

- 预向量化不走 WorkManager；由 `PreVecScheduler` 的协程主循环驱动。
- 运行模式由 `PreVecRunModeGate` 合成：
  - `PAUSED_INTERACTIVE`：前台可交互且未开启前台继续。
  - `RUNNING_CONCESSION`：前台可交互且开启前台继续，低占用执行。
  - `RUNNING_FULL`：后台、锁屏或息屏，全速执行。
- `RUNNING_FULL` 进入时已有主动调用 `AppContainer.syncPreVectorizationBackgroundKeepAlive()`，但 keep-alive 依赖后台预向量化状态与待处理计数。
- `isBlockedByOnDeviceWorkForCurrentMode()` 在 CONCESSION 与 FULL 都可能因 AI 摘要任务计数、端侧队列暂停、background gate 阻塞预向量化。
- `checkPreVectorizationWatchdogStall()` 在 batch job/native encode/embedding load 活跃时跳过 watchdog，避免误杀 OEM Hans 冻结中的 native 工作。

初步判断：

- “运行中但无实际推理”可能是状态先进入 Running，而真实 encode 仍在等待 gate、mutex、模型加载、AI 摘要计数、native BUSY 或 stale `backgroundTasksPaused/pendingCount`。
- 后台/息屏概率性不继续，风险集中在 FGS/WakeLock 启动窗口与系统冻结窗口：如果状态/计数尚未建立，keep-alive 可能晚于系统限制。
- 前台继续开关下，`RUNNING_CONCESSION` 不拉 FGS/WakeLock，且让位策略更保守；如果阻塞信号 stale，用户会看到无其他端侧任务但预向量化仍等待。

### 4. 冷/热启动资讯刷新慢、刷新后列表不立即更新

关键文件：

- `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt`
- `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt`
- `app/src/main/java/com/xmankevin/lightspot/core/startup/ColdStartFeedGate.kt`
- `app/src/main/java/com/xmankevin/lightspot/core/startup/FeedCacheWarmupCoordinator.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/source/FeedRepository.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/source/FeedListCompare.kt`

关键事实：

- `HomeScreen` 启动后固定 `delay(3800)` 才调用 `viewModel.autoRefreshOnLaunch()`。
- `ColdStartFeedGate.FEED_LIST_STABLE_MS = 8_000L`，注释明确只延迟 UI 列表替换，不挡网络 fetch。
- `HomeViewModel.refreshFeeds()` 刷新成功后，如果 `hadItems && isFeedUnchangedForRefresh(previousItems, filtered)`，会标记 `refreshCompletedWithoutItemChanges = true` 并 return。
- `isFeedUnchangedForRefresh()` 目前等同 `feedLinkSetsEqual()`，只比较 link 集合与数量，忽略排序、标题、描述、封面、pubDate 等字段变化。
- 若存在新增 link 且处于稳定窗/UI 保护窗，`pendingFeedRefreshItems` 会等待 `flushDeferredFeedUiUpdates()`；flush 时仍只用 link 集合判断是否替换。

初步判断：

- “前序等待较久”的直接来源之一是启动固定 3.8s 延迟，之后才开始网络刷新。
- “刷新成功后列表未立即刷新”分两类：
  - 有新增 link：列表替换可能被 8s 稳定窗或 UI 保护窗 defer。
  - link 集合不变但字段/排序/封面变化：当前会被当作 unchanged，列表不会更新。
- `mem-007` 要求不 defer 网络 fetch；现有实现符合，但用户体验需要重新定义“刷新完成后 UI 可见更新”的触发条件和稳定窗边界。

### 5. 端侧 LLM NPU prefill/decode 速度与稳定性

关键文件：

- `app/src/main/java/com/xmankevin/lightspot/data/llm/OnDeviceTaskQueue.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/engine/MnnLlmEngine.kt`
- `app/src/main/java/com/xmankevin/lightspot/native/MnnNative.kt`
- `app/src/main/cpp/mnn_jni.cpp`
- `third_party/mnn/transformers/llm/engine/src/llm.cpp`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/policy/NpuOpEncoderTuningGate.kt`

关键事实：

- `OnDeviceTaskQueue` 是低优先级单线程 `on-device-llm-worker`，优先取 `priorityChannel` 再取普通 `channel`。
- 同 slot 任务可聚成 batch，但每个任务前仍会 `waitForGenerationIdle()` 与 `resetLlmSession()`；批首可能补足 3 秒间隔。
- Kotlin 侧记录 MNN context：`prompt_len/gen_seq_len/prefill_us/decode_us/sample_us`，用于 tokens/s。
- LLM 加载/生成链路中存在 NPU retry、fallback、OP_ENCODER tuning gate、warmup、reset、empty output retry 等路径。
- 当前观测无法把“芯片后端没跑满”和“调度/重置/加载/热状态影响”完全分离。

初步判断：

- 连续任务速度不稳定可能不只在 MNN backend，也可能来自调度层的 3s gap、session reset、JNI idle wait、模型驻留/重载、预向量化/摘要互让、thermal 或 fallback。
- prefill/decode 未达平台预期需要先补齐可对比指标：同 prompt 连跑、冷/热加载、backend、OP_ENCODER、warmup、reset/gap、prefill/decode/sample 分项、任务间隔、资源压力与热状态。
- 后续方案不应直接“调一个参数”，而应先把性能执行模型和观测模型分层：队列调度、模型驻留、native backend、性能遥测、降级/恢复策略。

## 需求分析报告：AI 任务调度与端侧推理稳定性系统优化

### 1. 问题定义

核心问题不是单个任务失败，而是多个 AI 子系统共享端侧/云端推理资源时，执行状态、展示状态、优先级、前后台保活、刷新事件和性能观测没有统一权威模型。结果是用户看到的排队/运行状态与真实执行不一致，刷新结果不可见，预向量化和 LLM 性能表现不稳定。

### 2. 利益相关方

| 角色 | 诉求 | 影响 |
|---|---|---|
| 普通用户 | 启动后资讯及时刷新；AI 功能状态可信；后台任务不假运行 | 当前体验会降低信任感 |
| 重度端侧用户 | NPU 推理速度稳定；多个任务连续执行不抖动 | 当前性能波动影响端侧价值 |
| 产品/维护者 | AI 分流、速览、预向量化、摘要等功能可组合演进 | 当前多处手动生命周期增加维护成本 |
| 系统平台 | 前后台/息屏行为符合 Android 与 OEM 限制 | 需要明确 FGS/WakeLock 与让路策略边界 |

### 3. 约束

- 必须遵循端侧 LLM 五约束：质量、负载、耗时、兼容与演进、架构与落地均不能默认牺牲。
- 不得重新下载模型；如涉及模型转换/推理，必须使用本地路径和现有工程能力。
- 移动端真机自动化只能安装 debug 主应用；禁止 androidTest/connectedAndroidTest。
- 本阶段不改业务代码；后续必须 TDD。
- 未明示版本号，禁止修改版本字段。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对思路 |
|---|---:|---:|---|
| 继续局部修复导致队列状态更复杂 | 高 | 高 | Phase 3 先定义统一任务状态机和权威调度边界 |
| 预向量化保活策略过强导致耗电/系统限制 | 中 | 高 | 区分 FULL 与 CONCESSION，指标驱动，不默认牺牲负载 |
| NPU 参数调优破坏稳定性或兼容性 | 中 | 高 | 先补观测矩阵，再分机型/后端 gated rollout |
| 刷新立即替换导致冷启动抖动回归 | 中 | 中 | 保留稳定窗原则，但拆分网络完成、字段更新、可见替换策略 |
| 云端/端侧双通道展示顺序与执行顺序难统一 | 高 | 中 | Coordinator 引入业务优先级与依赖等待状态，不由业务层提前 Running |

### 5. 建议方向

1. **统一 AI 任务状态模型**  
   把“依赖等待/排队/准备/真实执行/完成”作为一套状态，AI 分流、AI 速览、摘要、预向量化都通过统一入口上报。优点是解决排队/运行不可信；代价是需要改动 coordinator、HomeViewModel 批任务和队列测试。

2. **预向量化执行门禁可观测化 + 保活窗口前移**  
   把卡住原因归一为 gate reason，并在后台/息屏 RUNNING_FULL 进入时尽早建立可验证的 FGS/WakeLock/heartbeat。优点是能区分真推理、等待、系统冻结；代价是需谨慎控制耗电与 OEM 行为差异。

3. **资讯刷新“网络完成”和“UI可见更新”解耦治理**  
   去掉或重构启动固定等待；改进 unchanged 判定；pending flush 在刷新完成后主动重试。优点是直接改善启动刷新感知；代价是需回归冷启动稳定窗，避免列表抖动。

4. **端侧 LLM 性能观测先行，随后调整执行策略**  
   先建立冷/热、连续任务、backend、OP_ENCODER、reset/gap、prefill/decode 分项指标，再决定是否减少 reset、调整 gap、驻留策略或 tuning gate。优点是避免盲调；代价是真机验证成本较高。

### 6. 待确认问题

- AI 分流是否在所有场景都应高于 AI 速览，包括云端和端侧混合场景？
- AI 速览在等待 AI 分流时，推理列表应显示“等待 AI 分流”还是不显示任务卡？
- 前台继续预向量化开启后，用户期望是“尽快完成”还是“绝不影响前台 AI/滑动/电量”？
- 冷启动资讯刷新是否可以取消固定 3.8s 等待，改成网络早发、UI 替换仍受稳定窗保护？
- NPU 性能优化是否允许引入真机基准开关/诊断页指标，用于区分芯片后端与调度层瓶颈？

## Phase 2 输入建议

Phase 2 critic 应重点批判以下方向是否足够系统：

- 统一调度权威：是否把 coordinator、OnDeviceTaskQueue、cloud queue、HomeViewModel 外部批任务生命周期收敛到同一状态模型。
- 业务优先级：AI 分流、AI 速览、AI 搜索、摘要、预向量化之间是否有明确的 lane、priority、dependency。
- 预向量化：是否避免“Running UI 先行但 gate 仍阻塞”的假运行；后台/息屏是否有可验证 keep-alive。
- 资讯刷新：是否保留 `mem-007` 的网络 fetch 不 defer，同时让可见列表更新更及时。
- LLM 性能：是否先补测量再改参数，避免默认牺牲质量/负载/兼容性。

