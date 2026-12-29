## ADDED Requirements

### Requirement: Dependency-waiting AI insight appears in queued group

Batch AI insight that is waiting for AI inbox triage MUST appear in the queued group, not the running group.

#### Scenario: AI insight waits for triage
- **WHEN** batch AI insight is registered while AI inbox triage is running or queued
- **THEN** the inference task list MUST show the AI insight card in the queued group
- **AND** the card MUST NOT show a generating phase such as `生成中 0/N`

#### Scenario: Dependency clears
- **WHEN** AI inbox triage reaches a terminal state and AI insight begins real generation
- **THEN** the AI insight card MAY move to the running group
- **AND** the phase MUST reflect actual generation progress

### Requirement: Queued dependency reason is visible

The inference task list MUST make dependency waiting distinguishable from ordinary resource queueing.

#### Scenario: Waiting for AI triage
- **WHEN** AI insight is queued because it is waiting for AI inbox triage
- **THEN** the card MUST expose a dependency reason such as waiting for AI triage
- **AND** the queue order MUST keep AI triage ahead of AI insight

#### Scenario: Waiting for backend resource
- **WHEN** a task is queued only because the cloud or on-device lane is occupied
- **THEN** the card MUST use a resource queueing phase distinct from dependency waiting

### Requirement: Cancelling queued AI insight does not cancel AI triage

Cancelling an AI insight task that is waiting for AI triage MUST cancel only the AI insight batch and MUST NOT cancel the AI triage task.

#### Scenario: User cancels waiting AI insight
- **WHEN** the user cancels AI insight while it is waiting for AI triage
- **THEN** the AI insight card MUST leave the active queue
- **AND** AI triage MUST continue unaffected

### Requirement: AI insight history records only terminal batch outcomes

AI insight MUST write history only for terminal batch outcomes, not for dependency-waiting registration.

#### Scenario: AI insight waits but is cancelled
- **WHEN** AI insight is registered, waits for AI triage, and is then cancelled before generation
- **THEN** history MUST record a cancellation only if existing history policy records cancelled active tasks
- **AND** it MUST NOT record a successful AI insight batch

#### Scenario: AI insight completes after waiting
- **WHEN** AI insight starts after AI triage and completes some or all items
- **THEN** history MUST reflect the actual completed, partial, failed, or cancelled batch outcome
