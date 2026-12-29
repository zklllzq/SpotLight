---
type: Change Proposal
title: Proposal — v14719-unplanned-dep-bumps
description: Sequential A–G unplanned library bumps to 1.4.7.19; Haze/Backdrop frozen; OkHttp 5.4.0 forced.
tags: [req-to-deliver, proposal, phase-3]
timestamp: 2026-08-22T05:40:00Z
change: v14719-unplanned-dep-bumps
surface: no-ui
version-bump-authorized: true
visual-preview-enabled: false
---

## Why

v14718 只升了 AGP/Gradle/Compose BOM/Coil。其余计划外库仍停在旧钉点。需要在独立分支按清单数字升到约定目标并发布 **1.4.7.19**，同时用硬门禁防止「关玻璃换绿」和整包无法归因。

## What Changes

同一 change、同一分支 `feature/v14719-unplanned-dep-bumps`。**任务级 A→G 顺序门禁，出红停该批，不得开下一批。**

| 批 | 内容（清单数字） |
|----|------------------|
| A | datastore 1.2.1；lifecycle 2.11.0；core-ktx 1.19.0；coroutines-android / **coroutines-core** / coroutines-test **1.11.0 进 catalog** |
| B | jsoup 1.23.1 |
| C | androidx.window 1.5.1（只动 AdaptiveInfo 调用，不改旋转树） |
| D | media3 1.10.1（exoplayer/ui/common/session）；**禁止与 E 同一提交** |
| E | Retrofit+converter-gson 3.0.0；**okhttp 本体 5.4.0 pin+force**；logging-interceptor 5.4.0 |
| F | androidx.test.ext:junit 1.3.0；espresso 3.7.0；uiautomator 2.4.0。不跑 connectedAndroidTest；有 androidTest 源码则 `compile*AndroidTest` 须绿 |
| G | benchmark-macro-junit4 1.4.1；**profileinstaller 1.4.1**；**baselineprofile 插件随 G 升** |

**版本号**：仅当 **A–G 全绿** 后写入 `1.4.7.19` / `14719`。未完成 A–G **不得**宣称 1.4.7.19。G 红：停 G，**不得** bump 版本（STOP_4 外部意见 `ov-g-must-green`，覆盖原先「G 可缺席仍发版」）。

**失败出口（STOP_2 must-fix）**：出红停该批；向前修或 Ask 缩范围；**禁止**整文件 restore / 对齐 HEAD；**禁止**关 Haze / tint-only / 拆按压形变换绿。

**明确不做**：不升 Haze/Backdrop/AGP/Gradle/BOM/Coil/activity-compose/junit4；不删 `FeedApiService`（未授权）；不加 jsoup golden（既有 fixture + 手测）。F 批 **允许** 将硬编码 `androidx.test:core` / `rules` 从 1.6.1 升到与 espresso 3.7.0 / ext:junit 1.3.0 配套的 **1.7.0**（STOP_4 外部意见 `ov-allow-bump-test-core`）。

**BREAKING（库 API）**：Retrofit 3、OkHttp 5、media3 1.10、jsoup 1.23、core-ktx 1.19 可能编译/运行时不兼容，须在该批内向前修。

## Capabilities

### New Capabilities

- （无）

### Modified Capabilities

- `android-build-toolchain`：1.4.7.19 钉点、A–G 顺序与失败出口、OkHttp force、Haze/Backdrop 冻结、compile-red/runtime-red、TDD 守卫顺序、文档覆盖面
- `article-content-rendering`：jsoup 1.23.1 后既有解析/译文/链接契约仍须成立（无新 UI，仍须回归）

## Impact

- `gradle/libs.versions.toml`、`app/build.gradle.kts`、根 `build.gradle.kts`（baselineprofile 插件）、`:macrobenchmark`
- pin：`V14719UnplannedDepPinGuardTest` 新增；`V14718ToolchainPinGuardTest` **只改 versionName/Code 断言**
- README + UPGRADE **新开 1.4.7.19 块**（A–G 全主题 + 玻璃未动 + 失败出口）
- 调用链：DataStore / Jsoup 正文 / AdaptiveInfo / Media3 播客与文章视频 / SummaryService+裸 OkHttp / Coil 网络栈

## 项目记忆合规

| 条目 | 遵守方式 |
|------|----------|
| mem-145 | 任务级 A→G 出红停批；A–F 未齐不得 bump |
| mem-076 / mem-087 / mem-003 / mem-092 | spec/tasks 硬门禁：禁关玻璃换绿；每批结束玻璃回归单测仍须绿 |
| mem-042 | tasks：批红只许向前修或 Ask，禁止整文件 restore |
| mem-083 | UPGRADE 1.4.7.19 覆盖 A–G 与玻璃冻结，禁止薄摘要 |
| mem-056 | 每批先 RED pin/回归测，再改 toml（GREEN），再 BUILD |
| mem-109 / mem-105 | Window 批只动 AdaptiveInfo，禁止改 RotationPageStatePreserver / 冻结树 |
| mem-058 / 正文 | B 批跑 jsoup/翻译 fixture；展示仍走 Gateway |
| mem-047 | 上述全部写入本 proposal/design/specs/tasks，不停留在会话 |
| mem-147 | UPGRADE 仍写明 Daemon JVM 21 |

## STOP_2 规矩（立项锁定）

1. 失败出口见上（A–F 挡版本号；G 红可 bump 但须文档声明）
2. 禁关玻璃 / tint-only / 拆形变换绿 → spec
3. 禁整文件回滚 → tasks
4. UPGRADE 全主题 → 文档 Task
5. TDD：先红守卫再改 toml → 每批 Task
6. Window 不碰旋转树 → spec + C 批 Task
7. no-ui 仍须正文/jsoup 单测与手测、C/D/E 真机冒烟 → manual-qa
8. 铁律进 artifact，非口头
