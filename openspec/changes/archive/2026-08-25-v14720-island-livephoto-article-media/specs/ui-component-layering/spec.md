## ADDED Requirements

### Requirement: Media badges and fullscreen controls stay on Unified layering

HDR/Live badges MUST live in unified or business display layers without `data.*` in unified. Fullscreen Live play MUST be `UnifiedCircleButton`. Badges MUST NOT use `InteractiveChipPressPopup` or a parallel press-popup stack.

#### Scenario: Badge not a press popup

- **WHEN** HDR or Live badges are shown on an article image
- **THEN** they MUST NOT attach InteractiveChipPressPopup

### Requirement: Catalog liquid controls stay behind Unified APIs

Solution C Catalog `LiquidToggle` / `LiquidSlider` recipes MUST be implemented inside `UnifiedSwitch` / `UnifiedSlider`. Solution C Catalog `LiquidButton` **glass** MUST be implemented inside `UnifiedCapsuleButton` / `UnifiedCircleButton`, while press/drag motion MUST remain the existing unified chrome. Screens MUST NOT import catalog demo components. Circle buttons MUST keep a circle shape.

#### Scenario: Circle button is not converted to capsule

- **WHEN** liquid glass is enabled and a `UnifiedCircleButton` is shown
- **THEN** it MUST use Catalog `LiquidButton` glass with a circle shape, not a capsule, and MUST keep unified chrome press deform
