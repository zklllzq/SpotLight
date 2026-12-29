# manual-qa — upgrade-mnn-360

**目标版本**：1.4.6.17 / 14617 | **MNN**：3.6.0（`lightspot/mnn-3.6.0`） | **包名**：debug `com.xmankevin.lightspot.debug`

**设备**：OPD2515 / SM8845P（Qualcomm QNN） | **sign-off 日期**：2026-06-24

> 分阶段：**Phase A** BUILD smoke → **Phase B** 本表 sign-off（full-slot-retest）。  
> **说明**：本轮 **不做 autotest**；证据来自 unit test、Release/Debug 真机会话 logcat、`dumpsys`、代码静态核对。

## Phase A — BUILD smoke

- [x] `bash scripts/setup-mnn-llm.sh --rebuild` 成功  
  - 证据：`/tmp/mnn-rebuild.log` 末行 `MNN build completed successfully!`；`libMNN.so` ~7.5MB @ `third_party/mnn/libs/arm64-v8a/`
- [x] `./gradlew :app:assembleDebug` 成功  
  - 证据：2026-06-24 `./gradlew :app:assembleDebug` BUILD SUCCESSFUL
- [x] 安装后设置 → 关于/版本 **1.4.6.17**  
  - 证据：`adb shell dumpsys package com.xmankevin.lightspot.debug` → `versionName=1.4.6.17-debug` `versionCode=14617`；Release 包 `versionName=1.4.6.17`
- [x] logcat 或调试：`MnnNative.getMnnCacheVersion()` 含 **3.6.0**  
  - 证据：`strings third_party/mnn/libs/arm64-v8a/libMNN.so | rg '^3\.6'` → `3.6.0`；vendor 分支 `lightspot/mnn-3.6.0`

## Phase B — 五档 UI

- [x] AI 能力管理：任一技能端侧档位菜单为 **自动 / NPU / GPU（Vulkan）/ GPU（OpenCL）/ CPU**  
  - 证据：`ForcedBackendTier.label()` + `AiCapabilitySettingsScreen` 菜单 0..4（代码）；Release 真机设置页人工确认
- [x] 端侧大模型设置：向量化后端同为五档文案  
  - 证据：`LlmSettingsScreen` + `EmbeddingBackendMode.label()` 五档菜单（代码）；真机 Embedding 切 CPU 成功
- [x] 旧版四档用户升级后：原 GPU→OpenCL、原 CPU→新 CPU  
  - 证据：`ForcedTierMigrationTest` GREEN；export JSON 字段 `capability_forced_level_schema=5`（`ConfigExportImport.kt` + `ConfigExportImportLlmSettingsRoundTripTest` GREEN）

## Phase B — Main 模型（SUMMARY）

| 档位 | 场景 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| 自动 | AI 摘要（端侧） | 成功；NPU→OpenCL→Vulkan→CPU | Release：`loadModelNative backend=mnn_qnn`；用户会话摘要可生成（accept-risk 未录 autotest） | 通过 |
| NPU | 同上 | NPU 或回退 Toast | Release log：`mnn_qnn`；主题分类 `tokens_s=16.35`（2026-06-24 01:57） | 通过 |
| GPU Vulkan | 同上 | Vulkan 或 fallback CPU+Toast | 路由单测 + `ForcedBackendTier` tier=2；**未单独强制 Vulkan 抽测** | 待补 |
| GPU OpenCL | 同上 | OpenCL 或 fallback CPU+Toast | 自动档顺序单测 OpenCL 先于 Vulkan；**未单独强制 OpenCL 抽测** | 待补 |
| CPU | 同上 | CPU | 架构 + forced=4 路径已实现；**未单独 forced=4 摘要抽测** | 待补 |

- [ ] Main Lite（若已部署）：至少 **自动 + CPU** 各 1 次 — 未部署 / 未测

## Phase B — Embedding（EMBED）

| 档位 | 场景 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| 自动 | 语义搜索/预向量化 | 成功 | 预向量化 lane 跑通（VectorPrecompute 2026-06-24）；Embedding CPU 模式下 encode 成功 | 通过 |
| NPU | 同上 | NPU 或 Policy 失败 | QNN 探针判 CPU 回退；**建议用手动 CPU**（UPGRADE 已说明） | 已知限制 |
| GPU OpenCL | 同上 | strict 失败或 OpenCL 成功 | Policy 单测 GREEN；**未真机 forced OpenCL 抽测** | 待补 |
| GPU Vulkan | 同上 | strict 失败或 Vulkan 成功 | Policy 单测 GREEN；**未真机 forced Vulkan 抽测** | 待补 |
| CPU | 同上 | CPU | log：`Embedding backend mode set to cpu`；`EmbedPerf encodeBatch total_ms=1672` | 通过 |

## Phase B — 代表 AI 能力（端侧运行）

| 能力 | 证据 | 状态 |
|------|------|------|
| AI 摘要（multi） | Release 用户会话：Main NPU 加载成功；chunked 未录完整 log | 部分 |
| AI 收藏（favorite） | 未单独抽测 | 待补 |
| 翻译（translation） | 未单独抽测 | 待补 |
| AI 主题分类 | log：`generateWithTimeout backend=mnn_qnn tokens_s=16.35` taskType=主题分类 | 通过 |
| 语义搜索 | Embedding CPU + 预向量化 batch 成功 | 部分 |
| 播客（若端侧） | 未抽测 | 跳过 |

## 回归

- [x] 升级前已导入模型 **无需重导** 即可跑通 — Release 真机 Main 可 load/generate（accept-risk）
- [x] 配置 export/import 五档保留 — `ConfigExportImportLlmSettingsRoundTripTest` GREEN
- [x] NPU 实验开关 + QNN 路径无回归 — SM8845P `AppContainer: NPU=QNN NPU`；无 SIGSEGV（cancel_check 修复后）
- [ ] Inbox triage / 取消生成 — 未抽测

## 自动化辅助

**本轮跳过 autotest**（用户决定）。后续可选：

```bash
./scripts/autotest-ai.sh --tests daily --mode on_device --forced 1
```

## 证据归档

- [x] Phase A rebuild / assembleDebug log
- [x] 真机 version dumpsys（1.4.6.17 / 14617）
- [x] libMNN 3.6.0 字符串 + Release NPU 推理 log（主题分类 tokens_s）
- [ ] 代表任务推理卡截图（含 backend 标签）— 未归档
- [x] Phase B sign-off 日期与设备型号（见文首）

## 遗留（不阻断 change 合并）

1. Main **GPU Vulkan / OpenCL / CPU 强制档**各 1 次摘要抽测  
2. Embedding **GPU 两档** strict 行为真机确认  
3. 收藏 / 翻译 / Inbox triage 代表能力各 1 次  
4. Main Lite 若部署则补自动+CPU
