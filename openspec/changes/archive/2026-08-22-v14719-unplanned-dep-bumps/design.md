---
type: Change Design
title: Design — v14719-unplanned-dep-bumps
description: Sequential A–G catalog bumps with STOP_2 hard gates; surface no-ui.
tags: [req-to-deliver, design, phase-3]
timestamp: 2026-08-22T05:40:00Z
change: v14719-unplanned-dep-bumps
surface: no-ui
req-deliver-change: v14719-unplanned-dep-bumps
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

在已交付的 v14718 工具链（AGP 9.3.1 / Gradle 9.5.0 / BOM 2026.08.00 / Coil 3.5.0）上，按清单数字升计划外库并发布 1.4.7.19。surface=`no-ui`，跳过视觉 mockup。STOP_2 八条全部 `must-fix-before-propose`。

## Goals / Non-Goals

**Goals**

- Catalog 钉到 proposal 表；OkHttp 本体 5.4.0 force
- A→G 顺序，出红停批；A–G 全绿后才 bump 1.4.7.19/14719
- Haze/Backdrop 坐标不变；玻璃回归单测每批结束仍绿
- README/UPGRADE 新开 1.4.7.19 全主题块

**Non-Goals**

- 升 Haze/Backdrop/AGP/Gradle/BOM/Coil/junit4
- 新 UI、视觉 mockup
- 删 FeedApiService；jsoup golden
- connectedAndroidTest / 仪器化 APK

## 项目记忆合规

同 proposal 表。实现触禁区 → Phase 5 STOP。

## Decisions

### D0 — 失败出口（stop2-d-1）

出红停该批，不得开下一批。A–G 未齐不得 bump、不得宣称 1.4.7.19。G 红：停 G，不得写入 1.4.7.19。禁止半套升级当完成。

### D1 — 禁关玻璃（stop2-d-2）

compile-red / runtime-red 只许向前修或 Ask。禁止关 Haze、tint-only、拆按压形变。每批结束跑玻璃五件套单测。

### D2 — 禁整文件回滚（stop2-d-3）

批红禁止 `git restore` 整文件 / 对齐 HEAD。只许最小向前 diff 或 Ask 授权回滚范围。

### D3 — 文档全主题（stop2-d-4）

UPGRADE 1.4.7.19 必须列出 A–G 钉点、OkHttp force、失败出口、玻璃未动、Daemon JVM 21。禁止一句「升了依赖」。

### D4 — TDD 顺序（stop2-d-5）

每批：先改/新增 pin 或回归测使其 RED（证明旧钉点）→ 再改 toml GREEN → BUILD。版本守卫：先加 V14719 测（对 1.4.7.18 为红）再 bump。

### D5 — Window 范围（stop2-d-6）

C 批只升 catalog 与 `LightSpotAdaptiveInfo` 若必须适配 API。禁止改 `RotationPageStatePreserver`、冻结树、BackHandler。

### D6 — no-ui 仍验收正文（stop2-d-7）

B 批：既有 jsoup/翻译 fixture 全绿；manual-qa 含资讯正文块。C/D/E 真机冒烟写入 manual-qa，不跑视觉审阅链。

### D7 — 铁律进 artifact（stop2-d-8）

D0–D6 已写入 proposal/design/specs/tasks。

### D8 — OkHttp catalog

新增 `okhttp = "5.4.0"` library + 对 `com.squareup.okhttp3:okhttp` **以及** OkHttp 5 平台坐标（`okhttp-android` / `okhttp-jvm`，以 E 批解析到的 artifact 为准）force 到 5.4.0，与 logging-interceptor 5.4.0 对齐。Coil 网络栈吃同一版。守卫 MUST 断言解析后的 classpath 上上述坐标均为 5.4.0 且不得与 4.x 并存（STOP_4 CEO `s6-classpath-assert` + 外部意见 `ov-expand-okhttp-artifacts`）。

### D9 — 版本守卫

新增 `V14719UnplannedDepPinGuardTest`。改写 `V14718ToolchainPinGuardTest` **仅** versionName/versionCode 两处断言为 1.4.7.19/14719；AGP/BOM/Coil 钉点保留。

### D10 — 视觉预览

`no-ui` → `visual_preview.enabled=false`。tasks 写明跳过 mockup。

### D11 — activity-compose force 复验（STOP_4 eng `eng-recheck-force`）

A 批升 lifecycle 2.11 后 MUST 核对解析到的 `activity-compose` 仍为 `1.13.0`。对不上 → STOP Ask，禁止偷偷改 force。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 整包难归因 | D0 顺序提交 + 出红停批 |
| OkHttp force 打 Coil | E 批 assemble + 图片冒烟 |
| media3 1.10 | 单独 commit；播客/视频手测 |
| G 插件与 1.4.1 不兼容 | 停 G；**不得** bump 1.4.7.19（D0） |
| core-ktx 1.19 | 该批读 release note，compile-red 向前修 |

## Migration Plan

1. 分支已存在。A→G 顺序改 catalog 与守卫。  
2. A–G 绿 → 版本号 + 文档。  
3. 回滚：仅用户书面授权的路径；默认向前修。

## Open Questions

无（STOP_1/2 已锁）。FeedApiService / jsoup golden / test core-rules 明确 Non-Goals。

## 视觉预览规格

本 change `surface: no-ui`，跳过视觉 mockup 审阅。

## 问题与方案背景

（Phase 4 · 0A · 用户确认 `premises-agree-all` + `approach-seq-ag`）

**问题**：1.4.7.18 只动了 AGP/Gradle/Compose BOM/Coil。计划外库仍停在旧 catalog 钉点。不做则继续用旧库，没有 1.4.7.19。

