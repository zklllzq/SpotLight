## MODIFIED Requirements

### Requirement: Navigation perf booster timeout end

`NavigationPerfBooster.onNavigationStart` SHALL guarantee a paired `onNavigationEnd` for every start, including non-article-content transitions. For non-`articleContentTransition` starts, a default safe timeout SHALL schedule `onNavigationEnd` (cancelable by an explicit `onNavigationEnd` call) to prevent `Window.setSustainedPerformanceMode(true)` from staying on indefinitely.

#### Scenario: Non-article start auto-ends

- **WHEN** `onNavigationStart` is called without `articleContentTransition=true`
- **THEN** a default safe timeout (800–1500ms range) schedules `onNavigationEnd` unless an explicit `onNavigationEnd` cancels it first

#### Scenario: Article path keeps manual end

- **WHEN** `onNavigationStart(articleContentTransition=true)` is called
- **THEN** existing manual/timeout end behavior is preserved; explicit `onNavigationEnd` cancels the auto-end runnable

#### Scenario: No sustained boost leak

- **WHEN** any navigation start path completes
- **THEN** `setSustainedPerformanceMode(false)` is guaranteed to run; `PowerThermalTelemetry.sustainedBoost` reflects the actual state

#### Scenario: Call site audit

- **WHEN** the change is implemented
- **THEN** all `onNavigationStart` call sites (MainActivity, LightSpotHomeTabPagerLayers, SettingsL2Content, InferenceTaskListScreen, ArticleHelper) are audited to ensure each path has an end or timeout
