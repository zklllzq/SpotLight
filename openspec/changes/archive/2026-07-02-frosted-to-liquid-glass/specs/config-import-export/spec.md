## ADDED Requirements

### Requirement: Liquid glass switch import and export

Personal configuration export MUST include `liquid_glass_enabled` (boolean) from `LiquidGlassSettingsDataStore`. Import MUST restore it via `?.let { setLiquidGlassEnabled(it) }` (范式 A: nullable field + let-writeback). `CONFIG_VERSION` MUST remain `1`. Cross-API import semantics: when a package exported from an API 33+ device (switch=true) is imported on an API 31-32 device, the DataStore value MUST be respected (true) but rendering MUST use Solution B (API<33 dispatch), with no visual or runtime impact.

#### Scenario: Round-trip liquid glass switch

- **WHEN** the user enables the liquid glass switch on an API 33+ device and exports configuration
- **THEN** import on another API 33+ install MUST restore the switch to enabled
- **AND** `LocalLiquidGlassEnabled.current` MUST initialize to `true` on next launch

#### Scenario: Legacy package without liquid glass field

- **WHEN** the user imports a package that lacks `liquid_glass_enabled` (exported before this change)
- **THEN** import MUST succeed and MUST NOT overwrite the device's current `LiquidGlassSettingsDataStore` value
- **AND** the `liquidGlassEnabled` field MUST deserialize to `null` (Gson) and `?.let` MUST NOT execute

#### Scenario: Cross-API import with switch true on API 31-32

- **WHEN** a package with `liquid_glass_enabled=true` (exported from API 33+) is imported on an API 31-32 device
- **THEN** `LiquidGlassSettingsDataStore.liquidGlassEnabled` MUST be set to `true`
- **AND** rendering MUST still use Solution B (Haze-enhanced) because API<33 dispatches to Solution B regardless
- **AND** no crash or AGSL `RuntimeShader` invocation MUST occur on API < 33
- **AND** if the device later upgrades to API 33+, the switch MUST automatically become visible and effective
