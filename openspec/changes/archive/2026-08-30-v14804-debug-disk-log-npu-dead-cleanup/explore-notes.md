---
type: Explore Notes
title: Explore — v14804-debug-disk-log-npu-dead-cleanup
description: Phase 1 探索结论（req-to-deliver）。Debug 会话落盘 + NPU 死路径清理。
tags: [req-to-deliver, explore, phase-1, debug-log, npu-cleanup]
timestamp: 2026-08-29T22:45:00+08:00
change: v14804-debug-disk-log-npu-dead-cleanup
---

# Explore — v14804-debug-disk-log-npu-dead-cleanup

## 元信息

| 项 | 值 |
|----|-----|
| 路径 | explore-then-analyst |
| graphify_bootstrap | **exists**（`graphify-out/graph.json` 已有，未 bootstrap） |
| investigator | **used**（源码 >150；主线程 grep + graphify query + [Locate NPU/log call sites](8f953b5b-03e8-4a5e-8047-ca6a35f96c76) 补全入口） |
| 版本 | **1.4.8.04** / versionCode **14804**（用户本 change 明示；覆盖 plan 原文 D13「不 bump」） |
| 文档 | README + UPGRADE 必刷（mem-083：须覆盖本会话全部大主题，禁薄摘要） |
| 输入 plan | `~/.cursor/plans/debug落盘log与npu死路径清理.plan.md`（D1–D15，D13 已覆盖） |
| surface | 有 UI（更多设置 Debug「调试」分组加按钮）；无新页 |

## 历史记忆核对

| mem | 结论 |
|-----|------|
| mem-135（拆 NPU 不得影响 CPU/OpenCL/Main） | **已核对** — 本 change 只拆胶水/死枝；加载序保留 OpenCL→CPU；禁改推理质量/输入正文（mem-010） |
| mem-142（驻留/预载/autoFallback 不得再走 NPU） | **已核对** — 与 D10 一致；安静窗勿再以 NPU 命名 |
| mem-034（争用单一来源，档位无 NPU） | **已核对** — 拆 JNI NPU 开关时不得旁路 `NativeInferenceContentionPolicy`；`embeddingTouchesNpu` 仍不得作让路条件 |
| mem-140（驻留仅 CPU） | **不适用** — 本 change 不改驻留开关语义 |
| mem-141 / mem-076 | **已核对** — 禁借本 change 拆 Backdrop/形变/tint-only/加回 Haze |
| mem-132 / mem-062 | **不适用** — 不改 mmap 触页、不改 prevec watchdog |
| mem-010 | **已核对** — 禁止用缩短 LLM 输入换性能 |
| mem-042 | **已核对** — 实现禁擅自 restore / 对照 HEAD |
| mem-083 | **已核对** — UPGRADE/README 须写清：会话落盘、变体表、NPU 手续拆除、不关 MNN_QNN |
| mem-180 / 188 / 181 | **已核对** — 流程；与需求无冲突 |
| mem-151 / 145 / 176 | **不适用** — 不并行 Kotlin compile；不升工具链；非岛/HDR 四支柱门禁 |
| 流程偏好 mem-182 | **已核对** — 新增 RegressionTest 须对应 memory 或 spec-drift |
| UI 边距/玻璃类 | **不适用** — 仅扩更多设置已有「调试」分组卡片，不动横滑边距/玻璃 |

## graphify 摘要

- **落盘**：`InferenceDiskLog` ↔ `init` / `mirror` / `exportToDownload` / `resolveDownloadMirrorFile` / `trimIfOversized`（community 415）；`AppContainer.init` 冷启动调用。
- **NPU 手续**：`QnnEnv.prepare` 写 `mnn_data/qnn_env.log`；CMake `qnn_probe` + `copy_qnn_libs` / `LIGHTSPOT_NPU_HEALTH_CPU_TWIN` 仍挂在 `lightspot_mnn_jni`。
- **加载死枝**：`LlmTaskRouter` → `MnnNative.setUseQnnNpu/setUseMtkNpu` → `mnn_jni.cpp` `g_use_*` / `npuHealthCheck` / `tryLoadWithBackend`。
- **档位**：`ForcedBackendTier.coerce` 已把 NPU→CPU（D12 保留）。
- **变体刷屏**：`PerfLog`（`LSPerf`）、`HomeTabTrace`（`LightSpot/HomeTab`）无 DEBUG 门。
- **导出样板**：`ConfigExportImport.exportToDownloads`（MediaStore.Downloads）；`DebugTtsReceiver.onExportInferenceLog` 现拷推理 log。

