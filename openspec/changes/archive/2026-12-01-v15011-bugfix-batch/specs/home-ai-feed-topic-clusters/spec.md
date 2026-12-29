## ADDED Requirements

### Requirement: Enqueue claim is memory-only; durable key only after successful persist

Claiming a candidate key at enqueue MUST update only the in-memory auto-bump claim used to prevent duplicate enqueue. It MUST NOT write the durable last-triaged candidate key. The durable key MUST be written only after that run successfully persists inbox heaps or the home display snapshot for the candidate set.

#### Scenario: Enqueue does not durable-claim

- **WHEN** inbox triage enqueue succeeds and claims the candidate key
- **THEN** the in-memory last auto-bump key MAY equal that candidate key
- **AND** the durable last-triaged candidate key MUST NOT be written solely because of that enqueue claim

#### Scenario: Durable key after persist

- **WHEN** the run successfully persists heaps or the home display snapshot for the candidate set
- **THEN** the durable last-triaged candidate key MUST be set to that candidate key

### Requirement: Cancel incomplete triage releases memory claim

When the user cancels an inbox triage run that has a memory claim but has not successfully persisted for that key, the system MUST unclaim the memory claim (and roll back a durable key that was written only by the old enqueue-claim bug) so the same key MAY auto-bump again. When durable completion for that key already reflects successful persist, cancel MUST NOT clear that durable key.

#### Scenario: Cancel before success unclaims

- **WHEN** triage has a memory claim and has not successfully persisted for that key
- **AND** the user cancels triage
- **THEN** the system MUST clear the memory claim
- **AND** a later refresh with the same candidate key MUST be allowed to auto-bump again

#### Scenario: Cancel after successful persist keeps durable key

- **WHEN** durable last-triaged key was written after successful persist for that candidate key
- **AND** the user cancels related UI or leftover work
- **THEN** the system MUST NOT clear that durable key solely because of that cancel
