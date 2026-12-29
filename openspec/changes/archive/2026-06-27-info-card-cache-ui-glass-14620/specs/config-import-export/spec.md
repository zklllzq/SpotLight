## ADDED Requirements

### Requirement: Post-import feed cover refresh

After a successful configuration import that includes image cache data, the app MUST refresh feed cover coordination state so imported pixels display without requiring redundant network downloads.

#### Scenario: Import completes with image_cache_data

- **WHEN** configuration import finishes successfully and includes `image_cache_data` entries used by visible feed cards
- **THEN** the app MUST notify feed cover coordination to bump load generations for affected URLs
- **AND** feed cards MUST display imported covers without requiring a full manual app restart
