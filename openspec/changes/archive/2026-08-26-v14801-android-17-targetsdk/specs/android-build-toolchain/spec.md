## ADDED Requirements

### Requirement: 1.4.8.01 targetSdk 37 pin

After this change ships, the main app and macrobenchmark modules MUST pin `versionName` to `1.4.8.01`, `versionCode` to `14801`, and `targetSdk` to `37`. `compileSdk` MUST remain `37`. `minSdk` MUST NOT change.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts` and `macrobenchmark/build.gradle.kts`
- **THEN** `targetSdk` MUST be `37`
- **AND** `versionName` MUST be `1.4.8.01`
- **AND** `versionCode` MUST be `14801`

#### Scenario: Version pin guard test

- **WHEN** `V14801VersionPinGuardTest` runs
- **THEN** it MUST assert the 1.4.8.01 / 14801 / targetSdk 37 pins
- **AND** `V14720VersionPinGuardTest` MUST remain unchanged as historical pin

### Requirement: Release APK enables classical v3 signing only

Release signing configuration MUST enable v1, v2, and **classical v3** APK signing with the existing release keystore. Post-quantum v3.2 signing MUST NOT be enabled in this change.

#### Scenario: Gradle signing flags

- **WHEN** release `signingConfig` is reviewed
- **THEN** `enableV3Signing` MUST be `true`
- **AND** there MUST be no v3.2 / PQC signing flag enabled

#### Scenario: Overlay install certificate unchanged

- **WHEN** a release APK is built and verified with `apksigner verify --print-certs`
- **THEN** the signing certificate SHA-256 MUST match the previous public release built with the same keystore
- **AND** UPGRADE MUST document the verification step

### Requirement: Android 17 glass and ANR regression gate

TargetSdk 37 delivery MUST pass the existing glass/ANR regression suite before marking the change complete: `AnrNoDegradeVisualMotionRegressionTest`, `LiquidGlassBlurBackendAnrRegressionTest`, `InteractiveChromePressBlurNoTintOnlyRegressionTest`, `UnifiedTagPressTransformRegressionTest`, `UnifiedDialogWidthRegressionTest`.

#### Scenario: Five-suite unit gate

- **WHEN** claiming Android 17 regression pass
- **THEN** all five listed test classes MUST have been executed and passed on the release unit test variant
