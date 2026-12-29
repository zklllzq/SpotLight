# on-device-mnn-inference — delta (1.4.6.18)

## ADDED Requirements

### Requirement: Model residency aware retry without unload

When model residency is enabled and retry is not due to OOM, slot switch, or explicit force unload, the router MUST reset the LLM session via `resetLlmSession` and MUST NOT call `unloadModel` on retry paths.

#### Scenario: Residency ON after generate failure

- **WHEN** model residency is ON and an on-device generate fails for any AI capability
- **THEN** the retry path MUST skip `unloadModel` and MUST attempt session reset before retry
- **AND** inference stage MUST record `unload_skipped` when unload is skipped

#### Scenario: OOM or slot switch still unloads

- **WHEN** retry is triggered due to resource pressure (`ResourcePressureState.anyPressure`), **non-routine** weight path change (excluding Main↔Main Lite and LLM↔Embedding routine multi-task), or explicit `forceUnload`
- **THEN** `unloadModel` MUST still be invoked on the affected engine

#### Scenario: Routine Main Lite and Embedding multi-task

- **WHEN** the user runs consecutive on-device tasks that switch between Main, Main Lite, and Embedding (e.g. summary then semantic search)
- **THEN** retry paths MUST NOT unload models solely due to that routine switch
- **AND** LLM and Embedding engines MAY remain loaded concurrently where the platform allows

### Requirement: Differentiated on-device failure messages

On-device failure messages MUST distinguish empty output, timeout, generation busy, and load failure across all AI capabilities.

#### Scenario: Empty generate output

- **WHEN** native generate returns empty string without load failure
- **THEN** the user-visible error MUST NOT solely state that the model is undeployed

#### Scenario: Generation busy

- **WHEN** `ensureEngineLoaded` aborts because generation is still active
- **THEN** the user MUST receive a busy/retry-later message distinct from load failure

### Requirement: GPU backend generate without prefix cache

When Main model runs on GPU (OpenCL or Vulkan), generate MUST NOT use prefix cache dual-generate paths that are incompatible with OpenCL KVMeta limitations.

#### Scenario: GPU auto fallback summary

- **WHEN** auto mode falls back to OpenCL or Vulkan for MULTI_SUMMARY chunked generate
- **THEN** prefix cache key MUST be ignored or disabled for that GPU session

### Requirement: GPU backend load without process crash

Forced or auto GPU (Vulkan/OpenCL) model load MUST NOT terminate the process with SIGSEGV during warmup or resize.

#### Scenario: Forced Vulkan cold load

- **WHEN** user selects GPU（Vulkan） and loads Main model on a supported device
- **THEN** the app MUST remain running and load MUST complete or fail gracefully with CPU fallback Toast

#### Scenario: Forced OpenCL cold load

- **WHEN** user selects GPU（OpenCL） and loads Main model
- **THEN** the app MUST NOT crash with native SIGSEGV during warmup

### Requirement: Embedding stack stability parity

Embedding on-device load, retry, and gate behavior MUST follow the same residency-aware retry policy as Main LLM for semantic search and background pre-vectorization.

#### Scenario: Embedding gate contention

- **WHEN** Embedding encode runs while Main model is loaded under residency
- **THEN** gate wait/retry MUST NOT silently return permanent failure without user-visible recovery path

### Requirement: MNN 3.6 runtime performance tuning

After stability fixes, the project MUST apply MNN 3.6 runtime tuning for decode/prefill latency and power on arm64-v8a without regressing stability requirements above.

#### Scenario: Post-fix inference observability

- **WHEN** on-device generate completes after 1.4.6.18 stability fixes
- **THEN** perf logging (tokens/s or stage timing) MUST remain available for manual comparison vs pre-fix builds

## MODIFIED Requirements

### Requirement: Main forced GPU failure fallback

When user explicitly selects GPU（Vulkan） or GPU（OpenCL） for Main and that GPU load fails **without** native crash, the app MUST fall back to CPU and MUST surface a Toast (consistent with NPU failure UX).

#### Scenario: Forced Vulkan unavailable without crash

- **WHEN** GPU（Vulkan） is selected and Vulkan load fails gracefully (not SIGSEGV)
- **THEN** CPU fallback MUST occur and user MUST be notified
