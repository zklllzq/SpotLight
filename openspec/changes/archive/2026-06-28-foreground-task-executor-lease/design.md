## Context

前台 AI 任务经 `InferenceTaskCoordinator` 展示队列，但部分入口（速览 batch、多摘要选材、播客预注册、云端搜索）在取得执行权前即 `taskStarted` 或直接 `Dispatchers.IO` 调云端，导致 release 真机「速览生成中、简报显示排队却已完成」。

## Goals

- 可见队列顺序与真实执行顺序一致（先租约再 HTTP/JNI）。
- 任意前台任务互斥；batch 整段持有一个租约。
- 预向量化三车道不改调度（仍独立 gate，不经过 executor）。

## Non-Goals

- 不重构 `PreVecScheduler` / NI 整理。
- 不 bump versionCode/versionName。

## Decisions

1. **租约持有者** — `foregroundLeaseHolder` 在 coordinator，executor 轮询 `tryGrantForegroundLease` + `taskStarted`。
2. **Batch 速览** — `acquireTurn` 包住整批循环，`releaseTurn` 于终态。
3. **云端裸 HTTP** — `runCapabilityPrompt` 在 `reportToInferenceTaskList=false` 时仍走 executor 或 `reportCloudTask`。
4. **DI** — `HomeViewModelDependencies` / 构造注入；`AppContainer` 仅装配根。

## Risks / Mitigations

- 播客/搜索延迟展示「生成中」→ 入队后 `ensureTurnOrHeld` 再 `updatePhase`。
- `updatePhase` 早于 `activeTaskIds` → 速览 batch 在 `acquireTurn` 后再 `updatePhase`。
