# Tasks — v14718-agp-compose-coil-bump

> surface: **no-ui**；视觉 mockup：**跳过**（STOP_1 `no-ui`）。
> 交付：**拆批** A→B（STOP_2 `must-fix-before-propose` on d-6）。B 不得在 A 门禁未绿时开工。
> 禁视觉降级硬门禁：关 Haze / tint-only / 拆按压形变 → 任务失败（mem-076/087）。

## 1. 批次 A — AGP + Gradle

- [x] 1.1 核对当前钉点：AGP 9.1.1、Gradle 9.3.1、BOM 2026.02.00、Coil 3.4.0、version 1.4.7.17/14717、KGP 2.4.10
- [x] 1.2 写入 AGP **9.3.1**、Gradle Wrapper **9.5.0**；KGP 保持 2.4.10；**不**改 BOM/Coil/version
- [x] 1.3 **BUILD**：`./gradlew :app:assembleDebug` 成功；失败 → `compile-red` STOP（向前修或 Ask；禁 restore 整文件）
- [x] 1.4 记录批次 A 结果（含 baselineprofile/macrobenchmark 若挂：记已知项，不挡 A 通过）
- [x] 1.5 本批完成（仅当 1.3 绿）

## 2. 批次 B — Compose BOM + Coil + 版本 + force

- [x] 2.1 确认 1.5 已完成后再改依赖
- [x] 2.2 Compose BOM → **2026.08.00**；Coil3 → **3.5.0**（五 artifact 同钉）；保持 coil-svg exclude 与 androidsvg 策略
- [x] 2.3 `./gradlew :app:dependencies`（或等价）取 BOM/解析链 `activity-compose` 版本，**force 对齐 → 1.13.0**（STOP_1）
- [x] 2.4 若仍 duplicate R：**扩大** lifecycle-compose 排查/exclude（D4）；禁关玻璃绕过（本批未现 duplicate R）
- [x] 2.5 versionName/Code → **1.4.7.18 / 14718**
- [x] 2.6 **BUILD**：`:app:assembleDebug` 成功
- [x] 2.7 **BUILD Release/R8**：`:app:assembleRelease` 成功（STOP_2 d-4；禁擅自关 minify）
- [x] 2.8 本批构建门禁完成

## 3. 回归门禁（批次 B · 缺一不可）

- [x] 3.1 跑四件套 + DialogWidth（Release unit）— PASS
- [x] 3.2 失败 → `runtime-red` STOP；**禁止**关 Haze / tint-only / 拆形变换绿（未触发）
- [x] 3.3 真机冒烟：液态玻璃 **方案 B** 与 **方案 C**（顶栏/底栏/弹窗/按压；含话题播客首开）— 用户 2026-08-22 确认 PASS
- [x] 3.4 写 `manual-qa.md` 证据；真机 B/C 已勾 PASS（Coil/版本展示仍待用户勾）
- [x] 3.5 本 task 完成（3.3 已过）

## 4. 版本号更新（授权字段）

- [x] 4.1 核对写入目标 **1.4.7.18 / 14718**（仅授权字段）
- [x] 4.2 与 2.5/2.6/2.7 产物版本一致
- [x] 4.3 本 task 完成

## 5. README 与 UPGRADE 刷新

- [x] 5.1 UPGRADE：**新** 1.4.7.18 完整主题块 — 钉点、**拆批**说明、**KGP 2.4.10 × AGP 9.3.1 超出完整支持表**（STOP_2 d-5）
- [x] 5.2 UPGRADE / README：写明 **Gradle Daemon 使用 JVM 21**（`gradle/gradle-daemon-jvm.properties`）（STOP_4 `write-jvm-doc`）
- [x] 5.3 README：与本 change 对齐
- [x] 5.4 自检：无重复、与实现一致
- [x] 5.5 本 task 完成

## 6. 收尾

- [x] 6.1 确认 Haze/Backdrop 钉点未升；无视觉降级 diff
- [x] 6.2 钉点守卫 + assemble + 五件套单测已绿；真机冒烟留 Phase 6
- [x] 6.3 本 task 完成（STOP_6 `user-verified-ok`；交付 QA 签署）

## TDD 守卫（附加）

- [x] `V14718ToolchainPinGuardTest`：批次 A/B 钉点 RED→GREEN（路径兼容 app CWD）
