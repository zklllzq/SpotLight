## MODIFIED Requirements

### Requirement: LiquidGlassBackgroundLayer unified rendering entry

The system SHALL provide `LiquidGlassBackgroundLayer` in `ui/unified` as the unified chrome glass entry. **1.4.7.06**: when liquid glass switch is ON, rendering MUST dispatch **Solution C** via Kyant Backdrop (`io.github.kyant0:backdrop`); when OFF, MUST dispatch **Solution B** via Haze 2.0. MUST NOT import `data.*`. MUST NOT use Haze to fake Solution C blur.

#### Scenario: Switch ON renders Solution C (Backdrop)

- **WHEN** `LocalLiquidGlassEnabled.current` is `true` on a supported API
- **THEN** chrome wired through `LiquidGlassDispatch` MUST render Solution C Backdrop liquid glass
- **AND** MUST NOT use Haze as the Solution C blur backend

#### Scenario: Switch OFF renders Solution B (Haze)

- **WHEN** `LocalLiquidGlassEnabled.current` is `false`
- **THEN** chrome MUST render Solution B Haze frosted glass

### Requirement: Global liquid glass switch via LocalLiquidGlassEnabled

The system SHALL provide `LocalLiquidGlassEnabled` at application root. **1.4.7.06**: ON → Solution C (Backdrop); OFF → Solution B (Haze). Subtrees MUST NOT override `provides` (mem-039).

#### Scenario: Switch drives C vs B dispatch

- **WHEN** the user toggles the liquid glass switch
- **THEN** `LiquidGlassDispatch` MUST select Backdrop (C) or Haze (B) accordingly

### Requirement: Independent overlay blur backend policy

Independent VRI surfaces (Dialog / Panel) MUST resolve blur backend via `LiquidGlassBlurBackendPolicy`: Solution B → Haze when page/explicit Haze exists; Solution C → Backdrop when page/explicit Backdrop exists; otherwise TintOnly. MUST NOT strip Haze to “fix ANR”; MUST NOT use Haze for Solution C.

#### Scenario: Policy rejects ANR visual degrade

- **WHEN** Solution B has an available Haze source
- **THEN** the backend MUST be Haze, not TintOnly
- **AND** regression tests MUST assert this invariant

## ADDED Requirements

### Requirement: Backdrop CompositionLocal sampling isolation

The system SHALL expose separated CompositionLocals for page / top-bar / menu-sample / overlay / card Backdrop sources so glass layers do not self-sample. Dialog MUST NOT create a self-sample cycle via `exportedBackdrop` falling back to `LocalOverlayBackdrop`.

#### Scenario: Dialog open does not crash from self-sample

- **WHEN** a UnifiedDialog opens under Solution C
- **THEN** RenderThread MUST NOT overflow from Backdrop self-sampling
