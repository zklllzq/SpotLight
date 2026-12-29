## ADDED Requirements

### Requirement: Router stays a facade

`LlmTaskRouter` MUST only decide on-device vs cloud, prepare engines, and expose generate/invoke primitives. Capability pipelines MUST live in per-capability Runners. Cloud queueing MUST NOT live inside the Router class.

#### Scenario: New capability does not add Router methods

- **WHEN** a capability pipeline is added or moved
- **THEN** work MUST land in that capability's Runner
- **AND** the Router facade guard MUST forbid new capability entry methods

### Requirement: Characterization locks user paths

Before moving Router code, tests MUST lock user-perceivable paths (a capability run starts, queues, and finishes with the same visible task states), not only source-structure guards.

#### Scenario: Move does not change visible task states

- **WHEN** Router queue code is extracted
- **THEN** existing visible task phases for a cloud run MUST still match the pre-move characterization
