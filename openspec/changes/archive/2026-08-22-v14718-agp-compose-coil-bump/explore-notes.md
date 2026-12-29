---
type: Explore Notes
title: Explore — v14718-agp-compose-coil-bump
description: Phase 1 探索结论（req-to-deliver）。AGP/Gradle/Compose BOM/Coil/版本号工具链升级。
tags: [req-to-deliver, explore, phase-1, toolchain]
timestamp: 2026-08-22T02:15:00+08:00
change: v14718-agp-compose-coil-bump
---

# Explore — v14718-agp-compose-coil-bump

## 元数据

| 项 | 值 |
|----|-----|
| 分支 | `feature/v14718-agp-compose-coil-bump`（自 `main` 拉出） |
| 路径 | explore-then-analyst |
| graphify_bootstrap | **exists**（`graphify-out/graph.json` 已在） |
| investigator | **used**（大仓 ~1189 kt；graph 首查偏文档节点，需代码定位） |
| 目标版本 | `1.4.7.18` / versionCode `14718` |

## 需求一句话

在独立分支上将构建工具链与关键x Compose/Coil 依赖升到约定版本，并 bump 应用版本到 **1.4.7.18**；不改 Haze/Backdrop/液态玻璃功能语义。

## 当前 → 目标钉点

| 组件 | 当前 | 目标 | 主文件 |
|------|------|------|--------|
| AGP | 9.1.1 | **9.3.1** | `build.gradle.kts` |
| Gradle Wrapper | 9.3.1 | **9.5.0** | `gradle/wrapper/gradle-wrapper.properties` |
| Compose BOM | 2026.02.00 | **2026.08.00** | `gradle/libs.versions.toml` |
| Coil 3 | 3.4.0 | **3.5.0** | `libs.versions.toml`（5 artifacts 共用 `coil3`） |
| versionName/Code | 1.4.7.17 / 14717 | **1.4.7.18 / 14718** | `app/build.gradle.kts` |
| Kotlin / Compose Compiler | 2.4.10 | **默认保持 2.4.10**（除非 AGP 9.3.1 强制更高 → 待确认） | `build.gradle.kts` |
| Haze / Backdrop | 2.0.0-alpha03 / 2.0.0 | **不升**（本 change 明确范围外） | toml |

## graphify 结论

- 查询「AGP / Gradle / Compose」命中 `UPGRADE.md`/`README.md` 历史链（文档仍写 1.4.7.14 时代钉点）→ **文档漂移**，以 gradle 源文件为准。
- 查询「Application」命中 `LightSpotApp.newImageLoader`（Coil 入口）与 AppContainer — Coil bump 影响面：全局 ImageLoader + 正文/封面图路径。
- **未**在图中直接挂到 `libs.versions.toml` 节点；以 investigator 文件钉点为准。

## 触达面（代码）

```
build.gradle.kts                    # AGP 9.3.1；可选补 com.android.test
gradle/wrapper/gradle-wrapper.properties
gradle/libs.versions.toml           # compose-bom, coil3
app/build.gradle.kts                # versionCode/Name；activity-compose force；coil-svg exclude
macrobenchmark/                     # compileSdk 37；随 AGP 升可能需显式 test 插件版本
README.md / UPGRADE.md              # delivery-policy：版本 bump 须刷新
LightSpotApp.kt                     # Coil SingletonImageLoader（行为回归点，非必改）
```

## 关键冲突 / 风险

1. **`force("activity-compose:1.12.3")`** vs Compose BOM 2026.08.00 传递依赖 — 可能版本错配；须对齐 force 或去掉 force 并保留 lifecycle exclude。
2. **Compose 1.10.3→1.12.0**（BOM 跨度）— 玻璃栈（Haze B / Backdrop C）重组/Snapshot 语义回归；禁视觉降级取巧（mem-076/087）。
3. **AGP 9.3.1 要求 Gradle ≥9.5.0** — Wrapper 必须同批升；JDK 17 已满足。
4. **baselineprofile 1.5.0-alpha07** — 注释针对 AGP 9.1；升 9.3 后须验证 `:macrobenchmark` / profile 任务。
5. **Coil 3.5.0** — 保持 `coil-svg` exclude androidsvg-aar + 共用 androidsvg 1.4；确认无 duplicate class。
6. **compileSdk 37 已就位**（Backdrop）— 满足 Compose 1.12 门槛；不必为 BOM 再升 SDK。
7. **文档**：README/UPGRADE 历史版本叙述落后于源；本 change 须写 1.4.7.18 条目（mem-083 全主题覆盖：工具链升级为主）。

