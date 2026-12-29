## ADDED Requirements

### Requirement: Dual running cards for cloud and on-device lanes

The inference task list MUST display all currently running foreground tasks concurrently. When both the cloud lane and the on-device lane have a running foreground task, the list MUST show two running cards at the same time in the running group. The list MUST NOT collapse dual running tasks into a single card or hide one lane's running task behind the other. The `currentTask` single-running assumption MAY be retained for primary-task semantics but MUST NOT be used to filter the running group display.

#### Scenario: Cloud and on-device running simultaneously

- **WHEN** a cloud or cloud-hybrid foreground task and an on-device foreground task are both in the running group
- **THEN** the inference task list MUST render both cards in the running group at the same time
- **AND** neither card MUST be hidden or collapsed

#### Scenario: Single running task remains unchanged

- **WHEN** only one foreground task is running on either lane
- **THEN** the inference task list MUST render that single running card as before
- **AND** the scroll policy MUST NOT reserve space for a second running card

#### Scenario: Running group scroll policy accommodates dual cards

- **WHEN** the running group contains two running cards and the queued group also has cards
- **THEN** `InferenceTaskListScrollPolicy` MUST keep both running cards visible without auto-scrolling one off-screen
- **AND** the queued group MUST remain accessible below the running group

### Requirement: Queue wait duration not displayed

The inference task list and inference task history MUST NOT display a queue wait duration field for any task. The historical `durationMs` shown to the user MUST reflect the running duration (per-item: from running-start timestamp including buffering; batch-card: full batch lifecycle) and MUST NOT show a separate queue-wait interval.

#### Scenario: Running card does not show queue wait

- **WHEN** a task card is displayed in the running or queued group
- **THEN** the card MUST NOT render a queue-wait duration field
- **AND** the card MAY show a running elapsed time computed from the running-start timestamp

#### Scenario: History card does not show queue wait

- **WHEN** a completed task record is shown in the history group
- **THEN** the history card MUST show only the total `durationMs` (running duration for per-item, lifecycle for batch-card)
- **AND** MUST NOT show a separate queue-wait duration field
