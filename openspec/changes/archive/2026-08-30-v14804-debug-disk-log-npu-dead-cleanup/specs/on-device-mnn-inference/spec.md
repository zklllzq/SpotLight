## ADDED Requirements

### Requirement: No QNN ceremony log files

The app MUST NOT write `qnn_env.log` or `qnn_probe.log` on Debug or Release. `QnnEnv.prepare` MUST NOT run as an empty ceremony that records "runtime not packed". `qnn_probe` MUST NOT be invoked for load or health.

#### Scenario: Cold start writes no qnn env file

- **WHEN** the app starts and native libraries load
- **THEN** `filesDir/mnn_data/qnn_env.log` MUST NOT be created or appended

### Requirement: Upgrade deletes leftover qnn logs

On first run after upgrading to this version, the app MUST delete leftover `qnn_env.log` and `qnn_probe.log` from known private paths on both Debug and Release. Failure to delete MUST NOT crash startup.

#### Scenario: Old qnn env file removed

- **WHEN** a leftover `qnn_env.log` exists under `filesDir/mnn_data` after upgrade
- **THEN** that file MUST be deleted on first run of this version

### Requirement: NPU load glue removed before ship

Before release, the project MUST inventory Kotlin, JNI, CMake, Autotest, and runtime file-write paths that still attempt NPU load, health, or probe. After the inventory, those load/health/probe call sites MUST be removed so Main load order is OpenCL then CPU only. `ForcedBackendTier.NPU` coerce and config-import demotion to CPU MUST remain. Autotest forced levels MUST be only 0 auto / 1 OpenCL / 2 CPU and MUST NOT map to `ForcedBackendTier.NPU`. The prebuilt `libMNN.so` QNN compile flag MUST NOT be changed in this change. If CPU or OpenCL load behavior would regress, or the inventory is incomplete, the version MUST NOT ship.

#### Scenario: Autotest no longer selects NPU

- **WHEN** Autotest configures `--forced` levels 0, 1, or 2
- **THEN** the stored tier MUST be auto / OpenCL / CPU respectively
- **AND** MUST NOT be `ForcedBackendTier.NPU`
- **AND** MUST NOT map multiple legacy numbers onto the same backend

#### Scenario: APK CMake does not pack QNN or NeuroPilot

- **WHEN** the app native CMake configures the install package
- **THEN** it MUST NOT copy QNN or NeuroPilot runtime `.so` into the APK
- **AND** Gradle MUST NOT pass NPU SDK pack paths
- **AND** `scripts/setup-mnn-llm.sh` `MNN_QNN` compile flag MUST remain unchanged

#### Scenario: Router does not set QNN or MTK NPU flags

- **WHEN** Main or Embedding loads on CPU or OpenCL
- **THEN** the process MUST NOT call `setUseQnnNpu(true)` or `setUseMtkNpu(true)`

#### Scenario: Incomplete cleanup blocks ship

- **WHEN** NPU load or probe symbols remain reachable on the production load path
- **THEN** ship-gate verification MUST fail

### Requirement: Warmup session wipe zeros counters

After native warmup (`size=1`) and on `resetLlmSessionNative`, the process MUST wipe the LLM session while keeping weights and MUST zero `prompt_len` / `prefill_us` / `decode_us` / `sample_us`. A later user generate MUST start from a clean session. Empty JSON shells MUST NOT be treated as a terminal "retry is useless" condition.

#### Scenario: Warmup then first generate is clean

- **WHEN** OpenCL or CPU Main finishes warmup and then runs the first user generate
- **THEN** pre-init counters MUST show `prompt_len=0` and `prefill_us=0`
- **AND** the first generate MUST NOT inherit warmup history

## MODIFIED Requirements

### Requirement: NPU runtime fully removed

系统 MUST NOT 打包或加载 LLM/embedding 的 NPU 运行环境（QNN/NeuroPilot so、NPU 推理后端）。CMake MUST NOT `copy_qnn_libs` / `copy_neuropilot_libs`。覆盖安装后设备上 MUST 无新随包 QNN/NeuroPilot 应用 so。CPU 与 OpenCL 路径 MUST 保持可运行且语义不变。设置页既有 NPU 文案与 vocab MAY 按产品 `keep-all` 留下，但 MUST NOT 再作为可选或可存储的运行时档位，MUST NOT 再启用 NPU 加载。

#### Scenario: APK has no NPU native libs

- **WHEN** 构建 1.4.8.04 debug/release APK
- **THEN** jniLibs MUST NOT 含 QNN/NeuroPilot 运行库
- **AND** 设置页 MAY 保留既有 NPU 文案/vocab（keep-all）
- **AND** MUST NOT 提供可选择的 NPU 加载档
