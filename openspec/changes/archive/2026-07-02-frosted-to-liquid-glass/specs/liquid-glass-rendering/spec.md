## ADDED Requirements

> **C3 决策注（2026-07-02）**：方案 C 真液态玻璃（AGSL）搁置，待 Haze 官方 `haze-liquidglass` 模块发布到 Maven 后另起 change 接入。本期方案 B 回退 1.4.6.22 参数（`blurRadius=20dp` / `noiseFactor=0.15` / 单层 tint / 无 rim light Canvas），液态玻璃开关 UI 保留但暂不驱动渲染分派（`LocalLiquidGlassEnabled` 为未来接入预留入口）。下方 Requirement/Scenario 为历史设计记录，方案 C 部分**未落地**。

### Requirement: Liquid glass rendering pipeline with dual solutions

The system SHALL provide a liquid glass rendering pipeline with two solutions: Solution B (Haze-enhanced frosted glass, default) and Solution C (AGSL true liquid glass, opt-in via global switch). Solution B MUST apply multi-layer tint (base color + top white highlight) + rim light Canvas edge highlight + `blurRadius=28dp` + `noiseFactor=0.06`. Solution C MUST apply a single AGSL `RuntimeShader` pass completing blur + lensing (UV remap edge warp) + Fresnel specular + rim light, with `lensStrength=0.35` / `specularIntensity=0.5` / `specPower=32` / `rimIntensity=0.4` / `blurRadius=24dp` as first-version parameters targeting iOS 26 liquid glass visual characteristics.

#### Scenario: Solution B default rendering

- **WHEN** the device runs API 31+ and the liquid glass switch is OFF (default)
- **THEN** the bar background MUST render via Haze-enhanced frosted glass with multi-layer tint + rim light Canvas + `blurRadius=28dp` + `noiseFactor=0.06`
- **AND** MUST NOT invoke the AGSL `RuntimeShader` path

#### Scenario: Solution C AGSL rendering when switch on and API 33+

- **WHEN** the device runs API 33+ and the liquid glass switch is ON
- **THEN** the bar background MUST render via Haze sampling capture (`blurRadius=0`, draws clear background content to target layer) + AGSL `RuntimeShader` single pass on the Haze sampling layer completing blur + lensing (UV remap on clear pixels = true refraction) + Fresnel specular + rim light
- **AND** AGSL MUST接管所有视觉处理（blur+lensing+specular+rim），Haze 仅做背景采样捕获
- **AND** the visual MUST reach iOS 26.5 liquid glass level (lensing edge displacement / Fresnel highlight position & intensity / rim light band width benchmarked against iOS 26.5 reference) — verified via Phase 5/6 real-device parameter tuning as a hard gate; MUST NOT proceed to Phase 7 until the visual passes the iOS 26.5 benchmark

#### Scenario: Solution C falls back to Solution B on API 31-32

- **WHEN** the device runs API 31-32 and the liquid glass switch is ON (e.g. imported from API 33+ device)
- **THEN** the bar background MUST render via Solution B (Haze-enhanced) regardless of the switch state
- **AND** MUST NOT crash or attempt AGSL `RuntimeShader` on API < 33

### Requirement: Global liquid glass switch via LocalLiquidGlassEnabled

The system SHALL provide a global liquid glass switch via `LocalLiquidGlassEnabled` CompositionLocal (default `false`), injected at the application root Composable tree top level (above `AdaptiveScaffold` / `TopBarFrostedBackdropHost` / `UnifiedDialog` / `UnifiedPanel`). All unified visual components MUST read the switch via `LocalLiquidGlassEnabled.current` and MUST NOT override it in subtrees.

#### Scenario: Switch OFF by default

- **WHEN** the app launches fresh install without any configuration import
- **THEN** `LocalLiquidGlassEnabled.current` MUST be `false`
- **AND** all liquid glass rendering MUST use Solution B (Haze-enhanced) on API 31+

#### Scenario: Switch ON propagates globally

- **WHEN** the user toggles the liquid glass switch ON in More Settings
- **THEN** `LocalLiquidGlassEnabled.current` MUST become `true` across the entire Composable tree
- **AND** all bar backgrounds on API 33+ MUST switch to Solution C (AGSL) rendering

### Requirement: LiquidGlassBackgroundLayer unified rendering entry

The system SHALL provide a unified rendering entry `LiquidGlassBackgroundLayer` in the `ui/unified` layer. `FrostedBarBackgroundLayer` MUST delegate to `LiquidGlassBackgroundLayer` without signature changes, keeping all 9 existing call sites (`UnifiedBottomToolbar` / `FrostedLShapeChrome` / `NavigationRailFrostedStrip` / `TopBarFrostedHorizontalEdgeFade` etc.) zero-change. `LiquidGlassBackgroundLayer` MUST NOT import `data.*` (unified layer purity).

#### Scenario: Existing call sites unchanged

- **WHEN** `FrostedBarBackgroundLayer` is refactored to delegate to `LiquidGlassBackgroundLayer`
- **THEN** all 9 existing call sites MUST compile and render without source changes
- **AND** `LiquidGlassBackgroundLayer` MUST NOT import `com.xmankevin.lightspot.data.*`

#### Scenario: Rendering dispatch by switch and API

- **WHEN** `LiquidGlassBackgroundLayer` renders
- **THEN** it MUST dispatch to Solution C (AGSL) when `LocalLiquidGlassEnabled.current == true` AND `Build.VERSION.SDK_INT >= 33`
- **AND** MUST dispatch to Solution B (Haze-enhanced) otherwise

