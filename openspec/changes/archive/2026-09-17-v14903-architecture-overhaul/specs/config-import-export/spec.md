## ADDED Requirements

### Requirement: Import dispatches on schema version

Import MUST dispatch adapters using the exported schema version. Unknown store ids MUST be skipped and the UI MUST report how many items were skipped. Old zip fixtures MUST keep importing.

#### Scenario: Unknown store id

- **WHEN** a config zip contains a store id the current app does not know
- **THEN** import MUST skip that store
- **AND** the user MUST see a skipped-count message
- **AND** known stores MUST still apply
