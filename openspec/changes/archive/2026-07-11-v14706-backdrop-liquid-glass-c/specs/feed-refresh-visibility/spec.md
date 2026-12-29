## ADDED Requirements

### Requirement: UI warmup prefers warmed snapshot over cold bootstrap

`ensureFeedCacheWarmedForUi` MUST prefer the latest `warmedSnapshot` over a stale `coldStartBootstrapResult` so disk-refreshed items can reach the home list in the same session.

#### Scenario: Refresh writes disk then UI hydrates same session

- **WHEN** feed refresh persists new items to disk and warmup publishes a warmed snapshot
- **THEN** subsequent UI warmup MUST NOT permanently prefer an older bootstrap snapshot
- **AND** the visible list MAY update in the same cold-start session without requiring a second process start

### Requirement: Deferred visible update must not mark lastLoaded early

When visible feed replacement is deferred, the app MUST NOT advance `lastLoadedFeedCacheSignature` / revision as if the UI already hydrated. Tracking signatures MUST update only after the visible list actually applies the refresh (or an intentional skip).

#### Scenario: Defer does not skip later loadFromCacheOnly

- **WHEN** a refresh is deferred during the cold-start stable window
- **THEN** the app MUST NOT mark lastLoaded as already matching the new disk signature before UI apply
- **AND** a later `loadFromCacheOnly` / flush path MUST still be able to hydrate the visible list
