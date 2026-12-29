## ADDED Requirements

### Requirement: TopBar dual source roles in GlassSampleSession

The system SHALL register two `GlassSampleRole` entries for the top bar: `TopBarList` (the list-area source, consumed by the top bar bar) and `MenuSample` (the outer source covering list + bar overlay + secondary row, consumed by menu overlay). `TopBarSecondaryRowHazeCapture` SHALL be part of the MenuSample role registration so that menu overlay samples include the filter chip row.

#### Scenario: Menu overlay samples filter row

- **WHEN** a UnifiedMenu opens over a top bar with a secondary filter row
- **THEN** the MenuSample role handle SHALL include the secondary row content
- **AND** the menu backdrop blur SHALL show the filter row, not only the list body

#### Scenario: Top bar bar samples list not menu sample

- **WHEN** the UnifiedTopBar bar resolves blur via the session
- **THEN** it SHALL receive the TopBarList role handle, not the MenuSample handle
- **AND** self-sampling (bar sampling the source it registers) SHALL be blocked
