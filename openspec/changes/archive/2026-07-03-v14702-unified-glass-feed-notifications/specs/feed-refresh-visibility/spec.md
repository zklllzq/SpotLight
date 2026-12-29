## ADDED Requirements

### Requirement: Manual feed refresh bypasses stable window deferral

User-initiated feed refresh MUST apply visible list updates promptly and MUST NOT defer replacement solely due to cold-start stable window.

#### Scenario: Pull to refresh with many cached cards

- **WHEN** the user manually refreshes the home feed tab with existing cards
- **THEN** visible feed items MUST update without waiting for the 8s stable window
- **AND** pending refresh MUST flush when refresh completes if no other UI protection is active

### Requirement: Feed filter changes use stable lazy keys and inference-aligned motion

Feed list lazy item keys MUST NOT include filter dimensions. Filter changes MUST animate with the same motion policy as inference task list: **320ms** placement+fade for newly entering items, **520ms** placement-only for repositioned items.

#### Scenario: Filter change animates cards

- **WHEN** the user changes read/favorite/source/date filter on home feed
- **THEN** cards that remain visible MUST animate position with 520ms placement spec
- **AND** newly visible cards MUST animate with 320ms placement and fade
- **AND** lazy keys MUST use stable identifiers such as `feed_${link}` without filter prefix

#### Scenario: Filter with synchronous sections

- **WHEN** any home feed filter is active
- **THEN** section computation MUST remain synchronous (mem-011)
- **AND** MUST NOT write filtered results into async sections cache
