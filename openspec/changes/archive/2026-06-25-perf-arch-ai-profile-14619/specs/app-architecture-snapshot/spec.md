# app-architecture-snapshot — delta (1.4.6.19)

## ADDED Requirements

### Requirement: MyAiProfile ViewModel boundary

我的习惯 page MUST use a dedicated ViewModel for profile and refresh state instead of reading `AppContainer` directly from Composables.

#### Scenario: Screen consumes UiState

- **WHEN** `MyAiProfileScreen` is displayed
- **THEN** profile data and refresh UI state MUST be provided by `MyAiProfileViewModel`
- **AND** navigation callbacks MUST remain orchestrated at Screen layer

#### Scenario: Design documents data flow

- **WHEN** developer reads change `design.md`
- **THEN** it MUST include MyAiProfile Screen → ViewModel → DataStore/Scheduler diagram

## MODIFIED Requirements

### Requirement: Architecture snapshot documented

This change MUST update the architecture snapshot in design artifact describing **MyAiProfile ViewModel** introduction as bounded Screen-layer cleanup, without full AppContainer removal from all screens.

#### Scenario: Developer reads design artifact

- **WHEN** a developer opens the change design document
- **THEN** they MUST find MyAiProfile data flow and explicit non-goals for full AppContainer migration
