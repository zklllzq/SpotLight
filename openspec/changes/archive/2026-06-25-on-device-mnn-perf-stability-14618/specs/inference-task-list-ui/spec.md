# inference-task-list-ui — delta (1.4.6.18)

## ADDED Requirements

### Requirement: Pending retry section without reason filter chips

The inference task list MUST NOT show a horizontal row of retry-reason filter chips inside the pending-retry section.

#### Scenario: Pending retry tasks visible

- **WHEN** the user opens the inference task list with interrupted (pending retry) tasks
- **THEN** the pending-retry section MUST show section label and task cards only
- **AND** MUST NOT show `RetryReasonFilter` chip row below the section header

#### Scenario: Top bar pending retry filter retained

- **WHEN** the user selects「待重试」in the top status filter
- **THEN** only pending-retry tasks MUST be shown (existing behavior unchanged)
