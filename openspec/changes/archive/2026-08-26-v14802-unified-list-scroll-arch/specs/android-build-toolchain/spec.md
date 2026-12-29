## ADDED Requirements

### Requirement: 1.4.8.02 version pin

After this change ships, the main app MUST pin `versionName` to `1.4.8.02` and `versionCode` to `14802`. `targetSdk` / `compileSdk` / `minSdk` MUST remain as left by 1.4.8.01 unless a later authorized change says otherwise. Historical pin tests for prior versions MUST remain.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts`
- **THEN** `versionName` MUST be `1.4.8.02`
- **AND** `versionCode` MUST be `14802`

#### Scenario: Version pin guard test

- **WHEN** `V14802VersionPinGuardTest` (or equivalent) runs
- **THEN** it MUST assert the 1.4.8.02 / 14802 pins
- **AND** prior version pin guard tests MUST remain as historical pins

### Requirement: 1.4.8.02 glass and ANR regression gate

Delivery of 1.4.8.02 list-scroll work MUST pass: `AnrNoDegradeVisualMotionRegressionTest`, `LiquidGlassBlurBackendAnrRegressionTest`, `InteractiveChromePressBlurNoTintOnlyRegressionTest`, `UnifiedTagPressTransformRegressionTest`, and `UnifiedDialogWidthRegressionTest`.

#### Scenario: ANR suite green before install claim

- **WHEN** claiming this change ready for debug install verification
- **THEN** the listed ANR/glass unit tests MUST have passed on the release unit test variant
