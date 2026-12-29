---
type: Explore Notes
title: Explore — inference-queue-parallelism-and-layering
description: Phase 1 探索结论(req-to-deliver)。推理任务排队系统三 bug 根因 + 3 层架构重构 + 依赖关系机制保留。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-06-30T23:32:00+08:00
change: inference-queue-parallelism-and-layering
---

# Explore — 推理排队系统并行与分层重构

## 元信息

| 项 | 值 |
|---|---|
| project_root | /Users/kevincheung/Desktop/Cursor/LightSpot |
| change | inference-queue-parallelism-and-layering |
| version_bump | 1.4.6.22(调用消息明示) |
| graphify_bootstrap | exists(`graphify-out/graph.json` 已存在,Phase 1 首步直接 query) |
| investigator | skipped — 理由:plan 阶段已用两个 explore subagent 完成根因定位 + 文件清单 + 调用链;graphify query 收敛到 3 个 community,模块边界清楚;符合 `phase-1-explore` §cavecrew-investigator「可跳过」条件(模块边界清楚 + 用户已指明文件/模块 ≤5 路径族) |
| 探索路径 | explore-then-analyst(INIT 已定) |
| 既有 plan | `/Users/kevincheung/.cursor/plans/推理排队系统修复与分层重构_88c86481.plan.md`(本探索基于并细化) |

## graphify query 摘要

`graphify query "推理任务排队与执行系统: InferenceTaskCoordinator 双 lane 租约…依赖链…ForegroundWorkResumeRegistry 续跑"` → BFS depth=2,69 nodes,收敛到 3 community:

| community | 核心节点 | 文件 |
|---|---|---|
| 1 | `InferenceTaskCoordinator`(L31)、`taskStarted`(L1344)、`finishForegroundWork`(L1172)、`tryGrantForegroundLease`(L561)、`blocksSameForegroundLane`(L232)、`foregroundLaneIsCloud`(L543)、`releaseDependentsOfRemovedPredecessor`(L433)、`enqueueHomeInboxDependencyChain`(L1559)、`taskEnqueued`(L931) | `data/llm/InferenceTaskCoordinator.kt` |
| 1088 | `ForegroundWorkResumeRegistry`、`ForegroundWorkResumeProvider`、`notifyDependentsReleased`、`resumeAfterDependencyReleased` | `data/llm/orchestration/ForegroundWorkResumeProvider.kt` |
| 429 | `PreVecWorkBlockers`、`isBlockedByOnDeviceWork` | `data/llm/prevec/PreVecWorkBlockers.kt` |

结论:核心改动面收敛在 `data/llm/` 与 `data/llm/prevec/`,与 plan 一致;无跨模块扩散。

## 核心问题(三个 bug)

| bug | 期望语义 | 当前行为 |
|---|---|---|
| bug1 并发退化 | 云侧车道 1 + 端侧车道 1,可「1 云 + 1 端」并行 | 全局只准 1 个任务 running |
| bug2 预向量化误暂停 | 「前台继续预向量化」开关 ON 时,仅当**运行组**有**端侧任务** running 才暂停;云端 running + 端侧排队不应暂停 | 云端 running + 端侧排队时预向量化被暂停 |
| bug3 端侧耗时含排队 | 历史记录 `durationMs` 仅含运行耗时,不含排队等待 | 端侧任务 `durationMs` 含排队等待时长 |

## 根因定位(代码级,已验证)

### bug1 根因 — 双 lane 租约退化为全局单 lane

`InferenceTaskCoordinator.kt`:

```232:234:app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt
        internal fun blocksSameForegroundLane(running: InferenceTaskState, newBackend: String): Boolean =
            !running.isBackgroundBatch
```

声明"任意非后台前台任务互斥",不区分云/端 lane。`taskStarted` 第 1370-1388 行据此拒绝新任务进 running:

```1370:1388:app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt
            if (!base.isBackgroundBatch) {
                val foregroundActuallyRunning = state.runningTasks.any {
                    it.taskId != taskId &&
                        !it.isBackgroundBatch &&
                        it.taskId in activeTaskIds
                }
                if (foregroundActuallyRunning) {
                    // 退回 queued,不入 running
                }
            }
```