### Requirement: LiquidGlassRenderer with RenderEffect caching and downsampling

The system SHALL provide a `LiquidGlassRenderer` that encapsulates the AGSL `RuntimeShader` and `RenderEffect.createRuntimeShaderEffect`. The renderer MUST cache `RenderEffect` instances by shader params key (blurRadius + lensStrength + specularIntensity + specPower + rimIntensity + inputScale), so that animated transforms (translate/scale) do NOT rebuild the RenderEffect. The renderer MUST apply `inputScale=0.75` downsampling to reduce GPU load. Static (no content change) layers MUST NOT invalidate the shader.

#### Scenario: RenderEffect cached across animated transforms

- **WHEN** the bar background is animated (scroll translate / press scale) and shader params are unchanged
- **THEN** the `RenderEffect` instance MUST be reused (zero rebuild)
- **AND** the shader MUST NOT re-execute for static content

#### Scenario: RenderEffect rebuilt only on params change

- **WHEN** the shader params key changes (e.g. user toggles switch / API level differs)
- **THEN** the `RenderEffect` MUST be rebuilt with the new params
- **AND** the old cached instance MUST be released

### Requirement: No degradation during on-device LLM inference

The system MUST NOT degrade the liquid glass effect during on-device LLM inference. The rendering pipeline MUST NOT subscribe to inference state (`OnDeviceLlmManager` / `InferenceTaskCoordinator`) and MUST NOT introduce `LocalInferenceActive`-style degradation. GPU/NPU/CPU resource contention MUST be mitigated via AGSL single-pass + downsampling + static no-recompute + RenderEffect caching, NOT via visual degradation.

#### Scenario: Liquid glass effect unchanged during inference

- **WHEN** on-device LLM inference is running (MNN CPU/OpenCL/Vulkan backend) and the liquid glass switch is ON
- **THEN** the bar background MUST render the full Solution C (AGSL) effect without visual degradation
- **AND** MUST NOT switch to Solution B or scrim fallback during inference

#### Scenario: Inference latency regression within budget

- **WHEN** the liquid glass switch is ON and LLM inference runs
- **THEN** inference end-to-end latency regression MUST be < 5% compared to switch OFF baseline
- **AND** if regression exceeds 5%, the system MUST apply parameter-level optimization (further downsampling / reduced lensing sample count) WITHOUT visual degradation, NOT degrade the effect

### Requirement: No impact on page transitions and animations

The liquid glass rendering MUST NOT impact page transitions, navigation animations, or unified component animations. The blur layer MUST follow `graphicsLayer` transforms (translate/scale/alpha) without RenderEffect rebuild. The `RenderEffect` MUST be applied to the bar background layer only, not to the content layer.

#### Scenario: Page transition with liquid glass bar

- **WHEN** the user navigates between pages with the liquid glass bar visible
- **THEN** the page transition animation MUST run at the same frame rate as without liquid glass
- **AND** the bar background RenderEffect MUST NOT rebuild during the transition

#### Scenario: Unified component animation with liquid glass

- **WHEN** a unified component animation runs (e.g. `UnifiedAnimatedVisibility` / `UnifiedCard` content size animation / chip press scale)
- **THEN** the animation MUST NOT be delayed or dropped by liquid glass rendering
- **AND** the bar background RenderEffect MUST NOT rebuild due to the component animation

### Requirement: LiquidGlassSettingsDataStore with default false

The system SHALL provide `LiquidGlassSettingsDataStore` storing `liquid_glass_enabled` (Boolean, default `false`). The DataStore MUST be registered in `AppContainer` and exposed via `LocalLiquidGlassEnabled` after reading the stored value at app launch.

#### Scenario: Fresh install default

- **WHEN** the app is freshly installed
- **THEN** `LiquidGlassSettingsDataStore.liquidGlassEnabled` MUST resolve to `false` (via `?: false`)

#### Scenario: Toggle persistence

- **WHEN** the user toggles the switch ON and restarts the app
- **THEN** `LiquidGlassSettingsDataStore.liquidGlassEnabled` MUST persist as `true`
- **AND** `LocalLiquidGlassEnabled.current` MUST initialize to `true` on next launch

### Requirement: Liquid glass switch UI in More Settings visual effects group

The system SHALL render the liquid glass switch in the More Settings page under a "视觉效果" group label, using `UnifiedSwitch`. The switch MUST be visible ONLY on API 33+ devices (the entire visual effects group MUST NOT render on API < 33). The switch subtitle MUST include a note about potential performance impact.

#### Scenario: Switch visible on API 33+

- **WHEN** the device runs API 33+ and the user opens More Settings
- **THEN** the "视觉效果" group with the liquid glass `UnifiedSwitch` MUST be visible
- **AND** the switch subtitle MUST contain a performance impact note

#### Scenario: Switch hidden on API 31-32

- **WHEN** the device runs API 31-32 and the user opens More Settings
- **THEN** the "视觉效果" group MUST NOT render
- **AND** no liquid glass switch UI MUST be visible

### Requirement: Dead code cleanup TopBarFrostedHorizontalPlate

The system MUST remove the dead `TopBarFrostedHorizontalPlate` (FrostedChrome.kt, no call sites) during this change.

#### Scenario: TopBarFrostedHorizontalPlate removed

- **WHEN** implementation is complete
- **THEN** `TopBarFrostedHorizontalPlate` MUST NOT exist in the codebase
- **AND** no compile errors MUST occur due to its removal
