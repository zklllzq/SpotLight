# debug-ai-heap-scenarios Specification

## Purpose
Defines Debug-only AI heap scenario injection on More Settings, aligned with production anomaly heaps rather than retired inbox-card tips. Injected heaps are process-local.

## Requirements

### Requirement: Debug AI heap scenarios match production heaps

Debug More Settings MUST title the former 异常 TIPS block as AI 分流分组调试. Actions MUST inject production-shaped heaps (SURGE with 已读/忽略, ordinary heaps with 关注/合并) instead of inbox-card tips. Injected heaps MUST be process-local and MUST disappear after process death. Copy MUST NOT tell the user to look at 分流卡.

#### Scenario: Debug injects a surge heap not a tip card

- **WHEN** the user taps a debug action that used to inject an anomaly tip
- **THEN** the home AI list MUST show a SURGE heap with the current heap chrome
- **AND** MUST NOT show the retired inbox-card tip layout

#### Scenario: Debug inject does not survive process death

- **WHEN** a debug heap is visible and the process is killed
- **THEN** the next cold start MUST NOT restore that injected heap
