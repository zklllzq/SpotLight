## ADDED Requirements

### Requirement: 1.5.0.07 toolchain pin

Current shipping toolchain MUST use AGP **9.5.0**, Kotlin **2.4.21**, Gradle Wrapper **9.9.1**, Java bytecode target **25**, NDK **30.0.16248370**, build-tools **37.0.0**, CMake **4.1.2**, Compose BOM **2026.09.00**. `versionName` MUST be `1.5.0.07` and `versionCode` MUST be `15007`. MNN MUST be built without Vulkan and without QNN. sqlite-vec MUST be tag `v0.1.10-alpha.4`. The SQLite amalgamation headers used to compile that extension MUST be **3.54.1**. The Gradle Wrapper bump from **9.8.2** to **9.9.1** MUST NOT change AGP, Kotlin, NDK, build-tools, CMake, Compose BOM, the Java bytecode target, or the native runtime pins. Historical pins for 1.4.9.14 and earlier MUST remain as records and MUST NOT require the current package to stay on those versions.

#### Scenario: Build files pin 1.5.0.07

- **WHEN** reviewing the build files after this release
- **THEN** `versionName` MUST be `1.5.0.07`
- **AND** `versionCode` MUST be `15007`
- **AND** AGP MUST be `9.5.0`
- **AND** Gradle Wrapper MUST be `9.9.1`
- **AND** the MNN setup script MUST NOT enable Vulkan or QNN

## MODIFIED Requirements

### Requirement: 1.4.9.14 toolchain and native runtime pin

The 1.4.9.14 toolchain pin is historical. That release used AGP **9.5.0**, Kotlin **2.4.21**, Gradle Wrapper **9.8.2**, Java bytecode target **25**, NDK **30.0.16248370**, build-tools **37.0.0**, CMake **4.1.2**, Compose BOM **2026.09.00**, `versionName` `1.4.9.14`, and `versionCode` `14914`. MNN was built without Vulkan and without QNN. sqlite-vec was tag `v0.1.10-alpha.4`. The SQLite amalgamation headers used to compile that extension were **3.54.1**. Current shipping pins are the 1.5.0.07 requirement. This requirement MUST NOT require the current package to stay on `1.4.9.14`, `versionCode` `14914`, or Gradle Wrapper **9.8.2**.

#### Scenario: Build files pin 1.4.9.14

- **WHEN** reviewing the 1.4.9.14 historical pin
- **THEN** that record MUST keep `versionName` `1.4.9.14`
- **AND** that record MUST keep `versionCode` `14914`
- **AND** AGP in that record MUST be `9.5.0`
- **AND** the MNN setup script MUST NOT enable Vulkan or QNN
- **AND** the current package MUST NOT be required to stay on `14914` or Gradle Wrapper `9.8.2`

### Requirement: 1.4.8.07 Gradle wrapper pin

As of 1.4.8.07 the wrapper pin was Gradle Wrapper **9.7.1** with AGP 9.3.1. That pin MUST remain a historical record and MUST NOT replace the current 1.5.0.07 pins. Historical 9.5.0 pins remain as 1.4.7.18 records.

#### Scenario: Wrapper is 9.7.1

- **WHEN** reviewing the Gradle Wrapper after this release
- **THEN** the wrapper version MUST be `9.7.1`
- **AND** AGP MUST remain `9.3.1`
