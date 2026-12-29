## ADDED Requirements

### Requirement: Architecture snapshot documented

This change MUST include an architecture snapshot in the change design artifact describing current layering and performance-sensitive UI paths.

#### Scenario: Developer reads design artifact

- **WHEN** a developer opens the change design document
- **THEN** they MUST find a current-state architecture summary and follow-up change candidates

### Requirement: Panel list height aligns with panel max fraction

Panel feed lists MUST derive maximum scrollable height from the same max-height fraction convention as UnifiedPanel, not an independent fixed dp constant.

#### Scenario: Info selection on varying screen heights

- **WHEN** the info selection panel is shown on devices with different screen heights
- **THEN** the list maximum height MUST align with the panel max height fraction minus header spacing

### Requirement: Manual QA covers unified panel scope only

Manual QA for this change MUST cover all GlobalPanel types and MUST NOT require changes outside the unified panel system.

#### Scenario: QA checklist scope

- **WHEN** manual QA is prepared for this change
- **THEN** it MUST include tag selection, info selection, AI insight scope, and hidden tags panels
