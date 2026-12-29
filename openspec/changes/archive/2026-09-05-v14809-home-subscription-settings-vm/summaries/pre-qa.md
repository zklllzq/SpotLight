# Pre-QA 改动扫描 — v14809-home-subscription-settings-vm

## 改动面（git diff --stat HEAD）

- 主代码：55 文件，+321 / -646
- 新增：4 个设置 VM + 3 个测试 + 1 个文档 + openspec change 目录
- 删除：`DeepSeekSettingsScreen.kt`
- 版本/文档：build.gradle.kts、README、UPGRADE、迁移 manifest、钉点测试

## 一行缺陷表

- L1: 🔵 `ConfigExportImport.kt` / `WebScraper.kt` / `FeedRepository.kt` 等 ResponseBody `body?.string()` → `body.string()`：OkHttp 5 `Response.body` 非空（`val body: ResponseBody`），原 `?.` 是冗余；改后行为等价。
- L2: 🔵 `AiProfileRunner.kt` 去掉冗余 `previous != null`（`classificationIncremental || readingFactsOnly` 已蕴含 previous 非空）。
- L3: 🔵 `CloudHttpTiming.kt` 删掉永假的 `if (body == null)` 分支（body 非空）。
- L4: 🔵 `FrostedChrome.kt` 给 4 个已 `@Deprecated` 的顶栏 progressive 函数补 `@Suppress("DEPRECATION")`（自引用告警；这些函数仅历史对照，无活调用）。
- L5: 🔵 `GlassSampleBridge.kt` 去掉 3 处冗余 `as? LayerBackdrop`（CompositionLocal 已是该类型）。
- L6: 🔵 `UnifiedTag.kt` / `HomeScreenComponents.kt` 各加 `@Suppress("SENSELESS_COMPARISON")`（Compose 快照态判空，编译器误报恒真）。
- L7: 🔵 `UnifiedPanel.kt` 保留 `@Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")`（M3 internal 动效覆写，基线既有，用户确认保留）。
- L8: 🔵 图标 `CompareArrows` / `Label` 换 AutoMirrored 版本。
- L9: 🔵 `DateUtils.kt` ThreadLocal `.get()!!`（withInitial 恒非空）。
- L10: 🔵 `OnDeviceTaskQueue.kt` `async(job)` 加 `@Suppress("DEPRECATION")`（结构化并发取消语义需保留）。
- L11: 🟢 首页订阅收窄、速览 per-link、分流候选单源、设置 VM、删死页、版本 1.4.8.09 — 全部有守卫/回归测覆盖，45 项全绿。

## 风险残留

- 唯一编译警告：UnifiedPanel.kt:220（基线既有，保留）。
- 真机未验（待 Phase 6）。
