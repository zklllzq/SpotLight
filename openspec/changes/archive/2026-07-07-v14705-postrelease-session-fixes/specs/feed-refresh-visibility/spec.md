## ADDED Requirements

### Requirement: Deferred feed flush runs downstream refresh side effects

When a pending feed refresh is applied to visible UI state after cold-start stable window or UI protection clears, the system MUST run the same downstream side effects that a non-deferred refresh would run, including pre-vectorization scheduling and inbox triage bump when candidates exist.

#### Scenario: Pending flush after stable window

- **WHEN** `pendingFeedRefreshItems` is applied to `feed.items` after deferral
- **THEN** the app MUST invoke post-refresh heavy IO (including pre-vectorization for eligible items)
- **AND** MUST attempt inbox triage bump when triage candidates are non-empty
- **AND** MUST notify feed cover refresh coordination

#### Scenario: User filter switch applies pending refresh

- **WHEN** the user switches filter to ALL and deferred refresh items are applied
- **THEN** the same downstream side effects MUST run as in the stable-window flush path