## ASCII 架构（本需求）

```
Debug 冷启动
  AppContainer.init
    ├─ InferenceDiskLog.init          今日：4MB + Download 镜像
    └─ IO: QnnEnv.prepare             今日：无 lib 仍写 qnn_env.log
         MnnNative.ensureLoaded

目标 Debug:
  AppContainer.init ──► DebugSessionLogStore (filesDir, 256MB 滚动)
       ├─ 本进程 logcat 泵
       └─ 推理路径 mirror（thin wrapper 可保留 InferenceDiskLog）
  更多设置「调试」──► zip 近 24h ──► MediaStore Downloads ──► 成功后清空会话文件
  升级一次性删旧 qnn_env.log / qnn_probe.log
  停 QnnEnv.prepare 空跑；JNI NPU 加载死枝删除；序仅 OpenCL→CPU

Release:
  无全量落盘；C3 失败/探针 Log 保留；任务历史 DataStore 不动
```

## 关键入口（≤15）

1. `AppContainer.init` — `InferenceDiskLog.init` + IO `QnnEnv.prepare`
2. `InferenceDiskLog` — Debug 推理落盘 + Download 镜像（须停镜像、并入会话 Store）
3. `QnnEnv.prepare` / `QnnEnv.Report` — `filesDir/mnn_data/qnn_env.log`
4. `app/src/main/cpp/qnn_probe.cpp` + `CMakeLists.txt` `add_library(... qnn_probe.cpp)`
5. `LlmTaskRouter` — `setUseQnnNpu` / `setUseMtkNpu`（约 L1454、L3256、L3499）
6. `MnnNative.kt` + `mnn_jni.cpp` / `mnn_jni_stub.cpp` — NPU JNI
7. `ForcedBackendTier` — `NPU` 常量 + `coerce`（D12 保留）
8. `MoreSettingsScreen` — Debug「调试」分组（HDR/Live/异常/OpenCL）
9. `ConfigExportImport.exportToDownloads` — MediaStore 样板（D8）
10. `DebugTtsReceiver.onExportInferenceLog` — 广播拷推理 log
11. `PerfLog` / `HomeTabTrace` — 两包 `Log.i`（C2 改只 Debug）
12. `InferenceTaskExecutionLogCapture` / History DataStore — **不清**（D7）
13. `PowerThermalTelemetry` / `ReleaseMinifyIntegrityProbe` / `TranslationFinalizeDiagnostics` / `ArticleWafObservability` — C3 两包保留
14. `scripts/setup-mnn-llm.sh` `-DMNN_QNN=ON` — **不改**（D11）
15. `app/build.gradle.kts` + README + UPGRADE — 1.4.8.04

### investigator 补全（超出上表 15 条）

| 符号 | 建议 | 备注 |
|------|------|------|
| `OnDeviceLlmDataStore` NPU tier strip | **keep** | D12 导入剥离 |
| `ConfigExportImport.normalizeCapabilityForcedLevels` → coerce | **keep** | D12 |
| `AutotestConfigurator` L1–3 → `ForcedBackendTier.NPU` | **change** | 改映射 GPU/CPU，勿再灌 NPU 档（mem-142） |
| `CMakeLists` `LIGHTSPOT_PACK_NPU_RUNTIME` / `copy_qnn_libs` | **keep** option | 默认 OFF，编译期；不关 MNN_QNN |
| `MainActivity` 调试回调接线 | **keep** | 新 zip 按钮可同组接线 |
| `InferencePerfLogger` `Log.i` | **keep** | C3 两包 |
| `UnifiedListScrollDiagnostics` / `HomeFeedScrollDiagnostics` / `V14717ResidencyDebugLog` | **keep** | 已 DEBUG |
| `InferenceDiskLog` 对象 | **change** | 并入会话 Store、停 Download 镜像；可留 thin wrapper（与「keep 符号」不矛盾） |
| `DebugTtsReceiver` 广播导出 | **待 STOP_1** | investigator 标 keep；去留仍未决 |

