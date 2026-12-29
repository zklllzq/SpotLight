## ADDED Requirements

### Requirement: Three-layer component taxonomy

The codebase SHALL organize UI components into exactly three layers: `ui/unified` (visual/interaction infrastructure), `ui/business` (cross-screen business UI), and screen-local components under `ui/screens`.

#### Scenario: Unified layer has no data imports

- **WHEN** a file resides under `ui/unified`
- **THEN** it MUST NOT import `com.xmankevin.lightspot.data.*` or subscribe to `AppContainer` data stores

#### Scenario: Business layer may use domain models

- **WHEN** a file resides under `ui/business`
- **THEN** it MAY import domain/data models and render business UI but MUST NOT implement GlobalPanel shell infrastructure

### Requirement: No components package re-export

The project MUST NOT retain a compatibility re-export layer under `ui/components` after migration completes.

#### Scenario: Import paths updated

- **WHEN** migration is complete
- **THEN** all references MUST use `ui.unified` or `ui.business` packages and `ui/components` production sources MUST be removed

### Requirement: Full components migration inventory

All 61 Kotlin source files previously under `ui/components` MUST be migrated and classified per the change design inventory table.

#### Scenario: Migration completeness check

- **WHEN** implementation is finished
- **THEN** zero production `.kt` files remain in `app/src/main/java/com/xmankevin/lightspot/ui/components/`

### Requirement: Cursor rules reflect taxonomy

The project MUST update `unified-components.mdc` and `code-standards.mdc` to document the three-layer taxonomy and remove the SummaryCard visual exception.

#### Scenario: Developer reads unified-components rule

- **WHEN** a developer reads `unified-components.mdc`
- **THEN** they MUST find unified vs business separation rules and MUST NOT find SummaryCard listed as a Material Card exception
