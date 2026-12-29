## ADDED Requirements

### Requirement: Activity-scoped panel coordinator

GlobalPanel data subscriptions MUST be owned by an Activity-scoped `PanelCoordinator` (or equivalent ViewModel), not by Composable panel content.

#### Scenario: Info selection panel opens

- **WHEN** the user opens the info selection GlobalPanel
- **THEN** `PanelCoordinator` MUST supply feed items, insight maps, and not-interested filters as immutable UI state to panel content

#### Scenario: Panel content remains pure

- **WHEN** `InfoSelectionPanelContent`, `AiInsightScopePanelContent`, or `HiddenTagsPanelContent` composes
- **THEN** it MUST NOT call `AppContainer` or collect DataStore flows directly

### Requirement: Screen ViewModels emit panel intents only

Screens that open GlobalPanels MUST delegate data loading to `PanelCoordinator` and MUST only emit open/confirm/cancel intents with arguments.

#### Scenario: Home opens info selection

- **WHEN** HomeScreen requests info selection panel
- **THEN** it MUST call coordinator APIs with selection mode parameters and MUST NOT subscribe to `feedRepository.cachedItemsFlow` for panel data

### Requirement: Hidden tags auto-dismiss preserved

When hidden tags become empty after being non-empty, the panel MUST auto-dismiss with equivalent behavior to pre-migration.

#### Scenario: Last hidden tag restored

- **WHEN** the user un-hides the last hidden tag
- **THEN** the hidden tags panel MUST dismiss automatically
