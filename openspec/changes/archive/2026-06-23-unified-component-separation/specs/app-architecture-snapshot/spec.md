## MODIFIED Requirements

### Requirement: Architecture snapshot documented

This change MUST include an architecture snapshot in the change design artifact describing **UI component layering** (unified / business / screen-local), GlobalPanel coordinator data flow, ImageCacheRepository boundary, and follow-up change candidates.

#### Scenario: Developer reads design artifact

- **WHEN** a developer opens the change design document
- **THEN** they MUST find the three-layer taxonomy, 61-file inventory, PanelCoordinator diagram, and regression mitigation for full migration scope

## ADDED Requirements

### Requirement: Manual QA full matrix for component migration

Manual QA for this change MUST cover all GlobalPanel types across portrait and landscape plus entry screens documented in `manual-qa.md`, reflecting full `ui/components` migration scope.

#### Scenario: QA checklist scope

- **WHEN** manual QA is prepared for this change
- **THEN** it MUST include tag selection, info selection, AI insight scope, and hidden tags panels in both orientations and MUST include smoke paths for SummaryCard, podcast cards, and article images affected by import moves
