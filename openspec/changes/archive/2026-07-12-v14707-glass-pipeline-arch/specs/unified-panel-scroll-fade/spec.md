## ADDED Requirements

### Requirement: Panel drag and tag press overlay coexistence

When a UnifiedPanel is being dragged and a UnifiedTag inside the panel is pressed simultaneously, the panel drag SHALL set `uiPerformanceProtected=true` to reduce recomposition, while the tag press SHALL retain full chrome deform/glow/blur (no tint-only degradation). The tag z-band (95) SHALL remain above the panel (10). The tag SHALL resolve blur via the OverlayExport role (panel backdrop above), not the page backdrop.

#### Scenario: Tag pressed during panel drag

- **WHEN** a UnifiedTag inside a UnifiedPanel is pressed while the panel is being dragged
- **THEN** the tag SHALL render full deform + glow + glass from the panel overlay backdrop
- **AND** the panel drag scrim/blur SHALL follow the drag fraction (mem-081)
- **AND** the tag SHALL NOT degrade to tint-only

### Requirement: Panel snapshotFlow observation scope narrowed

UnifiedPanel's `snapshotFlow` tracking `sheetState.requireOffset()` SHALL observe only the sheet offset fraction, not the full panel content state. The observation SHALL be scoped to the drag-fraction derivation to minimize recomposition during drag.

#### Scenario: Drag does not recompose full panel content

- **WHEN** the panel is dragged
- **THEN** only the scrim/blur fraction consumers SHALL recompose
- **AND** the panel content body SHALL NOT recompose per-frame
