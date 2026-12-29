## ADDED Requirements

### Requirement: Bottom capsule is outer bar plus sliding island

The system SHALL render every `UnifiedBottomCapsuleBar` as a non-press-transform outer glass capsule plus a selected island. The island SHALL host press spring, Solution C/B glass, and HDR glow. The outer bar MUST NOT apply `unifiedInteractiveChromeOuterTransform`. Landscape `UnifiedAdaptiveNavigationRail` MUST remain unchanged.

#### Scenario: Tab bar shows persistent island on selected index

- **WHEN** the portrait tab capsule is visible and `selectedIndex` is i
- **THEN** the island MUST rest on slot i without a finger down

#### Scenario: Edit bar has no island until press

- **WHEN** the capsule is an action bar (not tab navigation) and no pointer is down
- **THEN** the island MUST NOT be visible

### Requirement: Island drag snaps with preview haptic

The system SHALL allow horizontal damped drag of the island with velocity squash. When the island aligns to a slot the system MUST preview that slot and call `performUnifiedInteractiveChromePreviewHaptic`. On release the system MUST activate that slot. The outer bar MUST NOT use whole-panel HitZone preview.

#### Scenario: Drag island to adjacent tab

- **WHEN** the user drags the tab island onto the next slot and releases
- **THEN** that tab MUST become selected and a unified preview haptic MUST have fired on snap

### Requirement: Island samples page plus hidden tinted icon layer

Solution C island glass MUST sample a combined page backdrop and a hidden tinted duplicate of slot icons via sibling `layerBackdrop` (or equivalent dual `Backdrop`). The island MUST NOT be a descendant of that `layerBackdrop` or the outer bar's layer source. Solution B MUST use Haze and MUST NOT fake Solution C.

#### Scenario: No self-sample

- **WHEN** Solution C is on and the island draws
- **THEN** the island MUST NOT sample a LayerBackdrop that contains the island node

### Requirement: Island glow is clipped to island shape

HDR/SDR press glow for the island MUST use the island bounds as `shapeMask`. Glow MUST NOT be sized from the full outer bar. The system MUST NOT shrink glow to reveal neighboring labels.

#### Scenario: Neighbors stay visible beside island

- **WHEN** the island slides between tabs with glow active
- **THEN** unselected tab labels beside the island MUST remain visible outside the island outline
