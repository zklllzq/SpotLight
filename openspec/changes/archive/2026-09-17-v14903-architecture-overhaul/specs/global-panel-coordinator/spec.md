## ADDED Requirements

### Requirement: Panel stack has one owner

The panel stack (type, payload, dismiss) MUST be owned by the existing panel coordinator ViewModel. `GlobalPanelController` as a second owner MUST be removed. `ui/components` MAY keep only the panel shell and host.

#### Scenario: Opening a panel

- **WHEN** a Screen opens a tag-selection or info-selection panel
- **THEN** the coordinator ViewModel MUST own the stack
- **AND** panel body composables MUST live under `ui/business` and MUST NOT read `AppContainer`
