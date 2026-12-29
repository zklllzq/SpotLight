## MODIFIED Requirements

### Requirement: Unified foreground mutual exclusion

Foreground tasks MUST be mutually exclusive **per backend lane** rather than globally across all foreground tasks. The cloud lane (cloud and cloud-hybrid backends) MUST allow at most one running foreground task, and the on-device lane MUST allow at most one running foreground task. The cloud lane and on-device lane MUST be able to run concurrently (one cloud or cloud-hybrid task plus one on-device task). Background-batch tasks remain in a separate group and do not participate in foreground lane mutual exclusion.

#### Scenario: Cloud daily summary waits for cloud AI insight batch lease

- **WHEN** a cloud daily summary is queued while a cloud AI insight batch holds the cloud lane foreground lease
- **THEN** the daily summary MUST NOT start cloud HTTP until the cloud lane lease is released
- **AND** the coordinator MUST NOT show the daily summary as generating before the cloud lane lease is granted

#### Scenario: Cloud task and on-device task run concurrently

- **WHEN** a cloud or cloud-hybrid foreground task holds the cloud lane lease and an on-device foreground task holds the on-device lane lease
- **THEN** both tasks MUST remain in the running group simultaneously
- **AND** neither task MUST block the other from real execution
- **AND** the UI MUST show both running cards at the same time

#### Scenario: Same lane second task waits

- **WHEN** a second cloud foreground task is queued while another cloud foreground task is running
- **THEN** the second task MUST wait in the queued group until the cloud lane lease is released
- **AND** the on-device lane MUST NOT be blocked by the cloud lane occupancy

## ADDED Requirements

### Requirement: Dual-lane foreground lease registry

The system MUST maintain a dedicated lease registry that tracks the foreground lease holder per backend lane (cloud lane and on-device lane) independently. The registry MUST grant a lease only when the target lane is free and the task is not in a dependency-waiting state. Lease acquisition MUST be the single gateway before any foreground AI task performs real execution work.

#### Scenario: Cloud and on-device leases are independent

- **WHEN** the cloud lane lease is held by a cloud task and an on-device task requests the on-device lane lease
- **THEN** the on-device lease MUST be granted without waiting for the cloud lease to release
- **AND** the registry MUST NOT reject the on-device lease solely because the cloud lane is occupied

#### Scenario: Dependency-waiting task does not acquire a lease

- **WHEN** a foreground task is registered with an unsatisfied business dependency predecessor
- **THEN** the lease registry MUST NOT grant a lease to that task
- **AND** the task MUST remain in the queued group with a dependency-waiting phase until the predecessor reaches a terminal state

### Requirement: Running-start timestamp written only on real running entry

The system MUST write the running-start timestamp (`taskStartedAtMap`) only after a task is confirmed to enter the running group (`activeTaskIds` addition). Tasks that are demoted back to queued (dependency wait, same-lane lease contention, or ghost demote) MUST NOT persist a running-start timestamp. The inter-inference-gap buffering phase (`waitInterInferenceGapIfNeeded`) MAY call `taskStarted` with a buffering phase label so the card appears in the running group with the buffer文案, and the timestamp written at that point is treated as the start of the running duration (buffering is part of the running duration).

#### Scenario: On-device task waits for cloud lane-occupying lease

- **WHEN** an on-device task is dequeued but the on-device lane lease is contended (for example the cloud lane is occupied and the on-device task must wait for its own lane to clear a prior on-device task)
- **THEN** the task MUST NOT have a `taskStartedAtMap` entry while it is waiting
- **AND** the historical `durationMs` recorded at completion MUST NOT include the queue-wait interval before the buffering phase began

#### Scenario: Buffering phase is included in running duration

- **WHEN** an on-device task enters the 3-second inter-inference-gap buffering phase and then proceeds to real generation
- **THEN** the card MUST appear in the running group with the buffering文案 during the 3 seconds
- **AND** the `taskStartedAtMap` timestamp written at buffering entry MUST be used as the running-start for `durationMs`
- **AND** the 3-second buffer interval MUST be included in `durationMs`

### Requirement: Per-item duration excludes queue wait, batch-card duration preserves lifecycle

Per-item foreground tasks (non-batch) MUST compute historical `durationMs` as `completedAt - taskStartedAtMap[taskId]` and MUST NOT fall back to `taskEnqueuedAtMap` when `taskStartedAtMap` is missing. Batch-card foreground tasks (batch history mode or `externalCoordinatorLifecycle = true`) MUST preserve the full batch lifecycle duration and MAY fall back to `taskEnqueuedAtMap[taskId]` when `taskStartedAtMap` is missing, because the batch worker does not call `taskStarted` per item.

#### Scenario: Per-item on-device task completion

- **WHEN** a per-item on-device task completes after real generation
- **THEN** the history `durationMs` MUST equal `completedAt - taskStartedAtMap[taskId]`
- **AND** MUST NOT include any interval before the buffering or running-start timestamp

#### Scenario: Batch-card task completion preserves lifecycle

