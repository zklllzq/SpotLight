# liquid-glass-rendering

## Purpose

Unified chrome rendering entry for top/bottom/rail/dialog/panel/menu glass. **1.4.8.03**: Solution B (Haze) and the global liquid glass switch are **removed**. Production is Solution C only (Kyant Backdrop `io.github.kyant0:backdrop`). `compileSdk` 37. MUST NOT reintroduce Haze. MUST NOT strip Backdrop / use tint-only / strip press deform to “fix ANR”. Nested LayerBackdrop on cards/dialogs/panels is forbidden; SkipNested MUST still merge HDR glass sample slots.

## Requirements

### Requirement: LiquidGlassBackgroundLayer unified rendering entry

The system SHALL provide `LiquidGlassBackgroundLayer` in `ui/unified`. `FrostedBarBackgroundLayer` MUST delegate without signature changes. MUST NOT import `data.*`. Rendering SHALL be Solution C Backdrop only.

#### Scenario: Existing call sites unchanged

- **WHEN** `FrostedBarBackgroundLayer` delegates to `LiquidGlassBackgroundLayer`
- **THEN** all existing call sites MUST compile and render without source changes
- **AND** `LiquidGlassBackgroundLayer` MUST NOT import `com.xmankevin.lightspot.data.*`

#### Scenario: Production renders Solution C only

- **WHEN** chrome is wired through `LiquidGlassDispatch`
- **THEN** it MUST render Solution C Backdrop liquid glass
- **AND** MUST NOT use Haze as a blur backend

### Requirement: Global liquid glass switch removed (1.4.8.03)

The system SHALL NOT provide `LocalLiquidGlassEnabled` or `LiquidGlassSettingsDataStore`. More Settings SHALL NOT show a liquid-glass C/B toggle.

#### Scenario: No switch in More Settings

- **WHEN** the user opens More Settings
- **THEN** there SHALL NOT be a visual-effects switch that selects Haze vs Backdrop

### Requirement: Independent overlay blur backend policy

Independent VRI surfaces (Dialog / Panel) MUST resolve blur via `LiquidGlassBlurBackendPolicy` as Solution C Backdrop when a page/explicit Backdrop exists; otherwise TintOnly material. MUST NOT use Haze. MUST NOT create a nested overlay LayerBackdrop. SkipNested chrome MUST still call `withHdrGlassSampleBackdrops`.

#### Scenario: Policy rejects ANR visual degrade

- **WHEN** a page Backdrop is available
- **THEN** the backend MUST be Backdrop, not TintOnly
- **AND** regression tests MUST assert this invariant

#### Scenario: Nested skip still samples HDR stills

- **WHEN** chrome is inside UnifiedCard with SkipNested and an HDR SurfaceView has reported a slot
- **THEN** resolve SHALL merge HDR slots

The system SHALL expose separated CompositionLocals for page / top-bar / menu-sample / overlay / card / gallery Backdrop sources so glass layers do not self-sample. Dialog MUST NOT create a self-sample cycle via `exportedBackdrop` falling back to `LocalOverlayBackdrop`. The `GlassSampleSession` SHALL wrap these locals via `GlassSampleRole` without merging or bypassing the separation. Nested overlay capture (Dialog-in-Dialog) SHALL use stack-based capture, not fallback chaining.

#### Scenario: Dialog open does not crash from self-sample

- **WHEN** a UnifiedDialog opens under Solution C
- **THEN** RenderThread MUST NOT overflow from Backdrop self-sampling

#### Scenario: Nested dialog capture does not fallback-chain

- **WHEN** a second Dialog opens over a first Dialog
- **THEN** the second Dialog SHALL capture the first Dialog's overlay backdrop via the capture stack
- **AND** MUST NOT fall back to `LocalPageContentBackdrop` of the page behind both dialogs

### Requirement: LiquidGlassSettingsDataStore removed (1.4.8.03)

`LiquidGlassSettingsDataStore` SHALL NOT exist. Config import/export SHALL NOT round-trip a liquid-glass enabled flag as a user-facing C/B switch.

#### Scenario: Fresh install

- **WHEN** the app is freshly installed
- **THEN** there SHALL be no `liquid_glass_enabled` setting that selects Haze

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

### Requirement: Unified interactive components use glass pipeline

Unified components in page chrome contexts MUST render via `LiquidGlassBackgroundLayer` / `UnifiedGlassSurface` and respect `LocalLiquidGlassEnabled` dispatch. Dialog / Panel / Menu overlay chrome MUST use overlay sampling. Interactive `UnifiedTag` MUST use `UnifiedInteractiveChrome` (MUST NOT Popup dual-layer). Chip margins remain frozen (mem-004).

