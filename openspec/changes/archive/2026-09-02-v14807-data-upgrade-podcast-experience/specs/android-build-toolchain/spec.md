## ADDED Requirements

### Requirement: 1.4.8.07 version pin

After 1.4.8.07 ships, the main app MUST pin `versionName` to `1.4.8.07` and `versionCode` to `14807`. Historical pin tests for 1.4.8.06 and earlier MUST remain. Historical 1.4.8.03 pin guards MUST lock the UPGRADE `{#upgrade-14803}` section and historical capabilities, MUST NOT require the current package to stay on 14803.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts` after this release
- **THEN** `versionName` MUST be `1.4.8.07`
- **AND** `versionCode` MUST be `14807`

#### Scenario: Historical 14803 guard stays on documents

- **WHEN** `V14803VersionPinGuardTest` (or equivalent) runs on 1.4.8.07
- **THEN** it MUST lock the 14803 UPGRADE anchor and historical capability names
- **AND** MUST NOT fail solely because current `versionName` is `1.4.8.07`

### Requirement: 1.4.8.07 Gradle wrapper pin

Current shipping toolchain MUST use Gradle Wrapper **9.7.1** with AGP 9.3.1. Historical 9.5.0 pins remain as 1.4.7.18 records.

#### Scenario: Wrapper is 9.7.1

- **WHEN** reviewing the Gradle Wrapper after this release
- **THEN** the wrapper version MUST be `9.7.1`
- **AND** AGP MUST remain `9.3.1`
