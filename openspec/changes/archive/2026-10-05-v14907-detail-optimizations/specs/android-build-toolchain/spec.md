## ADDED Requirements

### Requirement: 1.4.9.07 version and Backdrop 2.0.1 pin

After this change, `app/build.gradle.kts` MUST pin `versionName` to `1.4.9.07` and `versionCode` to `14907`. `gradle/libs.versions.toml` MUST pin Kyant `backdrop` to `2.0.1`. The bump MUST NOT change the glass scheme away from Kyant Backdrop, MUST NOT reintroduce Haze, and MUST NOT change Compose BOM `2026.08.00` unless the 2.0.1 artifact fails to compile against it. If 2.0.1 does not compile against the current BOM, the change MUST stop on that incompatibility and MUST NOT strip Backdrop to go green. Historical version pin requirements MUST remain.

#### Scenario: Gradle pins readable

- **WHEN** reviewing the build files after this change
- **THEN** `versionName` MUST be `1.4.9.07`
- **AND** `versionCode` MUST be `14907`
- **AND** backdrop MUST be `2.0.1`

#### Scenario: Incompatible Backdrop does not strip glass

- **WHEN** backdrop 2.0.1 fails to compile with Compose BOM `2026.08.00`
- **THEN** the build MUST remain failed until the pin is compatible
- **AND** the glass implementation MUST still be Kyant Backdrop
