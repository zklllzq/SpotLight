## ADDED Requirements

### Requirement: Batch requeue after empty worker abort triggers immediate reschedule

When a foreground batch worker exits without producing a terminal outcome (empty abort, no-success skip, or stale generation), the coordinator MUST re-queue the batch task and immediately notify the background scheduler to resume scheduling. The re-queue MUST NOT rely on an external trigger (such as a model-load-end event or UI interaction) to resume scheduling, because such triggers may be delayed or absent, causing a multi-second empty window where the task sits in the queued group with no progress.

#### Scenario: Empty worker abort resumes scheduling immediately

- **WHEN** a foreground batch worker exits with an empty-abort or no-success outcome and `requeueForegroundBatchAfterEmptyWorkerAbort` re-queues the task
- **THEN** the coordinator MUST invoke the background work state notifier with a reason such as `batch-requeue-after-empty-abort` immediately after the re-queue state update
- **AND** the background scheduler MUST resume scheduling without waiting for an external trigger

#### Scenario: Requeue does not wait for model-load-end

- **WHEN** a batch worker exits during or after an on-device LLM model load and the task is re-queued
- **THEN** the reschedule MUST NOT depend on the `main-llm-load-end` event
- **AND** the task MUST be considered for the next scheduling pass immediately

### Requirement: Foreground task enqueue guards against duplicate task ids

The foreground enqueue operation MUST reject a task whose id already exists in either the running group or the queued group. A duplicate enqueue MUST be silently dropped (returning the unchanged state) and logged as a warning, so that a race between batch registration and re-queue does not produce the same task id in both groups. This guard is the root-cause defense against UI `LazyColumn` key duplication crashes.

#### Scenario: Duplicate running id is dropped

- **WHEN** a foreground task is enqueued and its task id already exists in `runningTasks`
- **THEN** the enqueue MUST return the state unchanged
- **AND** a warning MUST be logged identifying the duplicate task id and that it was already running

#### Scenario: Duplicate queued id is dropped

- **WHEN** a foreground task is enqueued and its task id already exists in `queuedTasks`
- **THEN** the enqueue MUST return the state unchanged
- **AND** a warning MUST be logged identifying the duplicate task id and that it was already queued
