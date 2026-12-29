# android-17-platform-compat

## Purpose

Android 17 targetSdk 行为兼容：Manifest NPU `uses-feature`、preemptive `network_security_config`（ECH/CT 按域兜底）、后台内嵌视频 pause（不干扰播客 FGS）、大屏 adaptive 布局回归守卫。
## Requirements
### Requirement: NPU uses-feature declared for Play compliance

The application manifest MUST declare NPU-related `uses-feature` entries required for Android 17 targetSdk compliance when shipping on-device LLM with NPU backends. The declaration MUST NOT remove existing hardware feature entries without migration notes in UPGRADE.

#### Scenario: Manifest contains NPU feature entry

- **WHEN** reviewing `AndroidManifest.xml` after this change
- **THEN** the required NPU `uses-feature` entry MUST be present
- **AND** `targetSdk` MUST be `37`

### Requirement: Network security config preemptive ECH CT fallback

The application MUST ship a `network_security_config` referenced from the manifest before ECH/CT failures are observed in production. Known HTTPS API domains MUST disallow cleartext. The config MUST NOT weaken the existing `usesCleartextTraffic=false` default.

#### Scenario: Manifest references network security config

- **WHEN** the release APK manifest is inspected
- **THEN** `android:networkSecurityConfig` MUST point to `res/xml/network_security_config.xml`
- **AND** that XML file MUST exist in the main source set

#### Scenario: Cleartext remains disabled globally

- **WHEN** default network security base config is evaluated
- **THEN** cleartext traffic MUST NOT be permitted for unspecified domains

### Requirement: Embedded video pauses on app background without stopping podcast playback

When the app transitions to background, embedded article or in-app WebView video players MUST pause. Podcast `MediaSessionService` playback with an active `mediaPlayback` foreground service MUST NOT be paused by this logic. Full-screen dedicated video activities MUST be excluded from the embedded pause coordinator.

#### Scenario: Background pauses embedded WebView video

- **WHEN** the user sends the app to background while an embedded WebView video is playing
- **THEN** the embedded player MUST pause
- **AND** no new foreground service type MUST be requested solely for pause

#### Scenario: Podcast continues in background

- **WHEN** podcast playback is active via `PodcastPlaybackService` and the user backgrounds the app
- **THEN** podcast audio MUST continue
- **AND** the embedded-video pause coordinator MUST NOT stop the media session

### Requirement: Large screen adaptive layout regression guard

Automated guards MUST assert that large-screen adaptive entry points (`AdaptiveScaffold`, `CandybarPortraitLock` sw600 threshold) remain wired without modifying frozen chip margin constants from unified-components policy.

#### Scenario: Regression test passes without margin changes

- **WHEN** `Android17LargeScreenRegressionTest` (or equivalent) runs
- **THEN** sw600 portrait lock and adaptive scaffold references MUST be present in source
- **AND** the test MUST NOT require changes to frozen TopBar/chip padding constants
