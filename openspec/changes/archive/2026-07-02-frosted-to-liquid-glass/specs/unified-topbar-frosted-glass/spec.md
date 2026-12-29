## MODIFIED Requirements

### Requirement: UnifiedTopBar frosted glass on API 31 and above

On Android API 31+ (now the minimum supported API), `UnifiedTopBar` MUST render its background as a liquid glass material. The background layer MUST delegate to `LiquidGlassBackgroundLayer` which dispatches to Solution B (Haze-enhanced, default) or Solution C (AGSL, switch ON + API 33+) based on `LocalLiquidGlassEnabled` and API level. The previous API ≤ 30 solid fallback branch MUST be removed (minSdk is now 31). Solution B style parameters MUST be upgraded to `blurRadius=28dp` / `noiseFactor=0.06` / multi-layer tint (base color + top white highlight) + rim light Canvas edge highlight.

#### Scenario: API 31 plus home top bar

- **WHEN** the device runs API 31 or higher and `UnifiedTopBar` is shown on the home screen
- **THEN** the top bar background MUST appear as translucent liquid glass via `LiquidGlassBackgroundLayer`
- **AND** on API 31-32 or switch OFF, MUST use Solution B (Haze-enhanced) with `blurRadius=28dp` / `noiseFactor=0.06` / multi-layer tint + rim light
- **AND** on API 33+ with switch ON, MUST use Solution C (AGSL single-pass lensing + Fresnel specular + rim light)

#### Scenario: API 30 and below no longer supported

- **WHEN** the device runs below API 31
- **THEN** the app MUST NOT install (minSdk=31)
- **AND** the previous API ≤ 30 solid `primaryContainer` fallback branch MUST be removed from the rendering code

#### Scenario: Article chrome uses same top bar

- **WHEN** article screen displays floating top chrome wrapping `UnifiedTopBar`
- **THEN** the same liquid glass rendering rules MUST apply consistently via `LiquidGlassBackgroundLayer`
