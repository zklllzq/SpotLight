## MODIFIED Requirements

### Requirement: UnifiedTopBar frosted glass on API 31 and above

On Android API 31+, `UnifiedTopBar` MUST render its background via `LiquidGlassBackgroundLayer` (not inline duplicate Haze). Solution B parameters apply. **1.4.7.02**: frosted backplate MUST remain visible at all scroll positions (`LocalFrostedBackplateAlpha` deprecated, constant 1f); scroll-linked backplate hide/show MUST NOT be used. `TopBarFrostedHorizontalEdgeFade` MUST use upper-layer mask (mem-004: no padding/margin changes for overflow). L-shaped frosted composite MUST NOT be used; independent top bar and navigation rail frosted layers with unchanged page `hazeSource` sampling.

#### Scenario: Backplate always visible at list top

- **WHEN** the first visible list item is fully below the top bar cover region
- **THEN** frosted backplate MUST remain visible at full alpha
- **AND** chip edge fade mask MUST behave per upper-layer mask rules

#### Scenario: Refactored to LiquidGlassBackgroundLayer

- **WHEN** `UnifiedTopBar` renders on API 31+
- **THEN** it MUST delegate to `LiquidGlassBackgroundLayer` / `FrostedBarBackgroundLayer`
- **AND** MUST NOT duplicate inline `hazeEffect` styling

#### Scenario: Landscape uses independent rail frosted strip

- **WHEN** the app is in landscape with navigation rail visible
- **THEN** top bar and navigation rail MUST render as independent frosted layers
- **AND** MUST NOT composite an L-shaped frosted chrome path