## 必跑回归（实现/QA）

```bash
./gradlew :app:testReleaseUnitTest \
  --tests '...AnrNoDegradeVisualMotionRegressionTest' \
  --tests '...LiquidGlassBlurBackendAnrRegressionTest' \
  --tests '...InteractiveChromePressBlurNoTintOnlyRegressionTest' \
  --tests '...UnifiedTagPressTransformRegressionTest' \
  --tests '...UnifiedDialogWidthRegressionTest'
```

另：`assembleDebug` / `installDebug` + 真机玻璃冒烟（方案 B/C、按压、弹窗）。

## 历史记忆核对

| mem | 结论 |
|-----|------|
| mem-003 液态玻璃 C/B 双栈 | **已核对** — 本 change 不改 Haze/Backdrop 钉版与 Dispatch |
| mem-076 / mem-087 ANR 禁视觉降级 | **已核对** — Compose bump 回归失败禁止 tint-only/关 Haze/拆形变 |
| mem-004 chip 边距 | **不适用** — 不改 layout 边距 |
| mem-042 禁擅自整文件回滚 | **已核对** — 工具链向前修 |
| mem-056 TDD 同步 | **已核对** — 行为不变则单测预期不变；若 Compose API 弃用才改测 |
| mem-083 UPGRADE 全主题 | **已核对** — 1.4.7.18 条目写清 AGP/Gradle/BOM/Coil |
| mem-005 Coil 与 ImageCacheRepository | **已核对** — Coil 小版本升不改「Repository 权威」契约 |
| 流程偏好 § | **不适用**（暂空） |

## 需求分析报告：工具链与 Compose/Coil 升级

### 1. 问题定义

主工程钉在 AGP 9.1.1 + Gradle 9.3.1 + Compose BOM 2026.02.00 + Coil 3.4.0；要上 Compose 1.12 / 官方最新稳定 BOM 与 Coil 3.5，并发布 **1.4.7.18**。核心问题是**兼容矩阵一次对齐**，而非功能开发。

### 2. 利益相关方

| 方 | 诉求 |
|----|------|
| 用户/发布 | 可安装的 1.4.7.18；玻璃与图片路径不回归 |
| 工程 | 可复现构建；独立分支不污染 main |
| QA | 明确必跑单测 + 真机冒烟清单 |

### 3. 约束

- Mobile：仅 `installDebug` + manual-qa；禁 androidTest 当交付门禁
- 液态玻璃铁律不可因「Compose 升了卡」而降级
- Haze→beta / Backdrop 再升 **不在范围**
- 版本号用户已明示 1.4.7.18

### 4. 风险

| 风险 | 可能×影响 | 应对 |
|------|-----------|------|
| activity-compose force 与 BOM 冲突 | 中×高 | Phase 3 决策：对齐 force 或移除 |
| 玻璃/ANR 单测红 | 中×高 | 必跑四件套+DialogWidth；失败架构修 |
| baselineprofile / macrobenchmark 挂 | 低×中 | AGP 升后试跑；必要时钉 test 插件 |
| KGP 与 AGP 9.3.1 不兼容 | 低×高 | 查矩阵；必要时同批升 KGP（需另决策） |

### 5. 建议方向（产品/交付策略，非实现细节）

1. **工具链专项一次交付**（Recommended）：AGP+Gradle+BOM+Coil+版本同 change，独立分支，强回归。  
2. **先工具链后 BOM**：AGP/Gradle 一 PR，BOM/Coil 二 PR — 归因更容易但两次发布成本高。  
3. **仅文档+版本、依赖不动** — 不满足用户本轮明示，否决。

### 6. 待确认问题

1. `activity-compose` force：随 BOM 对齐升版，还是移除 force？  
2. Kotlin **2.4.10** 是否在 AGP 9.3.1 下保持？若官方要求更高是否授权同批 bump？  
3. `androidx.baselineprofile` alpha07 是否接受「先试跑，挂了再升插件」？  
4. README/UPGRADE 是否本 change 必改（delivery-policy 默认是）？

## 建议 surface

`no-ui`（纯工具链/依赖/版本；无新 UI 表面）。视觉审阅默认 **opt-out**。

## 建议下一 Phase

进入 Phase 2 critic（挑战范围、force 策略、回归门禁）。
