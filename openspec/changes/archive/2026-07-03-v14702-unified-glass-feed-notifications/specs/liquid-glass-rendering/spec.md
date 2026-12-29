## MODIFIED Requirements

### Requirement: Global liquid glass switch via LocalLiquidGlassEnabled

The system SHALL provide `LocalLiquidGlassEnabled` CompositionLocal (default `false`), injected at application root. **1.4.7.02**: the switch MUST drive rendering dispatch architecture; both ON and OFF MUST render **Solution B** (identical visual). **Future Solution C**: ON MUST dispatch Solution C; OFF MUST dispatch Solution B. Subtrees MUST NOT override `provides` (mem-039).

#### Scenario: Switch OFF renders Solution B in 1.4.7.02

- **WHEN** `LocalLiquidGlassEnabled.current` is `false` on API 31+
- **THEN** chrome components wired through the dispatch MUST render Solution B Haze frosted glass
- **AND** visual appearance MUST match switch ON in 1.4.7.02

#### Scenario: Switch ON renders Solution B in 1.4.7.02

- **WHEN** `LocalLiquidGlassEnabled.current` is `true` on API 31+
- **THEN** chrome components wired through the dispatch MUST render Solution B Haze frosted glass
- **AND** visual appearance MUST match switch OFF in 1.4.7.02

#### Scenario: Future Solution C dispatch reserved

- **WHEN** official `haze-liquidglass` Solution C is integrated in a future release
- **THEN** ON MUST select Solution C and OFF MUST select Solution B without changing the CompositionLocal injection point

### Requirement: Liquid glass switch UI in More Settings visual effects group

More Settings ("更多设置") MUST show a "视觉效果" group with `UnifiedSwitch` on API 33+ only. Subtitle MUST state that **current ON/OFF both use enhanced frosted glass (Solution B)** and that true liquid glass (Solution C) will apply when available.

#### Scenario: Switch visible on API 33+

- **WHEN** the device runs API 33+ and the user opens More Settings
- **THEN** the visual effects group with liquid glass switch MUST be visible
- **AND** subtitle MUST NOT claim the switch is "not yet effective"

## ADDED Requirements

### Requirement: Unified interactive components use LiquidGlassBackgroundLayer

The following unified components in **page chrome contexts** (within `hazeSource` ancestor) MUST render backgrounds via `LiquidGlassBackgroundLayer` / `UnifiedGlassSurface` using the same Haze sampling chain as top bar: `UnifiedIconButton`, `UnifiedCapsuleButton`, `UnifiedCircleButton`, `UnifiedBackToTop`, `UnifiedTip`, `UnifiedTag`, `UnifiedSearchField`, `UnifiedFormField`. **Out of scope**: inside `UnifiedDialog` / `UnifiedPanel` without haze context — MUST retain solid fallback.

#### Scenario: Feed floating back-to-top uses glass

- **WHEN** `UnifiedBackToTop` is shown over a feed list inside `TopBarFrostedBackdropHost`
- **THEN** its background MUST use `LiquidGlassBackgroundLayer` with page `hazeState`
- **AND** MUST respect `LocalLiquidGlassEnabled` dispatch (Solution B in 1.4.7.02)

#### Scenario: Dialog tag without haze uses solid fallback

- **WHEN** `UnifiedTag` is rendered inside `UnifiedDialog` without haze ancestor
- **THEN** it MUST use solid surface fallback
- **AND** MUST NOT crash or render broken blur

#### Scenario: Chip press architecture preserved

- **WHEN** glass is applied to `UnifiedTag`
- **THEN** `InteractiveChipPressPopup` and frozen chip margins (mem-004) MUST remain unchanged
