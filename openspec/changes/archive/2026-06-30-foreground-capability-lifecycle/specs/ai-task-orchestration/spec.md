## ADDED Requirements

### Requirement: AI capability disable and re-enable foreground lifecycle

When an AI capability model choice transitions to or from `disabled`, the system MUST route foreground work through `ForegroundCapabilityLifecycle` rather than evicting batch tasks with bare `taskCancelled` that purges terminal snapshots.

#### Scenario: Disable batch capability while worker is running
- **WHEN** a batch foreground task (AI insight, inbox triage, or AI profile) is running and the user sets the corresponding capability to `disabled`
- **THEN** the matching `ForegroundWorkResumeProvider` MUST stop the batch via `stopForCapabilityDisabled`
- **AND** the system MUST preserve a work terminal snapshot and write partial batch history when progress exists
- **AND** the coordinator MUST NOT call bare `taskCancelled` on the running batch card before terminal completion

#### Scenario: Disable per-item capability tasks
- **WHEN** a non-batch foreground task type maps to a disabled capability
- **THEN** the coordinator MAY evict only per-item tasks via `evictPerItemTasksForDisabledCapability`
- **AND** batch slot task types MUST NOT be evicted through the per-item path

#### Scenario: Re-enable AI article quick read
- **WHEN** `ARTICLE_QUICK_READ` transitions from `disabled` to an enabled model choice
- **THEN** the system MUST purge capability-disabled insight stubs from local cache
- **AND** MUST mark batch reschedule pending and invoke `resumeAfterCapabilityReEnabled` on the AI insight provider
- **AND** MUST NOT leave `userStopRequested` set from the disable path

#### Scenario: Capability-disabled insight stubs are not reusable
- **WHEN** `listPendingInsightGenerationItems` evaluates an article with a cached insight whose staleness is capability-disabled
- **THEN** the item MUST remain a pending generation candidate
- **AND** MUST NOT be counted as reusable existing insight

#### Scenario: Enqueue gate blocks disabled capabilities
- **WHEN** a foreground task is enqueued while its mapped capability is `disabled`
- **THEN** `taskEnqueued` MUST reject the task
- **AND** dependency chains MUST filter disabled tasks and rewire remaining predecessors
