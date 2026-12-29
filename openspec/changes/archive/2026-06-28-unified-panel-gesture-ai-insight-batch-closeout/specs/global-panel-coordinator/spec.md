## ADDED Requirements

### Requirement: AI insight scope panel receives read state from coordinator

When the AI insight scope panel lists feed items, read styling MUST use coordinator-supplied read links consistent with the home feed.

#### Scenario: Open AI insight scope panel

- **WHEN** the user opens the AI insight scope selection panel
- **THEN** items already read on the home feed MUST render with read styling
- **AND** panel content MUST NOT subscribe to read state independently of PanelCoordinator
