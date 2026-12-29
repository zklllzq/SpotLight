## MODIFIED Requirements

### Requirement: Liquid glass blur backend policy

Production glass SHALL be Solution C (Kyant Backdrop) only. Scheme B (Haze) and the global liquid glass switch (`LocalLiquidGlassEnabled`, `LiquidGlassSettingsDataStore`) SHALL NOT exist. All production resolve paths SHALL delegate to GlassSampleSession via GlassSampleBridge. Nested LayerBackdrop on dialogs, panels, and cards SHALL NOT be created. LocalSkipNestedGlassSampling SHALL NOT drop HDR glass sample slot merging (`withHdrGlassSampleBackdrops`).

#### Scenario: Nested skip still samples HDR stills

- **WHEN** chrome is inside UnifiedCard with SkipNested true and an HDR SurfaceView has reported a slot
- **THEN** glass resolve SHALL still merge HDR slots; badges and buttons MUST NOT sample an empty hole

#### Scenario: Scheme C menu from page

- **WHEN** UnifiedMenu opens
- **THEN** menu backdrop SHALL sample the current full page source, not a dedicated per-screen menu island and not Haze
