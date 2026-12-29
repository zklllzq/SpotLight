## ADDED Requirements

### Requirement: Nested dialog overlay capture stack

UnifiedDialog SHALL support nested overlay capture via a stack. When a second UnifiedDialog opens over a first, the second SHALL capture the first's overlay backdrop as its page backdrop and inject it into `LocalPageContentBackdrop` for the second dialog's subtree. The capture stack SHALL be bounded at depth 2; beyond that, TintOnly fallback with a warning log.

#### Scenario: Second dialog captures first dialog backdrop

- **WHEN** a UnifiedDialog opens while another UnifiedDialog is visible
- **THEN** the second dialog's backdrop SHALL sample the first dialog's overlay backdrop
- **AND** the second dialog's inner chrome SHALL render glass-on-glass over the first dialog

#### Scenario: Depth exceeds 2

- **WHEN** a third nested dialog opens
- **THEN** the third dialog's chrome SHALL fall back to TintOnly
- **AND** a warning SHALL be logged
