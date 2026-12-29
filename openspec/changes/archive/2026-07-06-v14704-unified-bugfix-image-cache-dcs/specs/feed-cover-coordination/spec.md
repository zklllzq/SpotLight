## ADDED Requirements

### Requirement: Feed cover single canonical Coil key

`FeedCoverCoordinator` and cover loaders MUST use one canonical cache key per cover URL with Referer retry policy. Dual Referer variant keys MUST NOT be written for new loads.

#### Scenario: Same URL across feed cards

- **WHEN** multiple feed cards display the same cover URL
- **THEN** coordinator MUST share load generation and repository entry under single key
