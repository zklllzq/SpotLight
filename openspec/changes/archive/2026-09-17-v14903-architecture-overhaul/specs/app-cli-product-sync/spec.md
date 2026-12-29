## ADDED Requirements

### Requirement: Each stage ships catalog with the UI

If a stage changes a control the user can tap, that stage MUST update the command catalog, portrait and landscape chains, and agent guide in the same delivery. A later stage MUST NOT be used to backfill missing commands for an already-merged stage.

#### Scenario: Navigation owner lands with catalog

- **WHEN** the navigation owner replaces Activity rememberSaveable tab state
- **THEN** tab and back commands MUST still hit the same user-visible chains
- **AND** the catalog sync guard MUST stay green in that stage
