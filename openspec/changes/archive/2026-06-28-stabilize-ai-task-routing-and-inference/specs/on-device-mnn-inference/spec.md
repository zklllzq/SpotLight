## ADDED Requirements

### Requirement: NPU inference telemetry separates backend and scheduling costs

On-device LLM telemetry MUST separate backend generation metrics from application scheduling costs for NPU performance diagnosis.

#### Scenario: On-device generation completes
- **WHEN** an on-device LLM generation completes
- **THEN** telemetry MUST include backend, prompt length, generated token count, prefill time, decode time, sample time when available
- **AND** telemetry MUST expose relevant application costs such as load, warmup, wait-for-idle, reset, retry, fallback, and inter-task gap when they occur

#### Scenario: Backend fallback occurs
- **WHEN** generation falls back from NPU to OpenCL or CPU
- **THEN** telemetry MUST record the final backend and the fallback reason
- **AND** NPU speed metrics MUST NOT be attributed to the fallback backend

### Requirement: NPU performance baseline is explicit

NPU prefill/decode performance validation MUST use an explicit baseline matrix instead of an unspecified chip-platform expectation.

#### Scenario: Baseline run is recorded
- **WHEN** NPU performance is evaluated
- **THEN** the record MUST include device model, backend mode, model slot, prompt profile, generated token count, cold or warm load state, OP_ENCODER state, and thermal/resource pressure notes when available

#### Scenario: Baseline is missing
- **WHEN** no valid baseline record exists for the target device and model profile
- **THEN** the change MUST NOT claim that NPU speed reached the platform target
- **AND** it MAY only claim observability or application-level bottleneck reduction

### Requirement: Continuous on-device task stability is measured

Consecutive on-device LLM tasks MUST be evaluated with distribution metrics rather than a single run.

#### Scenario: Consecutive task benchmark
- **WHEN** multiple on-device tasks run sequentially under the same slot and backend
- **THEN** validation MUST record p50 and p95 or equivalent distribution for prefill tokens/s, decode tokens/s, and wall-clock task duration
- **AND** the first cold run MUST be identified separately from warm consecutive runs

#### Scenario: Stability regression detected
- **WHEN** consecutive task speed variance exceeds the accepted threshold defined by the test plan
- **THEN** the implementation MUST expose whether the variance is associated with scheduling cost, backend fallback, thermal/resource pressure, or native metrics

### Requirement: Optimization must not regress stability protections

NPU performance optimizations MUST NOT remove existing stability protections unless tests prove the replacement preserves quality and compatibility.

#### Scenario: Reset or gap strategy changes
- **WHEN** implementation changes session reset, wait-for-idle, inter-task gap, model residency, or OP_ENCODER tuning behavior
- **THEN** tests MUST cover structured output quality, empty output recovery, timeout handling, and fallback behavior

#### Scenario: Tuning is unavailable or disabled
- **WHEN** NPU OP_ENCODER tuning is disabled, unavailable, or unsafe for the current window
- **THEN** generation MUST still follow the existing safe fallback behavior
- **AND** telemetry MUST record that tuning was skipped
