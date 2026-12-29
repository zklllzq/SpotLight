## ADDED Requirements

### Requirement: Feed refresh success has separated visibility stages

Feed refresh MUST distinguish network refresh success, cache update success, and visible list update success.

#### Scenario: Network succeeds before visible update
- **WHEN** feed network refresh and cache merge succeed but visible list replacement is deferred
- **THEN** the app MUST NOT imply that the visible list already contains the refreshed content
- **AND** the pending visible update MUST be tracked until applied or intentionally skipped

#### Scenario: Visible list update completes
- **WHEN** refreshed items are applied to the home feed state
- **THEN** the app MUST mark the visible list update as completed
- **AND** downstream tasks that depend on visible feed items MAY run from the updated list

### Requirement: Cold-start stable window does not delay network fetch

Cold-start feed stable windows MUST NOT delay background feed network fetch; they MAY only delay full visible list replacement.

#### Scenario: Warm cache cold start
- **WHEN** the app starts with a warm feed cache and auto refresh is due
- **THEN** the network refresh MUST be allowed to start without waiting for the full stable-window duration
- **AND** only full visible list replacement MAY be deferred

#### Scenario: Stable window ends with pending items
- **WHEN** the stable window ends and pending refreshed items exist
- **THEN** the pending visible list update MUST be flushed promptly unless another explicit UI protection window is active

### Requirement: Feed unchanged detection includes important field changes

Feed refresh MUST NOT treat incoming items as unchanged solely because link sets are equal when important visible fields changed.

#### Scenario: Same links with changed visible fields
- **WHEN** refreshed feed items have the same link set but changed title, description, primary cover, cover list, publish date, source, or ordering
- **THEN** the refresh MUST be considered visibly changed
- **AND** the home feed list MUST update or queue a visible update according to the stable-window policy

#### Scenario: Same links with no visible changes
- **WHEN** refreshed feed items have the same link set and no important visible-field or ordering changes
- **THEN** the refresh MAY complete without replacing the visible list

### Requirement: Refresh completion triggers pending flush attempts

Feed refresh completion MUST actively attempt to flush pending visible updates instead of relying only on later flow emissions.

#### Scenario: Refresh completes during protection window
- **WHEN** refresh completes while visible replacement is deferred by stable window or UI protection
- **THEN** the pending update MUST be stored
- **AND** a flush attempt MUST run when each blocking window clears

#### Scenario: Protection already cleared
- **WHEN** refresh completes and no stable window or UI protection is active
- **THEN** the visible list update MUST be applied promptly