**方案**：同一 change 内按 A→G 顺序升到清单数字；先红测再改 toml；出红停批；A–F 全绿才 bump 1.4.7.19；无新界面。未采用「只升 P0」或「先做解析图宪法」两条备选。

**第二意见**（未改方案）：可考虑日后用 classpath 快照代替一代代 `V147xx` 化石测试；本 change 不扩大为此项。

## 代码健康基线

（Phase 4 · 0B · 用户确认 `health-compile-glass`；未写入 CLAUDE.md Health Stack）

分支：`feature/v14719-unplanned-dep-bumps`。测量项仅为 compile + 玻璃回归子集，不是全量单测。

| 类 | 工具 | 结果 | 分 |
|----|------|------|----|
| Type check | `:app:compileDebugKotlin` | EXIT 0，16s | 10 |
| Tests | 玻璃五件套 Release unit（34 tests / 5 classes） | EXIT 0，4s；failures=0 | 10 |
| Lint | 未跑 | SKIP | N/A |
| Dead code | 未检出 knip | SKIP | N/A |
| Shell | 未跑 shellcheck | SKIP | N/A |
| GBrain | 未安装 | SKIP | N/A |

**综合分：10.0 / 10**（权重在 typecheck 22% 与 tests 28% 间重分配）。

建议（不改本 change 范围）：

1. 若要把健康栈固化，另开 change 写 Android Health Stack，勿塞进 LightSpot `CLAUDE.md`（该文件只管 graphify）。
2. Apply 前仍须每批 `assembleDebug`，本基线不能代替 A–G 门禁。
3. 全量 `:app:testReleaseUnitTest` 未跑，不能当成「全部单测已绿」。

## 测试覆盖图

```
catalog/toml ──▶ pin 守卫 RED/GREEN ──▶ assembleDebug
                      │
                      ├─ A: V14719 pins + activity-compose 解析核对
                      ├─ B: jsoup 契约测 + IthomeTable*
                      ├─ C: window pin；折叠/分屏手测或「未测」
                      ├─ D: media3 pin + HDR PlayerView inflate 单测 + assembleRelease
                      ├─ E: OkHttp/Retrofit classpath（含 android/jvm）+ assembleRelease
                      ├─ F: test 栈 + compile*AndroidTest
                      └─ G: macro + profileinstaller 1.4.1 + 插件 + assembleRelease
                              │
                              ▼
                      版本号 1.4.7.19 + assembleRelease 再确认
                              │
                      玻璃五件套：每批结束（非 D/E runtime 唯一门）
```

无新 UX 流。手测见 `manual-qa.md`。禁 connectedAndroidTest。

## NOT in scope

- 升 Haze/Backdrop/AGP/Gradle/BOM/Coil/activity-compose/junit4
- 删 FeedApiService；jsoup golden；视觉 mockup
- classpath 宪法 / 取消 V147xx 化石测试（第二意见，本 change 不扩大）
- 发版紧急整表回退（CEO s1：向前修）

## What already exists

- `V14718ToolchainPinGuardTest`、catalog、`LightSpotAdaptiveInfo`、jsoup fixture、Media3 播客/视频、SummaryService Retrofit、玻璃回归五件套

## Dream state delta

仍靠一代代 pin 测试，未做解析图宪法。1.4.7.19 把清单库钉到约定数字，玻璃冻结仍在。

## Error & Rescue Registry

| 路径 | 失败 | 救援 | 用户 |
|------|------|------|------|
| 任一批 assemble | compile-red | 向前修或 Ask | 不发 1.4.7.19 |
| HDR inflate / jsoup 测 | runtime-red | 该批停 | 不进下一批 |
| 真机冒烟 | manual-qa 未过 | Phase 6 | 不宣称交付 |

## 统一审计报告

> 分支：feature/v14719-unplanned-dep-bumps | 更新：2026-08-22T06:10:00Z

### 一句话结论
计划能按 A→G 升库发 1.4.7.19；审计把失败出口收紧成「G 也必须绿」，并补上 OkHttp 平台坐标、测试 core/rules、HDR inflate、Release 门和折叠「未测」出口。

### 阶段状态（表）

| 阶段 | 状态 |
|------|------|
| 0A office-hours | DONE |
| 0B health | DONE（compile+玻璃子集 10/10） |
| 1 CEO | DONE（HOLD SCOPE） |
| 2A/2B | 跳过（no-ui） |
| 3 eng | DONE（审计划） |
| 4 investigate | 跳过 |

**Memory 合规：PASS**（mem-145/087/042/083/056/109/076/047；未关玻璃、未整文件回滚）

### 你已确认的决定
顺序升 A–G；G 必须绿才 bump；OkHttp 含 android/jvm；test core/rules 1.7.0；D HDR inflate；B IthomeTable；D/E/G assembleRelease；coroutines-core；折叠未测不得 PASS；profileinstaller 1.4.1；activity-compose 复验；发版不整表回退。

### 待你决定
无（本审计轮）。过关题见 STOP_4 Ask 轮。

### 专业修改摘要
见上列写入 spec/tasks 的条目。

### 明确不做（NOT in scope）
见上节。

**VERDICT:** 可实施

## GSTACK REVIEW REPORT

| Review | Trigger | Why | Runs | Status | Findings |
|--------|---------|-----|------|--------|----------|
| CEO Review | Phase 4 HOLD SCOPE | 范围与失败出口 | 1 | CLEAR | mode HOLD；外部意见多条已纳入 |
| Eng Review | Phase 4 审计划 | 架构与测试 | 1 | CLEAR | activity-compose 复验已写入 |
| Design Review | — | no-ui | 0 | SKIP | — |

- **VERDICT:** CEO + ENG CLEARED — 立项计划可进入 Apply 准备（须 STOP_4 过关）
NO UNRESOLVED DECISIONS
