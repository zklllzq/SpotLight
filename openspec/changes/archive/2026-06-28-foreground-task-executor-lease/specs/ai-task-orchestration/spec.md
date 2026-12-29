## ADDED Requirements

### Requirement: Foreground execution lease before real work

The system MUST grant a foreground execution lease through `ForegroundTaskExecutor` before any foreground AI task performs cloud HTTP, on-device JNI generation, or coordinator phase updates that imply real execution.

#### Scenario: Batch AI insight holds one lease for the whole batch
- **WHEN** a batch AI insight worker runs multiple items under one task card
- **THEN** the worker MUST acquire the lease once for the batch task id
- **AND** the worker MUST release the lease only when the batch reaches a terminal state

#### Scenario: Cloud capability prompt does not bypass the lease
- **WHEN** a cloud capability runs with `reportToInferenceTaskList=false` inside an active batch or inference context
- **THEN** the request MUST still pass through the foreground executor or an enclosing `reportCloudTask` that calls `ensureTurnOrHeld`
- **AND** the system MUST NOT issue parallel cloud HTTP solely because the task is omitted from a per-item list card

### Requirement: Unified foreground mutual exclusion

Any non-background-batch foreground task MUST be mutually exclusive with other foreground tasks regardless of cloud or on-device backend label.

#### Scenario: Cloud daily summary waits for cloud AI insight batch lease
- **WHEN** a cloud daily summary is queued while a cloud AI insight batch holds the foreground lease
- **THEN** the daily summary MUST NOT start cloud HTTP until the lease is released
- **AND** the coordinator MUST NOT show the daily summary as generating before the lease is granted

## MODIFIED Requirements

### Requirement: Single orchestration authority for visible AI task order

Visible running and queued task order MUST be derived from the orchestration authority rather than from independent business-layer lifecycle calls. Real execution phases MUST NOT be published before the foreground execution lease is granted for that task id.

#### Scenario: Business layer registers a batch task
- **WHEN** a business ViewModel registers a batch AI task before execution
- **THEN** the coordinator MUST determine its visible group and phase from dependency and lane state
- **AND** the business layer MUST NOT force it into generating state prematurely
- **AND** the business layer MUST NOT call `taskStarted` before `ForegroundTaskExecutor` grants the lease

#### Scenario: Worker order differs from placeholder order
- **WHEN** the real worker picks a task whose placeholder was queued
- **THEN** the coordinator MUST reconcile the visible state without leaving stale running or queued duplicates
