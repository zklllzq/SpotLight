## ADDED Requirements

### Requirement: Home feed filter motion matches inference task list policy

Home feed card list filter transitions MUST use the same motion timing as inference task list: 320ms fade+placement for newly entering items, 520ms placement-only for group moves. This requirement cross-references `feed-refresh-visibility` stable key policy.

#### Scenario: Motion spec parity

- **WHEN** feed filter animation runs
- **THEN** new enter duration MUST be 320ms
- **AND** reposition duration MUST be 520ms
- **AND** MUST match `InferenceTaskListItemAnimations` policy constants
