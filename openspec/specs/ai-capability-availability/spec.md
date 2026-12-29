# ai-capability-availability Specification

## Purpose
Rules for forcing AI capability ModelChoice to DISABLED when cloud API key or on-device model slots become unavailable, including process-scoped observation so settings page lifetime is not required.

## Requirements

### Requirement: Config loss forces DISABLED by matrix

When cloud API key or required model slots transition from valid to invalid, the system MUST set affected capability choices to DISABLED according to the availability matrix, preserve last choice for restore, and MUST NOT require the AI settings screen to be open. Auto-disable MUST only run on valid-to-invalid transitions, MUST NOT invent a first-frame default-off flash, and MUST NOT auto-disable solely because a non-empty key fails format validation.

#### Scenario: Blank API key disables cloud choices

- **WHEN** the effective cloud API key transitions from non-blank to blank after trim
- **THEN** capabilities using CLOUD_ONLY, ON_DEVICE_WHEN_OFFLINE, and podcast CLOUD_TEXT_SYSTEM_TTS MUST become DISABLED, except podcast CLOUD_ONLY and podcast ON_DEVICE_WHEN_OFFLINE which follow the Volc account rather than the DeepSeek key
- **AND** last choice for those rows MUST remain available for later restore

#### Scenario: Main undeployed disables on-device choices

- **WHEN** the Main model slot transitions from deployed to undeployed
- **THEN** capabilities that require Main with ALWAYS_ON_DEVICE or ON_DEVICE_WHEN_OFFLINE MUST become DISABLED

#### Scenario: Process-scoped writer

- **WHEN** the configuration loss happens while the AI capability settings screen is not composed
- **THEN** DISABLED MUST still be persisted by the process-scoped availability writer

### Requirement: 能力管理不再展示回顾与认知洞察行

AI 能力管理 MUST NOT 再展示「AI 回顾与认知洞察」整行。读后回顾、认知地图、兴趣漂移 MUST 并进画像任务，MUST NOT 再作为可单独开关的能力行出现。

#### Scenario: 打开能力管理看不到该行

- **WHEN** 用户打开 AI 能力管理
- **THEN** MUST NOT 看到「AI 回顾与认知洞察」行