#### Scenario: Chip press architecture preserved

- **WHEN** glass is applied to `UnifiedTag`
- **THEN** press transform MUST go through unified interactive chrome
- **AND** frozen chip margins (mem-004) MUST remain unchanged

### Requirement: 模糊分层重新定义

系统 SHALL 将毛玻璃/液态玻璃模糊明确分层：①顶栏/底栏/横屏 Rail（非独立 VRI）②`UnifiedPanel`/`UnifiedDialog`（独立 VRI，经 BlurBackendPolicy）③背后遮罩以暗色 dim 为主（跟手策略见 overlay backdrop）。禁止为 ANR 去掉 Haze；方案 C 禁止走 Haze；禁止在子树 provides `LocalLiquidGlassEnabled`（mem-003）。

#### Scenario: 顶栏背板正常

- **WHEN** 用户在页面滚动
- **THEN** 顶栏背板按当前方案 B/C 正常生效

#### Scenario: 独立 VRI 背板不卡死

- **WHEN** 用户拉起统一面板/弹窗
- **THEN** 背板按 BlurBackendPolicy 生效且交互不因自采样闪退

### Requirement: 顶栏背板色为页面背景色

`UnifiedTopBar` frosted/liquid tint 基色 SHALL 为 `contentAreaBackground`，与页面背景一致。

#### Scenario: 顶栏背板色与页面背景一致

- **WHEN** 用户查看任意页面顶栏
- **THEN** 顶栏背板颜色与页面背景色一致，模糊仍生效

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

### Requirement: Shell frosted dirty gate

The system SHALL provide a `GlassSampleDirtyGate` that, for **shell-only** frosted consumers (top bar strip, bottom bar / rail, page-level edge fade), reuses the previous frame's blur sample when the shell source is idle (no scroll, no press, no overlay open/animating, no rotation) and the source has no invalidation. The gate SHALL NOT alter `hazeEffect` / `liquidGlassBackdropEffect` blur radius, lens, chromatic aberration, or press transform parameters.

#### Scenario: Idle shell reuses previous frame

- **WHEN** shell source is not scrolling, no press active, no overlay open or animating, no rotation in progress, and source has no invalidation
- **THEN** shell frosted consumer reuses the previous frame's sampled blur result and does not trigger a full RT resample

#### Scenario: Scroll forces live

- **WHEN** list/page `isScrollInProgress` becomes true
- **THEN** shell frosted consumer switches to live sampling within one frame

#### Scenario: Press forces live

- **WHEN** a shell-level press (elevate / deform) is active
- **THEN** shell frosted consumer is live for the full press duration and release spring

#### Scenario: Overlay open forces live

- **WHEN** any Dialog / Panel / Menu overlay is open or animating
- **THEN** shell frosted consumer is forced live; frozen frame is not used while overlay is visible

#### Scenario: Overlay close transition

- **WHEN** an overlay closes
- **THEN** shell frosted consumer stays live for a transition window (N ms or N frames) before returning to frozen, to avoid flashing a stale frame

#### Scenario: First frame forces live

- **WHEN** shell frosted consumer has no previous frame to reuse (cold start / first composition)
- **THEN** gate defaults to live until a previous frame exists

#### Scenario: Rotation forces live

- **WHEN** orientation change / remount is in progress
- **THEN** shell frosted consumer is forced live; frozen frame MUST NOT be used as a stretched mask or freeze-extension cover (mem-105/106/112)

#### Scenario: Power save or thermal stress sharpens freeze

- **WHEN** `PowerManager.isPowerSaveMode` is true OR thermal status `>= MODERATE`
- **THEN** shell dirty gate applies the more aggressive freeze policy (still without changing visible blur/lens/transform)

### Requirement: Dirty gate scope restriction to shell

The `GlassSampleDirtyGate` SHALL ONLY apply to shell frosted consumers. It SHALL NOT apply to nested chrome (overlay-hosted buttons/tags, Panel/Dialog backdrop export chain, Card/GradientCard in-card chrome, Menu overlay chrome, multi-layer `OverlayCaptureStack` inner layers).

#### Scenario: Nested chrome not gated

- **WHEN** a chrome consumer is identified as nested (overlay chrome host, inside card source, inside overlay capture stack)
- **THEN** DirtyGate is not attached; the consumer follows existing `GlassSampleSession.resolve` live sampling

#### Scenario: Shell vs nested boundary rule

- **WHEN** determining whether a consumer is shell or nested
- **THEN** rule: shell = top bar strip / bottom bar / rail / page edge fade **bodies**; any button / tag / chip / menu **on** them is nested and not gated

### Requirement: Glass sample matrix unchanged

