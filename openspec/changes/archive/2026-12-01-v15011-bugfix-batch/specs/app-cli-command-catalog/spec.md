## ADDED Requirements

### Requirement: Model Zip import surface label stays catalog-synced

When the settings import control label for on-device model Zip packages changes, the CLI product surface label for the matching settings command MUST use the same user-facing wording. Command ids MUST NOT change.

#### Scenario: Import label sync

- **WHEN** the Model slot import button label names importing a model Zip package
- **THEN** the corresponding CLI surface label MUST match that wording
- **AND** the command id MUST remain unchanged