端侧单线程 dispatcher + 云端单 worker 本就各自限 1,叠加此全局互斥 → "全局只准 1 个"。

### bug2 根因 — 预向量化阻塞判定双源不一致

`PreVecScheduler.kt` 第 762-772 行 `requestPreVectorizationExecution` 用 `queue.pendingCount.get() > 0` 独立 defer,任何端侧排队任务(含未 running、含后台批量)都 defer:

```762:773:app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVecScheduler.kt
        if (AppContainer.isOnDeviceTaskQueueInitialized()) {
            val queue = AppContainer.onDeviceTaskQueue
            if (queue.hasForegroundOnDeviceWork() || queue.pendingCount.get() > 0) {
                ... defer
            }
        }
```

与 `PreVecWorkBlockers.kt` 第 14-19 行 `hasRunningForegroundOnDeviceTask`(只看 `runningTasks` 且过滤 `isCloudLikeBackend`)精细逻辑不一致。bug1 让端侧任务被云端阻塞在排队中,pendingCount>0 持续成立 → 误暂停。

叠加 `OnDeviceTaskQueue.kt` 第 284 行 worker 取出任务后**先**置 `backgroundTasksPaused=true`、再第 291 行 `ensureTurnOrHeld` 阻塞等租约 → `PreVecWorkBlockers.hasPausedQueueWithPending` 误判(true && pending>0)。

### bug3 根因 — `taskStartedAtMap` 提前占位

`InferenceTaskCoordinator.kt` 第 1347 行 `taskStartedAtMap.putIfAbsent(taskId, ...)` **无条件**写入,在第 1376-1388 行"退回 queued"判定**之前**:

```1344:1347:app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt
    fun taskStarted(taskId: String, phase: String) {
        traceTaskLog(taskId, Log.DEBUG, "taskStarted: taskId=$taskId, phase=$phase")
        lastProgressUpdateMs = System.currentTimeMillis()
        taskStartedAtMap.putIfAbsent(taskId, lastProgressUpdateMs)
```

`OnDeviceTaskQueue.kt` 第 234 行 `waitInterInferenceGapIfNeeded` 第 417 行在租约获取**前**就调 `taskStarted(taskId, "缓冲中…N 秒")` 提前占位。bug1 让端侧任务长时间等租约,期间 `taskStartedAtMap` 已被占位 = worker 取出时刻,完成时第 1217 行 `durationMs = now - taskStartedAtMap` 含整段排队等待。

### 依赖关系机制(必须保留)

依赖链由 `InferenceTaskState.dependencyPredecessorTaskId` + `dependencyPhase` 表达;不变量由 `InferenceTaskCoordinator` 维护:

| 不变量 | 当前实现 | 重构后归属 |
|---|---|---|
| 拓扑序 | `enforceDependencyPredecessorOrder` L273 | `InferenceTaskStateManager` |
| 依赖等待不得 running | `demoteDependencyWaitingFromRunning` L331 | `InferenceTaskStateManager` |
| taskStarted 依赖退回 | `taskStarted` L1352-1368 | `InferenceTaskStateManager` |
| 依赖解除 | `releaseDependentsOfRemovedPredecessor` L433 | `InferenceTaskStateManager` |
| kick 续跑 | `ForegroundWorkResumeRegistry.notifyDependentsReleased` L418(独立业务层对象,保留) | 不变 |
| 顺序入队 | `enqueueHomeInboxDependencyChain` L1559 | `InferenceTaskStateManager` |
| 依赖等待判定 | `isDependencyWaiting` L641 | `InferenceTaskStateManager` |
| 强制依赖等待 | `taskForceDependencyWait` L1413 | `InferenceTaskStateManager` |

典型链:画像 → AI 分流 → AI 速览,`enqueueHomeInboxDependencyChain` 一次写入三卡;分流出队 → `releaseDependentsOfRemovedPredecessor` 清速览依赖字段 → `notifyDependentsReleased` kick `AiInsightBatchScheduler` 续跑。

## 目标分层架构(3 层)

