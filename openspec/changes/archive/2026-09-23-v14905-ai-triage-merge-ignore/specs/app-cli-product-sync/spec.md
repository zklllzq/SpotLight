## ADDED Requirements

### Requirement: Product surface generates heap merge and ignore commands

`CliProductSurface` MUST generate the heap merge/ignore/debug-heap commands; `CliCatalog` MUST only forward. Bidirectional guards MUST fail if the UI actions exist without catalog rows or catalog rows point at removed debug-anomaly copy.

#### Scenario: Surface and catalog stay paired

- **WHEN** 合并 is visible on an ordinary heap
- **THEN** the generated product surface MUST include the matching merge command id
- **AND** `CliCatalog` MUST expose that same id without a second handwritten table
