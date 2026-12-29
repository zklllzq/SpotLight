## ADDED Requirements

### Requirement: Capsule island remains on B/C dispatch

Outer bar and island glass MUST follow `LiquidGlassDispatch`. Solution C MUST be Kyant Backdrop. Solution B MUST be Haze. The system MUST NOT use Haze to fake Solution C, MUST NOT strip Haze or island transform to mitigate ANR, and MUST NOT use press-period tint-only.

#### Scenario: Liquid glass on island when switch on

- **WHEN** liquid glass is enabled and the user presses the island
- **THEN** the island MUST keep lens/blur backend C and press spring

### Requirement: Unified switch slider buttons follow catalog on Solution C

`UnifiedSwitch`, `UnifiedSlider`, `UnifiedCapsuleButton`, and `UnifiedCircleButton` MUST follow `LiquidGlassDispatch`. Solution C switch/slider MUST use the Backdrop Catalog recipes (`LiquidToggle` / `LiquidSlider`: `drawBackdrop` / `rememberCombinedBackdrop`, rest vs press via `pressProgress`). Solution C buttons MUST use Catalog `LiquidButton` **glass only** (`drawBackdrop` vibrancy/blur/lens). Button click/press/drag deform MUST stay on LightSpot unified chrome (`unifiedInteractiveChromeOuterTransform` + `animateInteractiveChromeDeform`) in both Solution B and C, and MUST NOT use Catalog `InteractiveHighlight`. Solution B MUST keep the current shells (Material switch/slider; existing Haze button chrome). Accent MUST be theme `primary`. Callers MUST keep the Unified APIs. The system MUST NOT use Haze to fake Solution C, MUST NOT strip visible press deform, and MUST NOT use press-period tint-only.

#### Scenario: Switch is liquid when glass on

- **WHEN** liquid glass is enabled and a settings `UnifiedSwitch` is shown
- **THEN** the control MUST match Catalog `LiquidToggle` rest and press states, with on-track color from theme primary

#### Scenario: Switch stays material when glass off

- **WHEN** liquid glass is disabled
- **THEN** `UnifiedSwitch` MUST keep the current Material switch shell

#### Scenario: Slider keeps snap on Solution C

- **WHEN** liquid glass is enabled and `UnifiedSlider` has step snapping
- **THEN** the Catalog thumb/track MUST still apply the existing magnetic snap API