```mermaid
flowchart TB
    subgraph L3[Layer 3 记录层]
        DurationTracker[InferenceDurationTracker<br/>enqueued/running/completed 戳记]
        HistoryRecorder[InferenceHistoryRecorder<br/>stage event 聚合 + DataStore 写入]
    end
    subgraph L2[Layer 2 调度状态层]
        LeaseRegistry[InferenceLeaseRegistry<br/>双 lane 租约 cloud/onDevice 各 1]
        StateManager[InferenceTaskStateManager<br/>queueState + 状态机 + 依赖链 + ghost demote]
    end
    subgraph L1[Layer 1 执行层]
        OnDeviceExec[OnDeviceInferenceExecutor<br/>端侧 JNI 单线程]
        CloudExec[CloudInferenceExecutor<br/>云端单 worker]
    end
    Business[业务层 LlmTaskRouter/PreVecScheduler/PreVecWorkBlockers/ForegroundWorkResumeRegistry]
    Business -->|入队+申请租约| StateManager
    StateManager -->|grant| LeaseRegistry
    StateManager -->|派发| OnDeviceExec
    StateManager -->|派发| CloudExec
    StateManager -->|事件| DurationTracker
    DurationTracker --> HistoryRecorder
    Business -->|读 queueState| StateManager
```

层级约束:
- L1 仅执行 block,不持状态/租约/历史。
- L2 `InferenceLeaseRegistry` 双 lane 租约;`InferenceTaskStateManager` 状态机 + 依赖链 + ghost demote;移除 `blocksSameForegroundLane` 全局互斥;`taskStarted` 同 lane 互斥,依赖等待态优先。
- L3 `InferenceDurationTracker` 仅在真正进 running 时写 runningAt;`InferenceHistoryRecorder` 算 `durationMs = completedAt - runningAt`、`queueDurationMs = runningAt - enqueuedAt`。
- 业务层:`PreVecWorkBlockers` 为预向量化阻塞判定**单一来源**(删除 `PreVecScheduler` 独立 pendingCount 判定)。

## 历史记忆核对(Phase 1 必需)

