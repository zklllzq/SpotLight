## MODIFIED Requirements

### Requirement: Foreground continue mode is low impact but not fake running

When foreground continue pre-vectorization is enabled, the system MUST avoid interfering with foreground AI tasks and interaction while still proving whether work is progressing or waiting. Pre-vectorization blocking evaluation MUST have a single source of truth (`PreVecWorkBlockers`); the scheduler MUST NOT apply independent pending-count or queue-depth deferral checks in parallel with the blocker evaluation. When the foreground continue switch is ON, pre-vectorization MUST pause only when an on-device foreground task is actually running (holding the on-device lane lease). Pre-vectorization MUST NOT pause merely because an on-device task is queued while a cloud task is running, and MUST NOT pause merely because the on-device executor dequeued a task that has not yet acquired its lease.

#### Scenario: Foreground work blocks concession mode

- **WHEN** an on-device foreground task is running (holding the on-device lane lease) and foreground continue is enabled
- **THEN** pre-vectorization MUST show a waiting or yielding state
- **AND** it MUST NOT remain in a generic running state with no progress reason

#### Scenario: On-device running with cloud running pauses pre-vectorization

- **WHEN** an on-device foreground task is running and a cloud foreground task is also running
- **THEN** pre-vectorization MUST pause because the on-device task is running
- **AND** the cloud running state MUST NOT change the pause decision

#### Scenario: On-device running with cloud queued pauses pre-vectorization

- **WHEN** an on-device foreground task is running and a cloud foreground task is queued (not yet running)
- **THEN** pre-vectorization MUST pause because the on-device task is running
- **AND** the queued cloud task MUST NOT affect the pause decision

#### Scenario: Cloud running with on-device queued does not pause pre-vectorization

- **WHEN** a cloud foreground task is running and an on-device foreground task is queued but not running (no on-device lane lease held)
- **THEN** pre-vectorization MUST NOT pause due to the on-device task
- **AND** pre-vectorization MAY proceed in concession mode if no other blocker applies

#### Scenario: No blockers in concession mode

- **WHEN** foreground continue is enabled and there are no running on-device foreground tasks, no UI protection, no mutex, and no native blockers
- **THEN** pre-vectorization MUST attempt bounded encode progress
- **AND** a watchdog or progress marker MUST be able to verify the attempt

## ADDED Requirements

### Requirement: Pre-vectorization blocking has a single source of truth

The pre-vectorization scheduler MUST delegate all blocking decisions to `PreVecWorkBlockers` and MUST NOT apply independent pending-count, queue-depth, or dequeue-signal deferral checks alongside the blocker evaluation. The on-device executor's `backgroundTasksPaused` signal MUST be set only after the on-device lane lease is acquired, so that `PreVecWorkBlockers` observes a task as running only when it is truly running.

#### Scenario: Scheduler does not duplicate blocker logic

- **WHEN** the pre-vectorization scheduler decides whether to defer a pre-vectorization batch
- **THEN** the scheduler MUST consult `PreVecWorkBlockers` as the sole blocking authority
- **AND** MUST NOT independently check `pendingCount > 0` or queue depth to defer

#### Scenario: Dequeued-but-waiting on-device task does not trigger pause

- **WHEN** an on-device task is dequeued but has not yet acquired the on-device lane lease
- **THEN** `PreVecWorkBlockers` MUST NOT observe the task as running
- **AND** pre-vectorization MUST NOT pause solely because the on-device executor dequeued the task
