## Purpose

Summary card button states distinguish queue waiting from active generation, reusing the unified hourglass spin used by pull-refresh waiting.

## ADDED Requirements

### Requirement: Queued summary shows waiting for prior task

When a summary task is queued and has not obtained the generation lease, the summary card MUST show waiting copy for prior tasks and MUST show a rotating hourglass from the unified icon store using the shared pull-refresh spin degrees. It MUST NOT show generating copy or the capsule circular progress for that waiting state. When generation has started, the card MAY show generating copy.

#### Scenario: Queued is waiting not generating

- **WHEN** daily, weekly, or favorite summary is queued without an active generation lease
- **THEN** the button MUST show waiting-for-prior-task wording
- **AND** MUST use the unified hourglass with shared spin degrees
- **AND** MUST NOT show generating wording for that waiting state
