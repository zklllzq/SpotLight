## MODIFIED Requirements

### Requirement: No components package re-export

After this overhaul, `ui/components` MAY contain only the unified panel shell and host. It MUST NOT keep business panel bodies or a compatibility re-export of the old components package.

#### Scenario: Import paths updated

- **WHEN** panel-owner migration is finished
- **THEN** business panel content MUST live under `ui/business`
- **AND** production sources under `ui/components` MUST be only the panel shell/host
