## ADDED Requirements

### Requirement: Configuration export includes heap merge and ignore rules

Personal configuration export and import MUST include inbox-triage user merge rules and ignored surge topic names. Import MUST apply them through the same store conversion engine as cold-start upgrade. Missing keys on an old package MUST mean empty rules, not a failed import.

#### Scenario: Old package without merge keys still imports

- **WHEN** the user imports a 14904 package that has no merge or ignore keys
- **THEN** import MUST succeed
- **AND** merge and ignore rule sets MUST be empty
