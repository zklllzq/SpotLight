## ADDED Requirements

### Requirement: Pre-vectorization stall watchdog uses AlarmManager OnAlarmListener

Pre-vectorization stall recovery MUST schedule a bounded retry using `AlarmManager` with `OnAlarmListener` when progress stalls beyond the configured threshold. The alarm callback MUST only trigger the existing scheduler recovery path and MUST NOT bypass `PreVecWorkBlockers` or `NativeInferenceContentionPolicy`.

#### Scenario: Stall schedules alarm

- **WHEN** pre-vectorization remains in a stalled state beyond the configured watchdog threshold
- **THEN** the system MUST schedule an alarm via `PreVecAlarmWatchdog`
- **AND** the runtime state MUST record that an alarm-based retry is pending

#### Scenario: Alarm fires bounded recovery

- **WHEN** the alarm listener fires and blockers permit work
- **THEN** `PreVecScheduler` MUST attempt a bounded recovery action
- **AND** MUST NOT start unbounded concurrent encode batches

#### Scenario: Exact alarm unavailable degrades safely

- **WHEN** exact alarm permission or scheduling is unavailable on the device
- **THEN** the watchdog MUST fall back to the existing coroutine-based delay path
- **AND** MUST log the degradation reason