## 已锁定（来自 plan + 本 change 用户授权）

D1 Debug 全量落盘；D2 冷启动后台写；D3 停持续 Download 镜像；D4 256MB；D5 zip 24h；D6 更多设置 Debug 按钮；D7 清空只会话文件；D8 MediaStore；D9 停 qnn 写文件+升级删旧；D10 JNI/Kotlin NPU 加载死枝拆；D11 不关 MNN_QNN；D12 coerce 保留；**D13 覆盖为 bump 1.4.8.04**；D14 视觉禁区；D15 变体表。

作废：zip 带 qnn；qnn 两包落盘。

## 风险

| 风险 | 可能 | 影响 | 应对 |
|------|------|------|------|
| 拆 JNI NPU 误伤 OpenCL/CPU 加载 | 中 | 端侧不可用 | mem-135；加载序单测；不关 MNN_QNN |
| logcat 泵主线程/ANR | 中 | 卡顿 | 单后台线程；禁主线程写盘；禁降视觉顶 ANR |
| 256MB 填满私有存储 | 低 | 空间 | 滚动删最旧；zip 只 24h |
| Release 误开全量落盘 | 中 | 隐私/IO | `BuildConfig.DEBUG` 门 + 守卫单测 |
| 清空误删任务历史 | 低 | 丢产品数据 | D7 显式排除 DataStore |
| README 薄摘要 | 中 | mem-083 | 写 A+B+C 三块 |

## 未决（STOP_1 Ask）

1. **surface**：建议 `mobile-native`（Android 设置页按钮）。
2. **按钮文案**：plan 称「保存近期 log」；未书面钉死用词。
3. **`DebugTtsReceiver` 广播导出**：保留作 adb 辅路，或改为触发同一 zip，或删除。
4. plan 原文 D13「不 bump」vs 用户已授权 **1.4.8.04** — 探索按后者；需确认接受覆盖。

---

## 需求分析报告：Debug 会话 log 可带走 + NPU 空手续消失

### 1. 问题定义

真机排查常丢 logcat；现有推理落盘太窄且镜像公共 Download。同时产品已不跑 NPU，冷启动仍写「没打包」说明书，增加噪音与过时路径。需要：**Debug 能从冷启动攒会话、设置页打包带走**；**两包都不再做 NPU 检查/落盘**；**Release 不增加全量写文件**。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 开发者（主） | 丢 log 后仍能从手机拿出近 24h | ColorOS 配额；Download 镜像脏 |
| 自己用 Debug 包 | 按钮一键、成功后清盘 | 256MB 占空间 |
| Release 用户 | 不被全量落盘、设置无调试钮 | 误开隐私/IO |
| 后续 MNN 升级 | 拆的是胶水不是 vendor .so | 关 MNN_QNN 会挡升级 |

### 3. 约束

- 仅 Debug 全量落盘；无 `WRITE_EXTERNAL_STORAGE`；MediaStore Downloads。
- 清空不含任务历史/资讯缓存。
- 不关 `libMNN.so` 的 QNN 编译；不改视觉/动效。
- 版本 1.4.8.04；README/UPGRADE 写全主题。
- 禁 androidTest；TDD 单测 + installDebug。

### 4. 风险

见上表。产品策略上最大风险是「Release 也落盘」与「拆 NPU 时碰 CPU/OpenCL」。

### 5. 建议方向

1. **双通道 Debug 会话仓 + 设置 zip**（plan 方案 B）— 对齐已锁定 D1–D8。
2. **先拆 NPU 空手续与加载死枝**（方案 A）再动落盘 — 减少无用文件与 JNI 面。
3. **变体收口**（方案 C）— 高频对账只 Debug；失败/探针两包留。

不建议：Release 全量落盘；zip 整盘 256MB；把应用 `exec logcat` 当唯一源。

### 6. 待确认问题

与上文「未决」同：surface、按钮文案、广播导出去留、D13 覆盖确认。
