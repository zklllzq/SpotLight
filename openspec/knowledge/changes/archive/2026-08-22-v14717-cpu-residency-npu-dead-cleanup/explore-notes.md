---
type: Explore Notes
title: Explore — v14717-cpu-residency-npu-dead-cleanup
description: Phase 1 探索结论（req-to-deliver）。驻留仅 CPU + NPU 死管线清理。
tags: [req-to-deliver, explore, phase-1, residency, npu-cleanup]
timestamp: 2026-08-21T20:10:00+08:00
change: v14717-cpu-residency-npu-dead-cleanup
---

# Explore — v14717-cpu-residency-npu-dead-cleanup

## 元信息

| 项 | 值 |
|----|-----|
| 路径 | explore-then-analyst |
| graphify_bootstrap | **exists**（`graphify-out/graph.json` 已有，未 bootstrap） |
| investigator | **used**（源码 >150；explore 子代理定位入口与死枝） |
| 版本假设 | **1.4.7.17** / versionCode 14717；README + UPGRADE 必刷 |
| surface | 有 UI、无新页（设置开关文案） |

## graphify 摘要

- `OnDeviceModelResidencyController` ↔ `AppContainer.init` / `shouldSkipSummaryIdleUnload` / `start`
- `ForcedBackendTier` + `EmbeddingBackendPolicy`（AUTO→OpenCL→CPU；`strictNpuPlanOrNull` 恒 null）
- `OnDeviceNpuBackgroundGate` / `EmbeddingNpuGate` / `NativeInferenceContentionPolicy` 仍为热点节点

## ASCII 架构（本需求）

```
Settings Switch (modelResidencyEnabled, default true)
        │
        ▼
OnDeviceModelResidencyController
  wantRetain = residency && !pressure
  skipIdleUnloadFlag ──┬── idleUnloadScheduler (AppContainer)
                       ├── safeUnloadForRetry / EmbeddingResidencyHelper
                       └── (今日：不看 backend → OpenCL 也会 skip)
  wantPreload 边沿 ──► preloadSummaryForResidency
                         │  gates: queue / prevec / NpuBackgroundGate / non-AUTO
                         ▼
                    ensureEngineLoaded(MULTI_SUMMARY, forced=?)
                         │  AUTO → loadModelAutoFallback: NPU→retry→OpenCL→CPU  (死枝+误预载)
                         ▼
                    ensureEmbeddingLoaded()

目标：skip/preload 仅当有效 backend=CPU；AUTO 预载不得灌 OpenCL；NPU 枝删除
```

## 关键入口（≤15）

1. `OnDeviceLlmDataStore` — `MODEL_RESIDENCY_ENABLED`
2. `OnDeviceModelResidencyController`
3. `AppContainer` — residency + idleUnload + defer
4. `LlmTaskRouter` — preload / ensureEngine / autoFallback
5. `OnDeviceTaskQueue` — idleUnload / onAppResumed
6. `ResidencyRetryUnloadPolicy` — mmap buckets 含 npu
7. `EmbeddingResidencyHelper`
8. `ForcedBackendStrictLoadPolicy`
9. `OnDeviceNpuBackgroundGate` — 20s/45s
10. `LlmSettingsScreen` / `LlmSettingsViewModel` — 开关文案
11. `HomeViewModel.autoRefreshOnResume` — 驻留跳过刷新
12. `ForcedBackendTier` / `EmbeddingBackendPolicy`
13. `mnn_jni.cpp` + `MnnNative.kt` — NPU JNI 残留
14. `SearchHelper` — `ensureEmbeddingLoadedNpuOnly`
15. `app/build.gradle.kts` + README + UPGRADE

## 历史记忆核对

| mem | 结论 |
|-----|------|
| mem-076（禁削弱端侧驻留 / 热耗） | **待确认** — 本需求故意收窄 OpenCL 驻留；须 STOP_1 显式 accept override 驻留子句；**不得**借此关 Haze/拆形变/tint-only |
| mem-034（争用单一来源） | **已核对** — 清 NPU 档时须保留 CPU↔OpenCL 异档语义；`NativeInferenceContentionPolicy` 现 stub 需一并修 |
| mem-138（端侧单 running） | **已核对** — 不改单 running 铁律 |
| mem-042（禁擅自回滚） | **已核对** — 实现禁 git restore |
| mem-101（UI 保护窗） | **不适用** — 本 change 不改玻璃/chrome |
| 流程偏好 § | **不适用** — 暂无条目 |
| UI 边距/玻璃类 mem-001～081 等 | **不适用** — 除非误改 UI 壳 |