- **WHEN** a batch-card foreground task completes or is stopped after partial progress
- **THEN** the history `durationMs` MAY use `taskEnqueuedAtMap[taskId]` as the start when `taskStartedAtMap[taskId]` is absent
- **AND** the recorded duration MUST reflect the full batch lifecycle including queue wait

### Requirement: Dual-lane cancel ordering

When a foreground task is cancelled while another lane has a running task, the system MUST release the cancelled task's lane lease before removing it from the running group, then must allow the next queued task on that lane to enter on a subsequent `taskStarted` pass. The cancel path MUST NOT demote or evict the running task on the other lane.

#### Scenario: Cancel on-device task while cloud task runs

- **WHEN** an on-device foreground task is cancelled while a cloud foreground task is running
- **THEN** the on-device lane lease MUST be released first
- **AND** the on-device task MUST be removed from the running group after lease release
- **AND** the cloud running task MUST remain unaffected in the running group
- **AND** the next queued on-device task MUST be eligible to enter on the next `taskStarted` pass

### Requirement: Background-tasks-paused signal reflects real running only

The on-device executor MUST set `backgroundTasksPaused = true` only after the foreground lease for the on-device lane has been acquired, not at task dequeue time. The `backgroundTasksPaused = false` release timing in the executor finally block MUST remain unchanged. This prevents a dequeued-but-waiting task from emitting a false pause signal to pre-vectorization.

#### Scenario: On-device task dequeued but waiting for lease

- **WHEN** an on-device task is dequeued and waits for the on-device lane lease (because a prior on-device task still holds it)
- **THEN** `backgroundTasksPaused` MUST NOT be set to true during the wait
- **AND** pre-vectorization MUST NOT be paused solely because the on-device task was dequeued

#### Scenario: On-device lease acquired

- **WHEN** the on-device task acquires the on-device lane lease and is about to begin real generation
- **THEN** `backgroundTasksPaused` MUST be set to true
- **AND** pre-vectorization blocking evaluation MUST see the on-device task as running

### Requirement: Three-layer inference orchestration architecture

The inference task orchestration system MUST be organized into three layers with strict responsibility boundaries. Layer 1 (execution) MUST contain only execution blocks (`OnDeviceInferenceExecutor`, `CloudInferenceExecutor`) and MUST NOT hold queue state, leases, or history. Layer 2 (scheduling and state) MUST contain `InferenceLeaseRegistry` (dual-lane leases) and `InferenceTaskStateManager` (queue state, state machine, dependency chain, ghost demote) and MUST NOT write history or invoke Layer 1 executors directly. Layer 3 (history) MUST contain `InferenceDurationTracker` (timestamps) and `InferenceHistoryRecorder` (history writes) and MUST only observe Layer 2 events. Business consumers (`LlmTaskRouter`, `PreVecScheduler`, `PreVecWorkBlockers`, `ForegroundWorkResumeRegistry`) MUST consume Layer 2 and Layer 3 services.

#### Scenario: Layer 1 does not hold orchestration state

- **WHEN** an on-device executor runs a generation block
- **THEN** the executor MUST acquire the lease via `InferenceLeaseRegistry` and report state via `InferenceTaskStateManager`
- **AND** the executor MUST NOT maintain its own queue state, lease state, or history records

#### Scenario: Layer 2 does not write history

- **WHEN** `InferenceTaskStateManager` transitions a task to a terminal state
- **THEN** the state manager MUST emit an event consumed by `InferenceHistoryRecorder`
- **AND** the state manager MUST NOT write history records directly

#### Scenario: Layer 3 only observes state events

- **WHEN** a task completes, fails, or is cancelled
- **THEN** `InferenceHistoryRecorder` MUST write the history record based on the event from Layer 2
- **AND** `InferenceDurationTracker` MUST compute `durationMs` from `taskStartedAtMap` (or `taskEnqueuedAtMap` for batch-card) and the completion timestamp
- **AND** neither Layer 3 component MUST mutate queue state or lease state

### Requirement: Dependency chain mechanisms preserved across layer split

The dependency chain mechanisms (predecessor ordering, dependency-waiting demote from running, dependents release on predecessor removal, home-inbox dependency chain enqueue, dependency-waiting state detection, forced dependency wait, and `taskStarted` dependency退回) MUST be preserved verbatim in `InferenceTaskStateManager`. After a dependency is released, the dependent task MUST re-enter the queue according to the dependency predecessor topology and queue order, and MUST NOT be granted a lease immediately bypassing the queue.

#### Scenario: Dependency released task re-enters queue in order

- **WHEN** a predecessor task reaches a terminal state and a dependent task is released
- **THEN** `ForegroundWorkResumeRegistry` MUST notify the corresponding scheduler
- **AND** the dependent task MUST re-enter the queued group according to the queue order
- **AND** the dependent task MUST NOT be granted a lease before its queue turn arrives via `taskStarted`

#### Scenario: Dependency-waiting state takes precedence over lane mutual exclusion

- **WHEN** a task with an unsatisfied dependency is dequeued and would otherwise be eligible for a lane lease
- **THEN** `taskStarted` MUST demote the task back to queued with a dependency-waiting phase
- **AND** the task MUST NOT acquire a lane lease until the dependency is released
