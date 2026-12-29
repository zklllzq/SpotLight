# power-thermal-telemetry Specification

## Purpose
TBD - created by archiving change v14710-foreground-power-thermal. Update Purpose after archive.

## Requirements

### Requirement: Power thermal telemetry emission

The system SHALL emit structured power/thermal telemetry logs via `android.util.Log.i` with tag `LightSpot/Power`, visible in both release and debug builds. Telemetry SHALL NOT be gated by `BuildConfig.DEBUG`.

#### Scenario: Foreground heartbeat

- **WHEN** app is in foreground and interactive
- **THEN** system emits one `LightSpot/Power` `Log.i` line every 30 seconds containing fields: `thermal`, `battPct`, `battTempC`, `powerMw`, `powerSave`, `interactive`, `residency`, `prevecMode`, `sustainedBoost`, `hdrGlowMounted`, `liquidGlass`

#### Scenario: Background heartbeat stop

- **WHEN** app transitions to background (non-interactive)
- **THEN** system stops the 30s heartbeat and emits one state-change line

#### Scenario: Thermal status change

- **WHEN** `PowerManager` thermal status changes (any level)
- **THEN** system emits an immediate `Log.i` line with the new status and throttled flag (`status >= MODERATE`)

#### Scenario: Battery state change

- **WHEN** `ACTION_BATTERY_CHANGED` broadcast is received
- **THEN** system emits an immediate `Log.i` line with updated `battPct`, `battTempC`, `powerMw`

#### Scenario: Power save mode change

- **WHEN** `PowerManager.isPowerSaveMode` toggles
- **THEN** system emits an immediate `Log.i` line with the new `powerSave` value

### Requirement: Telemetry field sourcing

The system SHALL source telemetry fields from existing infrastructure without duplicating domain logic.

#### Scenario: Instant power reuse

- **WHEN** `powerMw` field is populated
- **THEN** system reuses `readInstantDevicePowerMw` from `DevicePowerSampling` and does not implement a second battery-current reader

#### Scenario: Residency and prevec mode sourcing

- **WHEN** `residency` and `prevecMode` fields are populated
- **THEN** system reads from `OnDeviceModelResidencyController` and `PreVecRunModeGate` state without subscribing glass chrome to inference state (mem-101)

### Requirement: Log retention for release

The system SHALL ensure `Log.i` calls under tag `LightSpot/Power` are preserved in release builds.

#### Scenario: ProGuard retention

- **WHEN** release build runs
- **THEN** `Log.i` calls under `LightSpot/Power` are not stripped by R8/ProGuard and the tag remains stable

### Requirement: UID logcat pull script

The system SHALL provide a thin wrapper script `scripts/pull-power-thermal-log.sh` that pulls LightSpot release/debug logs by UID (not by PID) and writes to a local file.

#### Scenario: Pull with time window

- **WHEN** user runs `scripts/pull-power-thermal-log.sh --out <path> -T "<MM-DD HH:MM:SS.mmm>"`
- **THEN** script resolves UIDs for `com.xmankevin.lightspot` and `com.xmankevin.lightspot.debug`, pulls `main/system/crash` buffers via `adb logcat --uid=`, and writes to `<path>`

#### Scenario: No pid-based pull

- **WHEN** script pulls logs
- **THEN** script never uses `adb logcat --pid=` or `pidof` (PID changes across cold start)

### Requirement: Log rotation guidance

The README SHALL document how to pull telemetry logs and the log rotation policy to avoid unbounded storage growth.

#### Scenario: README pull instructions

- **WHEN** user reads README
- **THEN** README contains a section describing how to run `pull-power-thermal-log.sh` and the log size/count rotation strategy

### Requirement: Shell dirty gate telemetry

The system SHALL emit a `LightSpot/Power` event when a shell frosted consumer transitions between live and frozen sampling state.

#### Scenario: Shell freeze transition

- **WHEN** a shell frosted consumer (top bar / bottom bar / rail / page edge fade) transitions live → frozen or frozen → live
- **THEN** system emits a `Log.i` line with `glassDirty=<role>` and `state=<live|frozen>` and the trigger reason (scroll-idle / overlay-open / overlay-closed / rotation / first-frame)

### Requirement: 推理运行时快照写入热控口径

推理任务完成时的运行时快照 SHALL 写入电池温度、CPU 限频比与热档等级（与热控 Governor 同一来源同一时机口径），快照采集 SHALL 在任务完成同步点执行而非异步滞后。

#### Scenario: 快照含温度三要素

- **WHEN** 端侧推理任务完成并写入历史记录
- **THEN** 快照含电池温度、限频比、热档三要素，且与任务结束时刻对应
