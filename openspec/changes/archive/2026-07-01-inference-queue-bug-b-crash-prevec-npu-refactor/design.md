---
surface: no-ui
req-deliver-change: inference-queue-bug-b-crash-prevec-npu-refactor
version-bump-authorized: false
visual-preview-enabled: false
skip-phase-3-6: true
---

## Context

本次 change 是 `2026-07-01-inference-queue-parallelism-and-layering` 归档后的后续修复，针对真机验证暴露的三个问题：Bug B（空退后 38 秒空窗）、LazyColumn key 重复 crash、预向量化 NPU 争用判定分散。三层架构（L1 执行 / L2 调度状态 / L3 记录）已在上一 change 落地，本次修复在既有架构内进行，不改变分层边界。

## Goals

- Bug B：消除 worker 空退后等待外部触发的空窗，requeue 后立即恢复调度。
- crash：从状态层和 UI 绑定层双重防御，保证同一 taskId 不会在 running 与 queued 同时出现。
- 预向量化 NPU 争用：单一来源归属预向量化模块，CPU/OpenCL embedding 后端不受主 LLM 加载阻塞。

## Non-Goals

- 不改变三层架构边界。
- 不改变依赖链机制。
- 不改变版本号。
- 不重做 Phase 3-6（本次为 bug 修复 + 架构收敛，直接 Phase 7 收尾）。

## Decisions

- **Bug B 修复位置**：`requeueForegroundBatchAfterEmptyWorkerAbort` 内调用 `backgroundWorkStateNotifier`，而非在 worker 退出点调用。理由：requeue 是状态变更的原子点，通知应紧跟状态变更，避免漏通知。
- **crash 修复双层防御**：状态层（`enqueueForegroundTask` 守卫）是根因防御，UI 层（`toForegroundStructure` 去重）是兜底防御。两层都保留，因为状态层守卫无法覆盖历史预览与运行态的竞态。
- **NPU 争用判定归属**：`embeddingTouchesNpu` 状态归 `PreVecWorkBlockers`（预向量化模块），`AppContainer` 仅保留 `mainLlmModelLoadActive`（全局生命周期）。NPU 争用是预向量化领域的判定，不应由全局容器持有领域状态。

## Risks

- Bug B 修复后 `backgroundWorkStateNotifier` 调用频率增加，需确认 `resumeSchedule` 幂等且不会引发调度风暴（现有实现有去重，低风险）。
- `enqueueForegroundTask` 守卫静默丢弃重复 taskId，若上游有合理的重复入队意图（如强制刷新），需通过 warning 日志观察（已加）。
