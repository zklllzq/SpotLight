## ADDED Requirements

### Requirement: Unified AI task display states

The system MUST represent foreground AI task display state with distinct states for dependency waiting, resource queueing, preparation, real execution, success, partial success, failure, and cancellation.

#### Scenario: Dependency wait is not shown as running
- **WHEN** an AI task is registered before its business dependency is satisfied
- **THEN** the task MUST be represented as waiting for dependency or queued
- **AND** the task MUST NOT be represented as real execution or generating

#### Scenario: Real execution starts only when worker or request starts
- **WHEN** a cloud request, on-device generate, or embedding encode actually starts
- **THEN** the coordinator MAY move the task to real execution
- **AND** the displayed phase MUST reflect the active execution step

### Requirement: AI triage priority over AI insight

AI inbox triage MUST have business priority over batch AI insight across cloud, on-device, and hybrid backend combinations.

#### Scenario: AI insight waits for active AI triage
- **WHEN** AI insight is scheduled while AI triage is running or queued
- **THEN** AI insight MUST wait for the AI triage dependency
- **AND** AI insight MUST NOT start item generation before AI triage reaches a terminal state

#### Scenario: Cross backend dependency is honored
- **WHEN** AI triage uses one backend lane and AI insight uses another backend lane
- **THEN** AI insight MUST still wait for AI triage
- **AND** backend lane independence MUST NOT bypass the business dependency

### Requirement: Dependency terminal policy

The system MUST define how dependent AI insight proceeds after AI triage succeeds, partially succeeds, fails, times out, or is cancelled.

#### Scenario: AI triage succeeds
- **WHEN** AI triage succeeds with bucket results
- **THEN** AI insight MUST filter or continue using the completed triage result

#### Scenario: AI triage fails or is cancelled
- **WHEN** AI triage reaches failed, timed out, or cancelled state
- **THEN** AI insight MUST leave dependency wait via a deterministic policy
- **AND** the policy MUST be visible in task state, logs, or history

### Requirement: Single orchestration authority for visible AI task order

Visible running and queued task order MUST be derived from the orchestration authority rather than from independent business-layer lifecycle calls.

#### Scenario: Business layer registers a batch task
- **WHEN** a business ViewModel registers a batch AI task before execution
- **THEN** the coordinator MUST determine its visible group and phase from dependency and lane state
- **AND** the business layer MUST NOT force it into generating state prematurely

#### Scenario: Worker order differs from placeholder order
- **WHEN** the real worker picks a task whose placeholder was queued
- **THEN** the coordinator MUST reconcile the visible state without leaving stale running or queued duplicates
