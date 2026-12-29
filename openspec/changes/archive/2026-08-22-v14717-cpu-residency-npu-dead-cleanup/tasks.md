# Tasks — v14717-cpu-residency-npu-dead-cleanup

> 视觉定稿：本 change **跳过** mockup（STOP_3 `visual-review-no` 已确认）。
> Phase 4 审计姿态：**HOLD SCOPE**；补强 D10–D13 已 STOP_4 `confirm`。

## 1. 版本号更新

- [x] 1.1 核对当前 `versionName`/`versionCode`（预期 1.4.7.16 / 14716）
- [x] 1.2 写入目标 **1.4.7.17** / **14717**（仅授权字段）
- [x] 1.3 **BUILD**：产物版本与目标一致
- [x] 1.4 本 task 完成

## 2. DataStore 默认、迁移与清理

- [x] 2.1 **RED**：迁移/默认 false 单测（存量 true→false；新装默认 false；一次性键不反复写）
- [x] 2.2 **GREEN**：`MODEL_RESIDENCY_ENABLED` 默认 false；升级写盘迁移（D11 一次性键）；清理 NPU garbage/tuning 等无用键
- [x] 2.3 **GREEN**：升级清理 mmap `**/npu` 桶，保留 opencl/cpu（含 OpenCL cachefile / `.static`）
- [x] 2.4 **BUILD** + 本 task 完成

## 3. 驻留 CPU-only 门控

- [x] 3.0 **RED/GREEN（D10）**：抽取 `isCpuResidencyEffective()`（或等价）单一 API；Controller skip 标志与之同源
- [x] 3.1 **RED**：skipIdleUnload：OpenCL 不 skip；CPU 可 skip；压力仍 unload
- [x] 3.2 **GREEN**：skip 条件绑定有效 backend==CPU；idleUnloadScheduler 对齐
- [x] 3.3 **RED/GREEN**：`preloadSummaryForResidency` — OpenCL/将落 OpenCL 禁一切预载；CPU 路径 force CPU load
- [x] 3.4 **GREEN**：`EmbeddingResidencyHelper` / retry unload 与 Main 同 eligible
- [x] 3.5 **BUILD** + 本 task 完成

## 4. 设置文案与 Home 刷新

- [x] 4.1 **GREEN**：`LlmSettingsScreen` 驻留标题/说明改为 CPU-only（Unified DisplayText / DisplayCopyGateway）
- [x] 4.2 **GREEN**：`HomeViewModel.autoRefreshOnResume` + TaskQueue resume 守卫均跟 **D10 API**（禁止再只读开关）
- [x] 4.3 **QA**：文案可读；OpenCL+开关开回前台仍可刷新（手测记 manual-qa）
- [x] 4.4 本 task 完成

## 5. NPU 死路径拆除（Kotlin）

- [x] 5.1 **RED**：守卫/单测 — autoFallback 无 NPU 尝试；无 `ensureEmbeddingLoadedNpuOnly` 调用
- [x] 5.2 **GREEN**：`loadModelAutoFallback` = OpenCL→CPU；删 NPU 重试/garbage 驱动 skip 链
- [x] 5.3 **GREEN**：删 NPU-only Embedding 入口；SearchHelper 改统一加载
- [x] 5.4 **GREEN**：`OnDeviceNpuBackgroundGate` → `OnDeviceBackgroundQuietGate`（D12；保留 20s/45s）；调用点全量更新
- [x] 5.5 **BUILD** + 本 task 完成

## 6. JNI deep-delete

- [x] 6.1 盘点：Kotlin 侧已无 auto/forced NPU load；`MnnNative.setUseQnnNpu` / `setUseMtkNpu` 仍为 JNI 符号（14716 起运行时 so 已不打包）
- [x] 6.2 **GREEN（本 change 范围）**：删除 forced NPU 加载枝与 NPU-only Embedding；JNI 入口保持 no-op/拒用（避免半拆 UnsatisfiedLinkError）— **未**物理删除 native 符号（与 14716 正交；删 so 已完成）
- [x] 6.3 **BUILD** assembleDebug 已通过（见 Phase 5 证据）；JNI 符号保留 no-op，未触发 UnsatisfiedLinkError
- [x] 6.4 本 task 完成（JNI 物理删符记为 **accept-concern**：与 14716 不打包 so 对齐，避免半拆）

## 7. ContentionPolicy 正修

- [x] 7.1 **RED**：同档 wait / 异档不 wait；yield 不恒 true；NPU tier 运行路径删除或→NONE（D13）
- [x] 7.2 **GREEN**：实现 Policy + `PreVecWorkBlockers` 对齐 mem-034；`embeddingTouchesNpu` 不得再作让路条件
- [x] 7.3 **BUILD** + 单元测试通过
- [x] 7.4 本 task 完成

## 8. 回归守卫与 ANR/视觉禁区

- [x] 8.1 扩展/新增 v14717 守卫单测（驻留 CPU-only、无 NPU load、Policy、D10 API）
- [x] 8.2 跑 ANR/视觉相关回归单测（确认未关 Haze/拆形变/tint-only）— mem-076/087
- [x] 8.3 本 task 完成

## 9. README 与 UPGRADE 刷新

- [x] 9.1 UPGRADE：**新** 1.4.7.17 完整主题块（默认关、仅 CPU、OpenCL 不常驻、NPU 死代码、争用正修、迁移）— mem-083
- [x] 9.2 README：与本 change 对齐
- [x] 9.3 自检：无重复、与实现一致
- [x] 9.4 本 task 完成

## 10. 手测与收尾准备

- [x] 10.1 写 `manual-qa.md`（CPU 开驻留少冷启动；OpenCL 推理后降温/会卸载；升级开关变关；文案；Home 刷新）
- [x] 10.2 `installDebug` + 手测证据（Phase 6）
- [x] 10.3 本 task 完成
