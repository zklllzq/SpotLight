## ADDED Requirements

### Requirement: Page chrome unified components glass layering

Unified interactive components listed in `liquid-glass-rendering` MUST live in `ui/unified/` without `data.*` imports. Glass backgrounds MUST be a separate `matchParentSize` layer under foreground content (border, press scale, Popup). MUST NOT alter `unified-components.mdc` frozen margins.

#### Scenario: UnifiedCapsuleButton glass layer

- **WHEN** `UnifiedCapsuleButton` renders in top bar filter row
- **THEN** glass background MUST be behind icon/text/border layers
- **AND** `contentPadding` and row height MUST remain at frozen defaults
