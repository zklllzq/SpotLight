## ADDED Requirements

### Requirement: Glass sample session roles and consumer matrix

The system SHALL provide a `GlassSampleSession` in `ui/unified` that resolves blur sample handles via typed `GlassSampleRole` (Page, TopBarList, MenuSample, Card, OverlayExport, Gallery) and consumer marks (`InsidePageSource`, `InsideTopBarSource`, `OverlayChromeHost`). The session SHALL thin-delegate to existing CompositionLocals without bypassing tree-position semantics. The consumer→source matrix (§C in plan) SHALL be normative: each Unified consumer SHALL resolve via the session role corresponding to its tree position.

#### Scenario: Page source consumer resolves Page role

- **WHEN** a UnifiedBottomToolbar inside AdaptiveScaffold content (not InsideTopBarSource) resolves blur
- **THEN** the session SHALL return the Page role handle (LocalPageContentHazeState / LocalPageContentBackdrop)
- **AND** MUST NOT return TopBar or Overlay handles

#### Scenario: Inside source mark blocks self-sample

- **WHEN** a UnifiedTag inside a page hazeSource/layerBackdrop subtree (InsidePageSource=true) resolves blur
- **THEN** the session SHALL NOT return the Page role handle
- **AND** SHALL fall back to TopBar/Card/Overlay role if available, else TintOnly

#### Scenario: Overlay chrome host blocks page fallback

- **WHEN** a UnifiedButton inside a Dialog/Panel overlay (OverlayChromeHost=true) resolves blur
- **THEN** the session SHALL return the OverlayExport role handle
- **AND** MUST NOT fall back to LocalPageContentHazeState (cross-VRI deadlock guard)

#### Scenario: Session resolve equals legacy resolve

- **WHEN** `GlassSampleSession.resolve(role, marks)` is called for any role/marks combination
- **THEN** the result SHALL be identical to the corresponding legacy `resolve*` function for the same CompositionLocal state
- **AND** regression tests SHALL assert this equivalence for all roles

### Requirement: B↔C runtime switch handle migration

The system SHALL hold both `(HazeState?, LayerBackdrop?)` handles in the session per role. When `LiquidGlassDispatch` switches between SolutionB and SolutionC at runtime, the session handles SHALL remain valid; `hazeSource` registration SHALL persist under SolutionC so that switching back to SolutionB does not require source reconstruction.

#### Scenario: Switch B to C mid-session

- **WHEN** the user toggles liquid glass ON while a page is visible
- **THEN** the session SHALL keep the Page HazeState handle registered
- **AND** the LiquidGlassBackgroundLayer SHALL switch to Backdrop rendering without a frame of double-sample or missing blur

#### Scenario: Switch C to B mid-session

- **WHEN** the user toggles liquid glass OFF
- **THEN** the session SHALL reactivate the HazeState handle
- **AND** no hazeSource re-registration SHALL be required

### Requirement: Nested overlay capture stack

The system SHALL support stack-based OverlayCapture for nested overlays (Dialog-in-Dialog, Panel-in-Dialog). Each nested overlay SHALL capture the enclosing overlay's backdrop as its "page backdrop" and inject it via `LocalPageContentBackdrop`. `LocalOverlayChromeHost` SHALL track depth; the innermost chrome SHALL sample the innermost overlay backdrop.

#### Scenario: Dialog opens from inside another Dialog

- **WHEN** a UnifiedDialog opens while another UnifiedDialog is already visible
- **THEN** the inner Dialog SHALL capture the outer Dialog's overlay backdrop as its page backdrop
- **AND** inner chrome SHALL sample the inner overlay backdrop (glass-on-glass-on-glass)

#### Scenario: Capture stack depth limit

- **WHEN** nested overlay depth exceeds 2
- **THEN** the system SHALL fall back to TintOnly for the innermost chrome
- **AND** SHALL log a warning

### Requirement: Article gallery source role

The system SHALL include `GlassSampleRole.Gallery` for the Article fullscreen gallery independent source (`galleryChromeHaze` / gallery Backdrop). Gallery role SHALL resolve with the same priority as TopBarList role and SHALL override `LocalTopBarHazeState` within the gallery subtree.

#### Scenario: Gallery chrome resolves Gallery role

- **WHEN** a UnifiedButton inside ArticleFullscreenGallery resolves blur
- **THEN** the session SHALL return the Gallery role handle
- **AND** MUST NOT return the page or topbar handle

### Requirement: API 31-32 liquid glass switch clamp

`MainActivity` SHALL clamp `LocalLiquidGlassEnabled` to `false` on API < 33 regardless of `LiquidGlassSettingsDataStore` value. The DataStore SHALL retain the stored value but the CompositionLocal注入 SHALL respect the API gate, matching the More Settings UI visibility gate.

#### Scenario: Config import enables liquid glass on API 31

- **WHEN** a config import sets `liquid_glass_enabled=true` on a device running API 31
- **THEN** `LocalLiquidGlassEnabled` SHALL resolve to `false`
- **AND** the app SHALL render SolutionB (Haze) frosted glass
- **AND** the stored DataStore value SHALL remain `true` for a future API 33+ device

## MODIFIED Requirements

### Requirement: Backdrop CompositionLocal sampling isolation

The system SHALL expose separated CompositionLocals for page / top-bar / menu-sample / overlay / card / gallery Backdrop sources so glass layers do not self-sample. Dialog MUST NOT create a self-sample cycle via `exportedBackdrop` falling back to `LocalOverlayBackdrop`. The `GlassSampleSession` SHALL wrap these locals via `GlassSampleRole` without merging or bypassing the separation. Nested overlay capture (Dialog-in-Dialog) SHALL use stack-based capture, not fallback chaining.

#### Scenario: Dialog open does not crash from self-sample

- **WHEN** a UnifiedDialog opens under Solution C
- **THEN** RenderThread MUST NOT overflow from Backdrop self-sampling

#### Scenario: Nested dialog capture does not fallback-chain

- **WHEN** a second Dialog opens over a first Dialog
- **THEN** the second Dialog SHALL capture the first Dialog's overlay backdrop via the capture stack
- **AND** MUST NOT fall back to `LocalPageContentBackdrop` of the page behind both dialogs

### Requirement: No degradation during on-device LLM inference

The chrome rendering pipeline MUST NOT subscribe to inference state and MUST NOT degrade glass during on-device LLM inference. The pipeline MAY use `UiPerformanceCoordinator.uiPerformanceProtected` to signal UI-heavy windows (overlay open, horizontal scroll fling) so that PreVec yields, but the glass blur/lens/deform parameters SHALL remain unchanged. The protection window SHALL be bounded (overlay visible + fling + 280ms tail) and PreVec yielding SHALL NOT pause the main LLM inference.

#### Scenario: Bar effect unchanged during inference

- **WHEN** on-device LLM inference is running
- **THEN** bar backgrounds MUST render the same dispatched Solution B/C effect without scrim-only fallback

#### Scenario: Overlay open during NPU inference

- **WHEN** a UnifiedDialog opens while on-device LLM inference is running on NPU
- **THEN** the dialog backdrop SHALL render full Solution B/C blur
- **AND** PreVec SHALL yield (shrink batch/gap) for the protection window
- **AND** the main LLM inference SHALL NOT be paused

#### Scenario: Protection window bounded

- **WHEN** a protection window is active
- **THEN** it SHALL end within overlay-dismiss + fling-end + 280ms
- **AND** PreVec SHALL resume full batch after the window closes
