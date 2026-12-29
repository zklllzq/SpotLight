## ADDED Requirements

### Requirement: UnifiedTopBar frosted glass on API 31 and above

On Android API 31+, `UnifiedTopBar` MUST render its background as a semi-transparent frosted glass material using a component-local blur effect, not whole-page backdrop blur.

#### Scenario: API 31 plus home top bar

- **WHEN** the device runs API 31 or higher and `UnifiedTopBar` is shown on the home screen
- **THEN** the top bar background MUST appear as translucent frosted glass with gaussian blur applied to the bar's own background layer

#### Scenario: API 30 and below unchanged

- **WHEN** the device runs below API 31
- **THEN** `UnifiedTopBar` MUST retain the existing solid `primaryContainer` (or caller override) appearance without semi-transparency introduced by this change

#### Scenario: Article chrome uses same top bar

- **WHEN** article screen displays floating top chrome wrapping `UnifiedTopBar`
- **THEN** the same API 31+ frosted glass rules MUST apply consistently
