---
type: Explore Notes
title: Explore — v14719-unplanned-dep-bumps
description: Phase 1 探索结论（req-to-deliver，STOP_1 revise）。计划外依赖升级 A～G 整包，目标版本 1.4.7.19。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-22T05:20:00Z
change: v14719-unplanned-dep-bumps
---

# Explore — v14719-unplanned-dep-bumps

investigator: used — 大仓（tracked kt/java/kts ≈ 6779）且 graphify query 未收敛到 ≤3 模块；主线程 grep/Read + Explore subagent 交叉核对。
caveman-compress: failed — vendor 脚本走 `claude --print`（Claude Code CLI），非 Cursor；notes 保持未压缩全文。
graphify_bootstrap: exists — `graphify-out/graph.json` 已在。query 对 catalog/Retrofit/ExoPlayer 未收敛；Jsoup 命中 `TranslatedHtmlParagraphRealign`。实现路径以仓库检索为准。
revise: STOP_1 决策已写入本节「已锁定」；过关曾为 `revise-explore`，本文件为修订稿。

## 历史记忆核对

| id | 结论 | 说明 |
|----|------|------|
| mem-145 | 已核对 | 同一 change/版本号，任务级 A→G 顺序门禁、出红停该批（`seq-a-to-g-stop-on-red`）。 |
| mem-147 | 已核对 | 不改 AGP/KGP/Daemon；UPGRADE 仍须写明 JDK 21。 |
| mem-003 | 已核对 | Haze `2.0.0-alpha03` / Backdrop `2.0.0` 冻结。 |
| mem-092 / mem-076 | 已核对 | 编译失败禁止改 blur 策略 / 降动效 / tint-only。 |
| mem-042 | 已核对 | 出红向前修，禁止整文件 restore。 |
| mem-109 | 已核对 | Window 1.5 只动 AdaptiveInfo 的 FoldingFeature/WindowInfoTracker。 |
| mem-058 | 已核对 | B 批跑 jsoup/正文/翻译单测；展示走 DisplayCopyGateway。 |
| mem-066 / NPU / chip 等 | 不适用 | 本需求不改这些结构。 |

## 需求与范围（已锁定）

- 源：桌面《计划外依赖升级》清单；change `v14719-unplanned-dep-bumps`；分支 `feature/v14719-unplanned-dep-bumps`；版本 **1.4.7.19 / 14719**
- 不在范围：AGP / Gradle / Compose BOM / Coil / activity-compose；Haze；Backdrop；junit4
- 落点：`gradle/libs.versions.toml` + `app/build.gradle.kts` / `:macrobenchmark` / 根工程 baselineprofile 插件
- 目标版本：**清单数字**（`use-list-pins`），不再 Apply 前改核 Maven
- 拆批：同 change 内 A→G，出红停该批
- surface：`no-ui`（关视觉 mockup；C/D/E 真机冒烟仍做）

## 现状 → 目标钉点

| 键 | 当前 | 目标 |
|----|------|------|
| datastore-preferences | 1.2.0 | 1.2.1 |
| lifecycle-* | 2.10.0 | 2.11.0 |
| core-ktx | 1.17.0 | 1.19.0 |
| kotlinx-coroutines-android | 1.10.2 | 1.11.0 |
| kotlinx-coroutines-test | 1.10.2 硬编码 | **1.11.0 进 catalog** |
| jsoup | 1.18.1 | 1.23.1 |
| window | 1.2.0 | 1.5.1 |
| media3 全家桶 | 1.5.1 | 1.10.1 |
| retrofit / converter-gson | 2.11.0 | 3.0.0 |
| **okhttp 本体（新增 catalog）** | 传递、未单钉 | **5.4.0 pin + force** |
| okhttp-logging-interceptor | 4.12.0 | **5.4.0** |
| androidx.test.ext:junit | 1.2.1 | 1.3.0 |
| espresso-core | 3.6.1 | 3.7.0 |
| uiautomator | 2.3.0 | 2.4.0 |
| benchmark-macro-junit4 | 1.2.4 | 1.4.1 |
| baselineprofile 插件 | 1.5.0-alpha07 | **随 G 升**（与 1.4.1 匹配的发布线） |
| haze / backdrop | 2.0.0-alpha03 / 2.0.0 | **冻结** |

