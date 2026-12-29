## ADDED Requirements

### Requirement: Pre-vectorization has no NPU mode

预向量化 MUST NOT 提供 NPU 后端选项或 NPU 不可用/息屏限制 tip。预向量化运行 MUST 仅 CPU 或 OpenCL。预向量化与主 LLM 同时处于端侧**运行中** MUST 被推理任务队列禁止（见 `ai-task-orchestration`：仅一个端侧运行中）。

#### Scenario: Settings hide NPU for prevec

- **WHEN** 用户打开预向量化后端设置
- **THEN** MUST NOT 出现 NPU 项或 NPU tip

## MODIFIED Requirements

### Requirement: Pre-vectorization blocking has a single source of truth

The pre-vectorization scheduler MUST delegate all blocking decisions to `PreVecWorkBlockers` and MUST NOT apply independent pending-count, queue-depth, or dequeue-signal deferral checks alongside the blocker evaluation. The on-device executor's `backgroundTasksPaused` signal MUST be set only after the on-device lane lease is acquired, so that `PreVecWorkBlockers` observes a task as running only when it is truly running.

NPU contention flags (`embeddingTouchesNpu`, NPU-only pause during main LLM load) MUST be removed or reduced to no-ops that never treat NPU as available. Blocking MUST NOT scatter equivalent NPU checks. CPU and OpenCL embedding paths MUST remain valid. When the main on-device LLM is **running**, pre-vectorization MUST NOT also be **running** (queued or paused prevec MAY exist). When the main LLM is only loading and no on-device generate is running, OpenCL/CPU prevec MUST follow the existing single-source blockers without inventing NPU wait.

#### Scenario: Scheduler does not duplicate blocker logic

- **WHEN** the pre-vectorization scheduler decides whether to defer a pre-vectorization batch
- **THEN** the scheduler MUST consult `PreVecWorkBlockers` as the sole blocking authority
- **AND** MUST NOT independently check `pendingCount > 0` or queue depth to defer

#### Scenario: Dequeued-but-waiting on-device task does not trigger pause

- **WHEN** an on-device task is dequeued but has not yet acquired the on-device lane lease
- **THEN** `PreVecWorkBlockers` MUST NOT observe the task as running
- **AND** pre-vectorization MUST NOT pause solely because the on-device executor dequeued the task

#### Scenario: Running on-device generate blocks running prevec

- **WHEN** an on-device LLM generate is running
- **THEN** pre-vectorization MUST NOT be in the running/encoding state
- **AND** pre-vectorization MAY remain queued or paused

## REMOVED Requirements

### Requirement: NPU 后端息屏已知限制

**Reason**：NPU 运行环境整链拆除，息屏 NPU 限制与 tip 不再适用。
**Migration**：息屏真运行仅描述 CPU/OpenCL；删除 `OnDeviceNpuBackgroundGate` 用户可见 tip。
