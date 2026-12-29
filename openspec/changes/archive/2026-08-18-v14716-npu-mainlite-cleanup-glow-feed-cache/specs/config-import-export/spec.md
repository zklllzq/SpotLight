## ADDED Requirements

### Requirement: Import strips NPU and Main Lite fields

个人配置导入 MUST 丢掉 NPU 档位、Embedding NPU 模式、Main Lite 路径/variant 等字段，MUST NOT 导入后再以旧 NPU/Lite 运行。导入后端侧 MUST 只可能指向 Main + CPU/OpenCL/自动（无 NPU）。

#### Scenario: Legacy export with MAIN_LITE

- **WHEN** 导入含 `MAIN_LITE` 或 main_lite 路径的配置
- **THEN** 系统 MUST 丢弃这些字段
- **AND** variant MUST 视为 MAIN（若 Main 未部署则端侧不可用）

#### Scenario: Legacy export with NPU tier

- **WHEN** 导入含 NPU forced_level 或 embedding npu 模式
- **THEN** 系统 MUST 丢弃或规范为 CPU（无 OpenCL）或自动/OpenCL（有 OpenCL）
- **AND** MUST NOT 尝试 NPU 加载