| mem | scene | 核对结论 |
|---|---|---|
| mem-017 | foreground-task-lease | **已核对·遵循** — 前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI;本次重构保留 `ForegroundTaskExecutor`,租约逻辑抽入 `InferenceLeaseRegistry` 但调用入口不变;禁止业务层抢先 `taskStarted` — Phase 1.3 修复 `waitInterInferenceGapIfNeeded` 提前调 `taskStarted` 正合此条 |
| mem-018 | foreground-task-lease | **已核对·遵循** — 修复排队与执行脱节须统一租约;禁止单场景补丁或按 taskType 特判 — 本次按 lane 通用修复,不按 taskType 特判 |
| mem-019 | foreground-task-lease(测试) | **已核对·纳入验证** — 云端前台并行复现须查 logcat `lease_granted`/`lease_released` 时序,不能只看 UI phase — Phase 6 验证计划补充 logcat 时序检查 |
| mem-022 | ai-insight-debug-discipline | **已核对·遵循** — 修 AI 速览须先拉 logcat 再改;禁止 pending/phase 补丁式双入口 — 本次不动 AI 速览 pending/phase 入口,依赖链保留 `AiInsightBatchScheduler` 唯一权威 |
| mem-023 | ai-insight-batch-scheduler | **已核对·不适用** — AI 速览 pending/worker/handoff 唯一权威 `AiInsightBatchScheduler`;本次不动 batch scheduler,仅改协调器层租约/状态/历史 |
| mem-026 | capability-lifecycle-batch-stop | **已核对·不适用** — 能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`;本次不动能力生命周期 |
| mem-029 | capability-userstop-separation | **已核对·不适用** — 用户取消 vs 能力 disable;本次不涉 |
| mem-006/007/013 | feed-cover/home-feed | **不适用** — Feed 封面/首页筛选,与本需求无关 |
| mem-008/011/030/031 | image/cache | **不适用** — 图片缓存,与本需求无关 |
| mem-009/014/016/025/028 | manual-qa(其它场景) | **不适用** — 其它场景 QA,本次 QA 新增 6 场景独立 |

## pm-analyst 需求分析报告

### 1. 问题定义

| 项 | 内容 |
|---|---|
| 核心问题 | 推理任务排队系统三个 bug(并发退化、预向量化误暂停、端侧耗时含排队)+ 架构扁平耦合 |
| 来源 | 用户实测发现,已代码定位根因 |
| 紧迫性 | high — 影响用户日常推理体验(云+端无法并行、预向量化被误暂停拖累后台进度、历史耗时数据失真) |

### 2. 利益相关方

| 方 | 诉求/痛点 |
|---|---|
| 主用户(订阅 RSS/收藏摘要) | 云端摘要与端侧摘要应可并行,减少等待;历史耗时准确反映推理性能 |
| 端云协同用户(播客/AI 速览) | 协同任务与纯云端/端侧任务的并行关系符合预期,依赖链不中断 |
| 后台预向量化 | 不被前端无关任务误暂停,后台进度不被拖累 |
| 开发者 | 架构分层清晰,租约/状态/历史/依赖职责单一,后续维护不踩 mem-018 单场景补丁覆辙 |

### 3. 约束

- 时间:本期一次性修复 + 重构(用户要求完整落地)
- 资源:仅 `data/llm/` + `data/llm/prevec/` + `data/prefs/InferenceTaskHistoryDataStore.kt` + UI 只读订阅点
- 业务:不动端侧 JNI/MNN、不动云端 HTTP、不动业务推理入口签名、不动 batch scheduler 权威、不动能力生命周期
- 外部:Android 平台(仅 installDebug + manual-qa,禁 androidTest)

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|---|---|---|---|
| 双 lane 真并行引发 UI 抢执行感知混乱 | 中 | 中 | Phase 1.1 最小改动可独立回滚;UI 仍按 runningTasks 展示,双 running 卡片并存是期望行为 |
| `backgroundTasksPaused` 时机调整影响预向量化调度时序 | 中 | 中 | Phase 6 autotest 端侧 L4 全能力日志观察 PreVecScheduler main loop defer/resume |
| `InferenceTaskCoordinator` 拆分(1900 行)调用点遗漏 | 中 | 高 | Phase 3 保留旧类 thin delegate 一版;按文件分提交;全量编译 + autotest 回归 |
| `InferenceTaskRecord` schema 演进(加 queueDurationMs)破坏旧历史 | 低 | 低 | Preferences DataStore 默认 0 兼容;旧记录 queueDurationMs=0 |

### 5. 建议方向(产品策略,非技术方案)

| 方向 | 优劣 |
|---|---|
| A(推荐) 修 bug + 3 层重构一次性落地 | 优:根治 mem-018 反复踩坑,架构清晰;劣:重构面大,Phase 3 风险控制关键 |
| B 仅修 3 bug,延后重构 | 优:风险小;劣:mem-018 单场景补丁覆辙重演,技术债累积 |
| C 修 bug + 仅抽租约层,不拆状态/历史 | 优:改动适中;劣:coordinator 仍 1500+ 行,职责耦合未解 |

**建议 A**,与用户「系统性、通用性、完整性、梳理整体架构」诉求一致。

### 6. 待确认问题

| id | 问题 | 状态 |
|---|---|---|
| stop1-d-version-bump-fields | 版本 bump 1.4.6.22 涉及哪些字段(versionCode/versionName/CHANGELOG/marketing 等)? | 待 Phase 3 立项时按 `delivery-policy.md` 确认,非 Phase 1 阻塞 |
| stop1-d-visual-preview | 本期是否有 UI 视觉审阅(改动含 InferenceTaskListRows 耗时展示)? | 待 Phase 3 visual-preview-gate 确认 |

## STOP_2 决策回写(需求定义确认)

> Phase 2 critic 后用户明确决策,作为 Phase 3 立项的需求定义基准。

### 并发模型(S1 + U1)

- 运行中支持**同时一个云侧/端云协同 + 一个端侧**。
- 云侧/端云协同有且只能有一个在运行中;端侧有且只能有一个在运行中。
- **UI 和实际推理执行都如此**(双 running 卡片并存,`currentTask = runningTasks.firstOrNull()` 单 running 假设需适配)。
- 同一 lane 不抢;云 + 端可并行(U1 确认 mem-017/018「避免抢执行」语境 = 双 lane 退化的 bug,非设计就该单 lane)。

### 后台任务与预向量化(S2 + U2)

- 后台任务保持**单独的组别**。
- 预向量化等后台任务受**端侧大模型预向量化后台选项** + **前台继续预向量化开关**控制。
- 前台继续预向量化开关 ON 时,**仅当有端侧任务在运行中时**暂停预向量化等后台任务。
- U2 细化:
  - 端侧 running + 云端 running → 预向量化**暂停**。
  - 端侧 running + 云端排队 → 预向量化**暂停**。
  - 云端 running + 端侧排队 → 预向量化**不暂停**(端侧未 running)。

### 依赖关系(S4)

- 解除依赖后,后继依旧根据排队系统**按排队顺序进行入队**(不跳队,不立即 grant 租约,按正常排队顺序等租约)。

### 缓冲阶段(S6,修正 Phase 1.3 方案)

- `waitInterInferenceGapIfNeeded` 的 3 秒缓冲文案**保留**("缓冲中…N 秒")。
- 对应的卡片在**运行中组别**(runningTasks)进行缓存(不是 queued)。
- **修正 Phase 1.3**:保留 `taskStarted("缓冲中…N 秒")` 调用(让卡片进 running 组 + 显示文案),仅修 `taskStartedAtMap.putIfAbsent` 占位时机(移到 `activeTaskIds.add` 之后,确保真正进 running 才写)。
- 这样 `durationMs` 含 3 秒缓冲(任务已开始准备的冷却,属运行耗时)但不含"等其它任务租约"的排队时长。

### 耗时统计(P3 + U3)

- **不显示排队时长字段**(UI 不展示排队耗时)。
- 任务实际推理总耗时(`durationMs`)不得包含排队时长。
- **去掉 `queueDurationMs` 字段**(不持久化、不展示)。
- durationMs = 完成时刻 - 真正进 running 时刻(含 3 秒缓冲,不含等租约排队)。

### BatchCard 模式(S5,保留语义)

- AI 速览/AI 分流/读者 AI 画像的 BatchCard 模式**保留"含整批生命周期"语义**(整批从入队到完成)。
- Phase 1.3「不回退 enqueueAt」修复**给 BatchCard 留特殊回退路径**(不能一刀切):BatchCard 用 `externalCoordinatorLifecycle=true`,worker 不调 `taskStarted`,历史耗时回退到 `taskEnqueuedAtMap` 的路径保留。
- 即:PerItem 任务 durationMs = 完成时刻 - runningAt(不含排队);BatchCard 任务 durationMs = 完成时刻 - enqueuedAt(含整批生命周期,语义不变)。

### 取消时序(S3,Phase 3 立项前定方案)

- 双 lane 并行下取消其中一个任务时,租约释放 / 任务移出 running / 下一个排队任务进场 的顺序方案,在 Phase 3 proposal/design 中明确(must-fix-before-propose)。

### 重构范围(P2)+ bug3(P1)

- 3 层重构本期必须(P2)。
- bug3 本期必须修,定级 P0(P1)— 独立修 `taskStartedAtMap` 占位时机,不依赖 bug1 修复后自然消失。

## 建议的 change / surface

- change 名:`inference-queue-parallelism-and-layering`
- surface:`no-ui`(核心改动在 data 层;UI 仅必要适配耗时展示,无新视觉设计)
- 触及 capability:`inference-task-queue`(若 OpenSpec 已有则 delta,无则新建)

## 查阅包 caveman lite

一句话:修推理排队三 bug(并发退化/预向量化误暂停/端侧耗时含排队)+ 3 层架构(执行/调度状态/记录)重构,保留依赖链机制,版本 bump 1.4.6.22。

核心问题/约束/风险:见 pm-analyst §1-4;最大风险是 coordinator 1900 行拆分,用 thin delegate + 分提交控制。

graphify:exists,query 收敛 3 community,无跨模块扩散。

建议 change/surface:`inference-queue-parallelism-and-layering` / `no-ui`。

未决问题:`stop1-d-version-bump-fields`(Phase 3 确认)、`stop1-d-visual-preview`(Phase 3 确认)。
