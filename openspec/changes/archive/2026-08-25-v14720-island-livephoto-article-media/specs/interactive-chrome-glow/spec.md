## ADDED Requirements

### Requirement: Island glow updates without Snapshot storm

Island HDR glow MUST register one point on the existing overlay coordinator. Position updates while dragging MUST use `onPointsChanged` and MUST NOT write Snapshot every frame to recompose AndroidView.

#### Scenario: Drag island glow follows finger

- **WHEN** the user drags the island with HDR glow active
- **THEN** the glow MUST track the island without per-frame glowPoints Snapshot recomposition of the overlay view

### Requirement: Capsule and circle press stay on unified chrome

`UnifiedCapsuleButton` and `UnifiedCircleButton` MUST keep the existing unified click/press/drag deform and translation (`unifiedInteractiveChromeOuterTransform`, `animateInteractiveChromeDeform`, unified haptic/overlays) in both Solution B and Solution C. Solution C MUST NOT replace that stack with Catalog `LiquidButton` `InteractiveHighlight`. Visible press MUST NOT be stripped or fall back to tint-only.

#### Scenario: Solution C capsule still uses unified press physics

- **WHEN** liquid glass is enabled and the user presses a `UnifiedCapsuleButton`
- **THEN** scale, translation, spring release, and haptic MUST match the existing unified interactive chrome, not Catalog InteractiveHighlight
