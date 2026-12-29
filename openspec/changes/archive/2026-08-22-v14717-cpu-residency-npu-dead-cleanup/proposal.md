---
type: Change Proposal
title: Proposal — v14717-cpu-residency-npu-dead-cleanup
description: CPU-only model residency, NPU dead-path cleanup, ContentionPolicy fix, 1.4.7.17 docs.
tags: [req-to-deliver, proposal, phase-3]
timestamp: 2026-08-21T20:25:00+08:00
change: v14717-cpu-residency-npu-dead-cleanup
---

## Why

OpenCL 端侧推理下，「后台预加载并常驻」会跳过空闲卸载，GPU 资源不释放、机身持续发热；预载在 AUTO 时还会灌 OpenCL。NPU 运行时已拆除，但路由/JNI/门控仍按 NPU 时代空跑，与规格「不得尝试 NPU」不一致，并增加维护与闪退风险。需要把驻留收窄为 **仅 CPU**，默认关开关，并清理死管线，同时正修 `NativeInferenceContentionPolicy` stub。

## What Changes

- **BREAKING（行为）**：模型驻留默认改为 **关**；升级将存量 `model_residency_enabled=true` **迁移写盘为 false**
- 驻留开关 **仅对 CPU** 生效：仅 CPU 可预载 Main、可跳过空闲卸载；强制 OpenCL 或 AUTO 将落 OpenCL 时 **禁止一切预载**（含 CPU）
- 预载若发生：路径 **强制 CPU load**（`force-cpu-only`），不得走 OpenCL fallback
- 设置页文案改为 CPU-only 说明（`android-native` UI，无新页）
- `HomeViewModel` 回前台跳过 Feed 刷新改为跟 **CPU 驻留实际生效**，非仅跟开关
- 拆除 NPU 死枝：`loadModelAutoFallback` 不得尝试 NPU；删除 `ensureEmbeddingLoadedNpuOnly` 等；安静窗改名保留 20s/45s；**JNI deep-delete**（删不干净则 **STOP 再 Ask**，禁止静默降级）
- mmap `npu/` 与无用 NPU DataStore 键 **本 change 迁移/清理**
- **must-fix**：`NativeInferenceContentionPolicy` 恢复可测的 CPU↔OpenCL 同档争用语义
- 版本 **1.4.7.17** / versionCode **14717**；README + UPGRADE **完整主题**（mem-083）
- **不**削弱 Haze / 按压形变 / tint-only（mem-076 仅 override 驻留子句）

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `on-device-mnn-inference`：驻留仅 CPU；默认关 + 迁移；预载/空闲卸载门控；NPU 死路径与 JNI 清理；遥测/跳过原因措辞；Home 刷新与驻留生效对齐；覆盖「不得为省电削弱驻留」旧条为 CPU-only 语义
- `pre-vectorization-runtime`：`NativeInferenceContentionPolicy` / `PreVecWorkBlockers` 争用语义与 NPU 命名/死枝收敛（与 mem-034 对齐到 CPU/OpenCL）

## Impact

- Kotlin：`OnDeviceModelResidencyController`、`AppContainer` idleUnload、`LlmTaskRouter`、`OnDeviceTaskQueue`、`EmbeddingResidencyHelper`、`HomeViewModel`、`LlmSettingsScreen`、DataStore 默认与迁移、强制档/Embedding 计划死枝、争用 Policy
- Native：`mnn_jni.cpp` / `MnnNative.kt` NPU 符号与分支深删（失败则 STOP）
- 测试：驻留 CPU/OpenCL 分支、迁移、ContentionPolicy、NPU 守卫扩展至 v14717
- 文档：README、UPGRADE 1.4.7.17 块
- **不在范围**：改玻璃/chrome；缩短 LLM prompt；androidTest；改 chip 边距

## 项目记忆合规

| 条目 | 遵守方式 |
|------|----------|
| mem-076 驻留子句 | STOP_1 `accept-override`：OpenCL 不再常驻；**禁止**借此关 Haze/拆形变/tint-only |
| mem-087 / anr 视觉 | tasks/单测写明禁视觉降级 |
| mem-135 NPU 拆除正交 | deep-delete 不得误伤 CPU/OpenCL 语义；误伤即 STOP |
| mem-034 争用单一来源 | Policy must-fix，禁散落等价判定 |
| mem-083 文档 | UPGRADE/README 完整主题 |
| mem-056 TDD | 行为变更同步单测 |
| mem-042 禁擅自回滚 | 半拆失败向前修或 Ask，禁止 restore |
| mem-138 单 running | 不改变「同时仅一个 generate/encode」 |