## NPU 死枝处置速览

| 类 | 例 | 处置 |
|----|-----|------|
| 可删 | `loadModelAutoFallback` NPU 枝；`ensureEmbeddingLoadedNpuOnly`；NPU tuning DataStore/UI；garbage 驱动 skip | 删/改 OpenCL→CPU |
| 仅改名 | `OnDeviceNpuBackgroundGate`→通用安静窗；`EmbeddingNpuGate` 可选 | 保留 20s/45s |
| 须保留迁移 | `ForcedBackendTier.coerce(NPU→CPU)`；mmap `npu/` 桶清理；`demoteNpu*` 导入 | 键/目录迁移保留 |
| JNI | `setUseQnnNpu` 等 | Kotlin 永不请求；JNI 显式拒绝优先于深删 |

## 风险

1. OpenCL 用户开关仍开、文案旧 → 以为常驻实际会卸  
2. AUTO 预载若仍走 fallback → 误灌 OpenCL（**须门控：预载仅 CPU**）  
3. 半拆 JNI → UnsatisfiedLinkError  
4. ContentionPolicy stub（wait≈ensureLoaded / yield 恒 true）与本 change 叠加  
5. Embedding 与 Main 同旗标：CPU-only 须两边一致 eligible

## 建议 change / surface

- OpenSpec delta：`on-device-mnn-inference` 驻留改为 **CPU backend only**；更新 preload skip reasons  
- UI：仅设置页开关文案（无新页）  
- 版本：1.4.7.17 + README + UPGRADE

---

## 需求分析报告：CPU 驻留限定与 NPU 死管线清理

### 1. 问题定义

OpenCL 端侧推理下，「后台预加载并常驻」导致 GPU 资源不释放、机身持续发热；NPU 运行时已移除，但驻留/回退/门控仍按 NPU 时代逻辑空跑并误导。核心问题：驻留收益与 OpenCL 热底不匹配，且死管线增加维护与错误预载成本。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 端侧 OpenCL 用户 | 推理后降温 | 开关开着仍热 |
| 端侧 CPU 用户 | 少等冷启动 | 关开关后每次 load+warmup |
| 设置页用户 | 文案可信 | 「常驻」对 GPU 无效却仍写常驻 |
| 维护者 | 无 NPU 死枝 | autoFallback / Gate 命名 / JNI 残留 |

### 3. 约束

- 用户已锁定：驻留仅 CPU；安静窗保留；全仓 NPU 死代码清理；**1.4.7.17** + README/UPGRADE  
- mem-076：不得借热耗削弱视觉/动效；驻留收窄须显式产品决策覆盖  
- Mobile：仅 installDebug + manual-qa；禁 androidTest  
- 禁止擅自回滚；TDD

### 4. 风险

| 风险 | 可能×影响 | 应对 |
|------|-----------|------|
| AUTO 预载误 OpenCL | 高×高 | 预载强制 CPU 或仅 eligible=CPU |
| mem-076 audit 判削弱驻留 | 中×高 | STOP accept override + delta spec |
| JNI 半拆闪退 | 中×高 | 永不请求 + 显式拒绝 |
| ContentionPolicy stub | 中×中 | 同 change 正修 CPU/OpenCL 档位语义 |
| 文案误导 | 高×中 | 设置文案改 CPU-only |

### 5. 建议方向（产品策略）

1. **按后端分流驻留（推荐）**：开关只服务 CPU；OpenCL 一律短空闲卸载 + 盘上 cache。  
2. **默认关开关**：降低 OpenCL 误开热底（与用户「常驻仅 CPU」可并存，默认值待 STOP）。  
3. **拆成两次 change**：先 CPU-only 驻留，后 NPU 死代码——用户已选一次交付最大包，不推荐。

### 6. 待确认问题

1. mem-076 驻留子句：是否正式 **accept override**（CPU-only 为产品决策）？  
2. AUTO 预载：强制只 load CPU，还是「仅当用户各能力强制档均为 CPU」才预载？  
3. 开关默认：保持 `true`（仅 CPU 生效）还是改为 `false`？  
4. JNI：优先「显式拒绝 NPU backend」还是「尽量删除 native 符号」？  
5. `NativeInferenceContentionPolicy` stub 是否纳入本 change must-fix？  
6. surface：`mobile-native`（设置文案）确认？