The `GlassSampleSession.resolve` / `resolveBackdrop` / `resolveUnifiedChromeHazeFrom` role matrix SHALL remain unchanged. `GlassSampleRole` (Page / TopBarList / MenuSample / Card / OverlayExport / Gallery), `insidePageSource`, `overlayChromeHost` semantics SHALL NOT be modified by this change.

#### Scenario: Resolve matrix regression lock

- **WHEN** DirtyGate is introduced
- **THEN** `GlassSampleSessionEquivalenceTest` / `ResolveUnifiedChromeHazeStateTest` remain green; no role merge, no fallback change, no Page↔Overlay↔Card source tree collapse

### Requirement: Offscreen source convergence

The system SHALL NOT register a second sample source for roles that are both invisible and already gated inactive. Visible cards SHALL keep `Card` role and existing resolve; the change SHALL NOT make visible cards sample from `Page` source as a shared shortcut.

#### Scenario: Inactive overlay source not registered

- **WHEN** portrait overlay `active=false` or offscreen Gallery is not visible
- **THEN** no second source is registered for that role

#### Scenario: Visible card keeps Card role

- **WHEN** a visible GradientCard / UnifiedCard is composed
- **THEN** its in-card chrome continues to resolve via `Card` role and `LocalGradientCardChromeHazeState`; it does not fall back to `Page` source

### Requirement: Inference protect window coexistence

During an inference protect window (mem-101), the shell dirty gate SHALL NOT change blur / lens / deform parameters. It MAY only reuse the previous frame to reduce GPU load while inference is running.

#### Scenario: Protect window parameter freeze

- **WHEN** `UiPerformanceCoordinator.uiPerformanceProtected` is active
- **THEN** shell dirty gate does not modify any blur/lens/transform parameter; only previous-frame reuse is allowed

### Requirement: Shared SDF coverage for rounded chrome clip

Kyant `placeWithLayer` clip SHALL use `SdfVisibleRoundedShape` so `createOutline` returns an AABB `Outline.Rectangle`; the true corner radius SHALL remain on the lens / SDF path. Backdrop and glow-lit rims SHALL share one coverage function `1 - smoothstep(-aa, 0, sdf)` with `UnifiedShapeAaFeatherPx`. Haze tint MUST NOT use `background(color, shape)`; it SHALL `unifiedAntiAliasedClip(shape)` then fill a rectangle.

**NOT**: MUST NOT tessellate a rounded `Outline` as the Kyant clip (it shears the true arc). MUST NOT add `arcW`, a decorative rim stroke, keepout, or a 16px-wide coverage fade to hide aliasing. MUST NOT expand clip, use `BlurMaskFilter`, or `smoothstep(-aa, aa)` that leaks outside the card.

#### Scenario: Kyant clip keeps the true arc

- **WHEN** Solution C draws a rounded chrome layer
- **THEN** `createOutline` for the Kyant clip MUST be an AABB rectangle
- **AND** `onDrawFront` MUST still read the original rounded outline radii and apply SDF coverage

#### Scenario: Glow-lit rim uses the same coverage

- **WHEN** press glow illuminates a rounded edge
- **THEN** glow `shapeMask` MUST use the same `smoothstep(-aa, 0, sdf)` as the backdrop
- **AND** MUST NOT introduce `arcW` or a second decorative arc

### Requirement: Capsule island remains on B/C dispatch

Outer bar and island glass MUST follow `LiquidGlassDispatch`. Solution C MUST be Kyant Backdrop. Solution B MUST be Haze. The system MUST NOT use Haze to fake Solution C, MUST NOT strip Haze or island transform to mitigate ANR, and MUST NOT use press-period tint-only.

#### Scenario: Liquid glass on island when switch on

- **WHEN** liquid glass is enabled and the user presses the island
- **THEN** the island MUST keep lens/blur backend C and press spring

### Requirement: Unified switch slider buttons follow catalog on Solution C

`UnifiedSwitch`, `UnifiedSlider`, `UnifiedCapsuleButton`, and `UnifiedCircleButton` MUST follow `LiquidGlassDispatch`. Solution C switch/slider MUST use the Backdrop Catalog recipes (`LiquidToggle` / `LiquidSlider`: `drawBackdrop` / `rememberCombinedBackdrop`, rest vs press via `pressProgress`). Solution C buttons MUST use Catalog `LiquidButton` **glass only** (`drawBackdrop` vibrancy/blur/lens). Button click/press/drag deform MUST stay on LightSpot unified chrome (`unifiedInteractiveChromeOuterTransform` + `AnimateInteractiveChromeDeform`) in both Solution B and C, and MUST NOT use Catalog `InteractiveHighlight`. Solution B MUST keep the current shells (Material switch/slider; existing Haze button chrome). Accent MUST be theme `primary`. Callers MUST keep the Unified APIs. The system MUST NOT use Haze to fake Solution C, MUST NOT strip visible press deform, and MUST NOT use press-period tint-only.