`androidx.test:core` / `rules` 硬编码 **未问、不擅自改**。

## 调用链（按批 · 顺序门禁）

A 出红不得开 B，依此类推。D 与 E 禁止同一提交混归因。

- **A**：DataStore（prefs 约 68 kt，两套工厂）；lifecycle 升 2.11 须保住 activity-compose exclude + force 1.13.0；core-ktx 1.19；coroutines 1.11.0 + test 同升
- **B jsoup**：Parser/WebScraper/HtmlLinkParser/译文对齐/DCS Feed；既有 fixture 单测
- **C window**：仅 `LightSpotAdaptiveInfo` → MainActivity `LocalAdaptiveInfo`；禁改 RotationPageStatePreserver
- **D media3**：PodcastPlaybackService/Controller、VideoPlayerView/BlockView、VideoPlayerActivity、ActiveVideoPlayerCoordinator
- **E**：SummaryService + DeepSeekApi；裸 OkHttp（Feed/WebScraper/TTS/BoCha/Serper/Ithome/导出）；**okhttp 5.4.0 force** 覆盖 Coil 网络栈
- **F**：catalog 升测试栈；助手禁 connectedAndroidTest
- **G**：macro 1.4.1 + 升 baselineprofile 插件；最后做

## 守卫

`add-v14719-and-fix-v14718-version`：新增 `V14719UnplannedDepPinGuardTest`（上表钉点 + 版本号 + Haze/Backdrop 冻结）；**改写** `V14718ToolchainPinGuardTest` 的 versionName/versionCode 断言（AGP/BOM/Coil 钉点保留）。禁止删玻璃回归单测。

spec `android-build-toolchain` **MODIFIED**（1.4.7.19 + 库钉点 + 冻结玻璃）；jsoup 可 MODIFIED `article-content-rendering`。

## ASCII 门禁

```text
A → assembleDebug 绿 → B jsoup 单测 → C window 手测
  → D media3 手测（单独 commit）→ E retrofit3+okhttp5.4.0 force
  → F 依赖解析 → G macro+插件
Haze/Backdrop 只读
玻璃回归单测每批结束仍须绿
```

## 需求分析报告（修订后）

### 1. 问题定义

v14718 只升工具链/BOM/Coil。其余计划外库按清单数字升到 1.4.7.19，玻璃不动。

### 2. 利益相关方

使用者要播放/网络/正文不回归；维护者要 catalog 可归因；质量要零玻璃降级。

### 3. 约束

一 change + A→G 出红停批；禁仪器化；钉清单数字；OkHttp 本体与 logging 均 5.4.0 force；surface no-ui。

### 4. 风险

整包难归因 → 任务级拆批。media3 / Retrofit3 高破坏。jsoup 文本语义。Window 折叠/分屏。G 插件与 1.4.1 组合须试跑，出红停 G。

### 5. 已选方向

一 change、任务级 A→G 拆批。

### 6. STOP_1 已锁定

| id | 值 |
|----|-----|
| stop1-d-maven-pins | use-list-pins |
| stop1-d-seq | seq-a-to-g-stop-on-red |
| stop1-d-okhttp5 | pin-5-4-0 |
| stop1-d-okhttp-catalog | pin-okhttp-core-too |
| stop1-d-coroutines-test | bump-with-a4 |
| stop1-d-pin-guard | add-v14719-and-fix-v14718-version |
| stop1-d-baseline-plugin | bump-plugin-with-g |
| stop1-surface | no-ui |
| stop1-gate（上一轮） | revise-explore（本文件即修订结果） |

## 仍 unanswered（未代选）

| 项 | 说明 |
|----|------|
| `FeedApiService.kt` | E 批删 vs 留 |
| jsoup 门禁深度 | fixture 全绿 vs 再加 golden |
| `androidx.test:core` / `rules` | 不在清单，未问 |

下一轮过关只问是否 `next-critic`。

## Investigator 补遗

OkHttp 另有 VolcEngineTtsApi、BoCha/Serper、IthomeEventRepository；CloudHttpTimingInterceptor 自研。FeedApiService 死代码。DataStore 两套工厂。Window 消费链 MainActivity→LocalAdaptiveInfo。Media3 另有 VideoPlayerActivity、ActiveVideoPlayerCoordinator。jsoup 另有 ArticleContentParser fixtures / Ithome table 测。
