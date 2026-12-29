## ADDED Requirements

### Requirement: Foreground queue structure deduplicates task ids

The foreground queue structure binding (`toForegroundStructure`) MUST guarantee that a task id appears in at most one of the running or queued id lists. Running ids MUST be deduplicated, and queued ids MUST be filtered to remove any id that already appears in the running ids before deduplication. This is the UI-side defense against `LazyColumn` key duplication crashes when a race between state layers leaks the same id into both groups.

#### Scenario: Running and queued do not share ids

- **WHEN** the queue state contains the same task id in both `runningTasks` and `queuedTasks` due to a race
- **THEN** `toForegroundStructure` MUST NOT include that id in `queuedTaskIds`
- **AND** `runningTaskIds` MUST be deduplicated
- **AND** `queuedTaskIds` MUST be deduplicated after removing any id present in `runningTaskIds`

#### Scenario: LazyColumn keys remain unique

- **WHEN** the UI renders the foreground queue structure as a `LazyColumn` keyed by `inf_fg_$taskId`
- **THEN** no two items in the column MUST share the same key
- **AND** the binding MUST NOT throw `IllegalArgumentException: Key was already used`