#### Scenario: Switch is liquid when glass on

- **WHEN** liquid glass is enabled and a settings `UnifiedSwitch` is shown
- **THEN** the control MUST match Catalog `LiquidToggle` rest and press states, with on-track color from theme primary

#### Scenario: Switch stays material when glass off

- **WHEN** liquid glass is disabled
- **THEN** `UnifiedSwitch` MUST keep the current Material switch shell

#### Scenario: Slider keeps snap on Solution C

- **WHEN** liquid glass is enabled and `UnifiedSlider` has step snapping
- **THEN** the Catalog thumb/track MUST still apply the existing magnetic snap API

### Requirement: List card pool follows B/C dispatch

List sessions that optionally provide `UnifiedCard` backdrop pools MUST create the pool only under Solution C (liquid glass on). Under Solution B, pool creation MUST short-circuit. Scroll performance work MUST NOT disable visible card glass, force tint-only chrome, strip Haze on Solution B page sources, or remove press transforms.

#### Scenario: No tint-only while list scrolling

- **WHEN** the user scrolls a list that shows UnifiedCards with glass
- **THEN** visible card chrome MUST keep the active B/C blur backend
- **AND** MUST NOT switch to tint-only for the duration of scrolling

#### Scenario: Scheme B list session skips pool

- **WHEN** Solution B is active
- **THEN** list scroll session MUST NOT build a Solution C card backdrop pool

### Requirement: Overlay backdrop blur fades from zero and back to zero

Unified Panel and Unified Dialog page-backdrop blur MUST start at intensity 0 when the overlay begins to appear, and MUST return to 0 when the overlay finishes hiding. Dim may keep its existing eased curve. Blur MUST NOT jump from a mid-fade value to 0 when the overlay is dismissed. Live Solution C backdrop MUST remain; tint-only, Haze, and `FLAG_BLUR_BEHIND` MUST NOT be used to hide the snap.

#### Scenario: Opening fades blur in from 0

- **WHEN** the user opens a Unified Panel or Unified Dialog
- **THEN** overlay backdrop blur intensity MUST begin at 0 and increase with the overlay progress
- **AND** MUST NOT start at a non-zero quantized step while the overlay is still appearing from hidden

#### Scenario: Closing fades blur to 0 without a snap

- **WHEN** the user dismisses that overlay
- **THEN** overlay backdrop blur MUST decrease continuously to 0
- **AND** MUST NOT fade part-way and then jump to 0

### Requirement: Edge blur stays strong without crossing a pane boundary

Unified glass that sits near a screen edge, or near the landscape parent-child split, MUST keep a blur strength comparable to the middle of that same glass, except the landscape parent top bar's extension into the former left-rail band. That extension MUST keep the plate's full strength up to the screen's left edge and MUST be hollow exactly inside the shapes of the vertical island and the mini-player bead, with a 1px anti-aliased edge and no fade band. The hollow MUST follow their press stretch, scale and translation. The hollow MUST be a mask on the existing top-plate layer (a mask shader in `ui/unified/` obtained through `UnifiedRuntimeShaderCache`); it is not a light effect, MUST NOT add a sample-recording layer or HDR layer, and MUST NOT paint across the parent-child split. Everywhere else, the fix MUST cover the blur kernel with an opaque edge of that pane's own background inside the existing single recording. It MUST NOT redraw the recorded sample extra times. The system MUST NOT remove Backdrop, switch to tint-only, or lower the blur floor to hide a weak edge.

#### Scenario: Screen edge

- **WHEN** a unified glass surface is drawn against a screen edge, and it is not the parent top bar's left-rail extension
- **THEN** the blur at that edge is not visibly weaker than the blur in the middle of the same surface

#### Scenario: Landscape split

- **WHEN** unified glass is drawn beside the landscape parent-child split
- **THEN** the blur beside the split is not visibly weaker than the middle
- **AND** the glass does not paint across the split into the other pane

#### Scenario: Parent top bar is hollow at the island

- **WHEN** the landscape parent top plate extends into the former left-rail band
- **THEN** blur, liquid glass and tint MUST be 0 inside the vertical island and the mini-player bead and full outside them, with only a 1px anti-aliased edge
- **AND** the hollow MUST follow the island's and the bead's press deformation
- **AND** the system MUST NOT add a new sample-recording layer or HDR layer for this hollow
