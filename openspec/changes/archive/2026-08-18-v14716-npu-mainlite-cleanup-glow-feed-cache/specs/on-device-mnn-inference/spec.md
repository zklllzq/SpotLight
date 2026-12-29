## ADDED Requirements

### Requirement: NPU runtime fully removed

系统 MUST NOT 打包、加载或暴露 LLM/embedding 的 NPU 运行环境（QNN/NeuroPilot so、NPU 档位、NPU tip、NPU 推理后端）。CMake MUST NOT `copy_qnn_libs` / `copy_neuropilot_libs`。覆盖安装后设备上 MUST 无 QNN/NeuroPilot 应用 so（升级校验）。CPU 与 OpenCL 路径 MUST 保持可运行且语义不变。

#### Scenario: APK has no NPU native libs

- **WHEN** 构建 1.4.7.16 debug/release APK
- **THEN** jniLibs MUST NOT 含 QNN/NeuroPilot 运行库
- **AND** 设置页 MUST NOT 出现 NPU 选项或 NPU 不可用 tip

#### Scenario: Upgrade leaves no NPU so on device

- **WHEN** 用户从含 NPU so 的旧包覆盖安装 1.4.7.16
- **THEN** 应用私有 native 目录 MUST 不再存在对应 QNN/NeuroPilot so

### Requirement: Main Lite slot removed

系统 MUST 只保留 Main 槽。MUST 删除已部署 `main_lite/` 目录与 Main Lite 部署/运行实现。AI 能力管理 MUST NOT 再展示端侧模型 Main/Main Lite 选项卡片；端侧默认使用 Main。历史 `MAIN_LITE` variant MUST 升级写盘为 MAIN。仅有 Lite、无 Main 时，端侧能力 MUST 不可用，并 MUST 提示用户导入 Main。Main 槽加载与调用语义 MUST 不变。

#### Scenario: Settings has only Main

- **WHEN** 用户打开端侧模型与 AI 能力管理
- **THEN** MUST NOT 出现 Main Lite 卡片或端侧模型双选项
- **AND** 端侧推理 MUST 只解析 Main 权重路径

#### Scenario: Lite-only device after upgrade

- **WHEN** 升级前仅部署 Main Lite 且无 Main
- **THEN** 系统 MUST 删除 Lite 目录
- **AND** 端侧能力 MUST 不可用并提示导入 Main

### Requirement: CPU-only hides backend rows

当设备 `openClSupported == false` 时，AI 能力管理中的端侧后端选项行与预向量化后端选项行 MUST 整行隐藏，并 MUST 将 ForcedBackendTier 与 EmbeddingBackendMode 写盘为 CPU。OpenCL 探测完成前这两行 MUST 隐藏；探测到支持 OpenCL 后再显示。Vulkan MUST NOT 暴露。

#### Scenario: No OpenCL hides rows and persists CPU

- **WHEN** `openClSupported` 为 false
- **THEN** 端侧后端与预向量化后端行 MUST 不可见
- **AND** 运行 MUST 只走 CPU

#### Scenario: Probe pending hides rows

- **WHEN** OpenCL 尚未探测完成
- **THEN** 上述两行 MUST 保持隐藏
- **AND** MUST NOT 先闪出 NPU/OpenCL 选项

## MODIFIED Requirements

### Requirement: Four-tier forced backend per AI capability

Each AI capability MUST support forced backend tiers with labels: **自动 / GPU（OpenCL）/ CPU**. NPU MUST NOT be a selectable or stored runtime tier after migration. GPU（Vulkan） MUST NOT be exposed in settings or routing. Legacy stored NPU values MUST migrate to CPU.

#### Scenario: Legacy five-tier migration

- **WHEN** a user upgrades from a build storing forced_level=2 (Vulkan), 3 (OpenCL), or 4 (CPU) under the old five-tier schema
- **THEN** Vulkan MUST map to GPU（OpenCL）(value 2), OpenCL MUST map to value 2, and CPU MUST map to value 3

#### Scenario: Forced OpenCL load

- **WHEN** user selects GPU（OpenCL）(value 2) for a capability and loads Main model
- **THEN** the router MUST set OpenCL for that load attempt and MUST NOT enable Vulkan
- **AND** the router MUST NOT attempt NPU

#### Scenario: Stored NPU demoted

- **WHEN** stored forced_level is the former NPU tier
- **THEN** the system MUST persist CPU and MUST NOT load NPU

### Requirement: Main auto fallback order

In **自动** (value 0) mode, Main model loading MUST attempt backends in order: **OpenCL → CPU**. The system MUST NOT attempt NPU.

#### Scenario: Auto mode without OpenCL

- **WHEN** auto mode loads Main model and OpenCL is unavailable
- **THEN** CPU MUST be used
- **AND** NPU MUST NOT be attempted

### Requirement: Main forced GPU failure fallback

When user explicitly selects GPU（OpenCL） for Main and that GPU load fails **without** native crash, the app MUST fall back to CPU and MUST surface a Toast.

#### Scenario: Forced OpenCL unavailable without crash

- **WHEN** GPU（OpenCL） is selected and OpenCL load fails gracefully (not SIGSEGV)
- **THEN** CPU fallback MUST occur and user MUST be notified

### Requirement: Embedding four-tier backend

Embedding settings MUST expose **自动 / GPU（OpenCL）/ CPU** only when OpenCL is supported; otherwise the embedding backend row MUST be hidden and mode MUST persist CPU. `EmbeddingBackendPolicy` MUST support OpenCL and CPU only (no Vulkan, no NPU). Imported `vulkan` or `npu` mode MUST normalize away (strip/migrate to CPU or OpenCL per import rules).

#### Scenario: Explicit Embedding GPU strict failure

- **WHEN** user selects GPU（OpenCL） for Embedding and that backend fails to load
- **THEN** the operation MUST fail fast with user-visible error and MUST NOT silently fall back to CPU

#### Scenario: Embedding auto order

- **WHEN** Embedding auto mode runs
- **THEN** backend attempts MUST follow OpenCL → CPU
- **AND** MUST NOT include NPU
