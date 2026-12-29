## ADDED Requirements

### Requirement: Settings card rows use UnifiedCardRow

Settings subpages and settings cards that place “left copy + right capsule/circle/current value” MUST use `UnifiedCardRow`. They MUST NOT use a private `Row` + `Arrangement.SpaceBetween` for that pattern. Switch rows MUST keep the existing `Row` + `SpaceBetween` + `UnifiedSwitch` and MUST NOT change `UnifiedSwitch` implementation to satisfy this rule. Multiple action buttons under a form or section title MUST use `FlowRow` + `spacedBy(8.dp)`.

#### Scenario: Cleanup-style action row

- **WHEN** a settings card shows one trailing action capsule
- **THEN** the row MUST be `UnifiedCardRow` with `UnifiedCardTextToTrailingSpacing` 8.dp

#### Scenario: Switch row stays outside CardRow trailing

- **WHEN** a settings card shows a UnifiedSwitch
- **THEN** the switch MUST remain on the original SpaceBetween row
- **AND** `UnifiedSwitch` internals MUST NOT be changed for this convention
