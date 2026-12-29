# on-device-mnn-inference

## Purpose

On-device LLM and Embedding inference via MNN-LLM: version pin, backend tier selection, auto fallback order, and Embedding GPU strict semantics.

## Requirements

### Requirement: MNN version 3.6.0 build integration

The project MUST build and link MNN **3.6.0** for arm64-v8a via `scripts/setup-mnn-llm.sh`, including LightSpot llm encoder-cache patch re-application after checkout.

#### Scenario: Rebuild produces libMNN.so

- **WHEN** `bash scripts/setup-mnn-llm.sh --rebuild` completes successfully
- **THEN** `third_party/mnn/libs/arm64-v8a/libMNN.so` MUST exist and `./gradlew :app:assembleDebug` MUST succeed

#### Scenario: Patch failure blocks build

- **WHEN** auto-patch of llm encoder APIs fails
- **THEN** the setup script MUST exit non-zero and MUST NOT proceed with a silent stub native stack

### Requirement: Five-tier forced backend per AI capability

Each AI capability MUST support forced backend tiers with labels: **自动 / NPU / GPU（Vulkan）/ GPU（OpenCL）/ CPU** (values 0–4).

#### Scenario: Legacy GPU tier migration

- **WHEN** a user upgrades from a build storing forced_level=2 (old GPU) or 3 (old CPU)
- **THEN** level 2 MUST map to GPU（OpenCL）(value 3) and old CPU MUST map to value 4 without changing effective OpenCL preference

#### Scenario: Forced Vulkan load

- **WHEN** user selects GPU（Vulkan）(value 2) for a capability and loads Main model
- **THEN** the router MUST set Vulkan (not OpenCL) for that load attempt

### Requirement: Main auto fallback order

In **自动** (value 0) mode, Main model loading MUST attempt backends in order: **NPU → NPU retry → OpenCL → Vulkan → CPU**, with OpenCL before Vulkan.

#### Scenario: Auto mode on Qwen non-3 model

- **WHEN** auto mode loads a non-Qwen3 Main model and NPU is unavailable
- **THEN** OpenCL MUST be attempted before Vulkan (no Qwen3-only Vulkan shortcut)

### Requirement: Main forced GPU failure fallback

When user explicitly selects GPU（Vulkan） or GPU（OpenCL） for Main and that GPU load fails, the app MUST fall back to CPU and MUST surface a Toast (consistent with NPU failure UX).

#### Scenario: Forced Vulkan unavailable

- **WHEN** GPU（Vulkan） is selected and Vulkan load fails on device
- **THEN** CPU fallback MUST occur and user MUST be notified

### Requirement: Embedding five-tier backend

Embedding settings MUST expose the same five tier labels; `EmbeddingBackendPolicy` MUST support opencl and vulkan backends.

#### Scenario: Explicit Embedding GPU strict failure

- **WHEN** user selects GPU（OpenCL） or GPU（Vulkan） for Embedding and that backend fails to load
- **THEN** the operation MUST fail fast with user-visible error and MUST NOT silently fall back to CPU

#### Scenario: Embedding auto order

- **WHEN** Embedding auto mode runs on a supported SoC
- **THEN** backend attempts MUST follow NPU → OpenCL → Vulkan → CPU

### Requirement: Runtime version reporting

After upgrade, `MnnNative.getMnnCacheVersion()` MUST reflect MNN **3.6.0** for NPU garbage counter and cache invalidation logic.

#### Scenario: Post-upgrade cache version

- **WHEN** app runs on build 1.4.6.17 with rebuilt native libs
- **THEN** reported MNN cache version MUST differ from 3.5.0 baseline
