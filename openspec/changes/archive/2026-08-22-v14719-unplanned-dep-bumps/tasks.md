# Tasks — v14719-unplanned-dep-bumps

> surface: **no-ui**；本 change **跳过视觉 mockup 审阅**。
> 顺序：**A→G**；出红停该批，不得开下一批。D 与 E **禁止同一提交**。
> A–G 未全绿 **不得** bump `1.4.7.19` / `14719`，**不得**宣称已交付该版本。
> G 红：停 G，**不得** bump。
> 批红：只许向前修或 Ask 缩范围；**禁止** `git restore` 整文件 / 对齐 HEAD；**禁止**关 Haze / tint-only / 拆按压形变换绿。
> 每批：**RED**（pin/回归测先红）→ **GREEN**（改 toml）→ **BUILD**（`assembleDebug`）→ 玻璃五件套单测绿 → 本批完成。

## 0. 守卫骨架

- [x] 0.1 新增 `V14719UnplannedDepPinGuardTest`（尚未断言本批目标前可先建空类）
- [x] 0.2 **禁止**删除 `V14718ToolchainPinGuardTest` 的 AGP/BOM/Coil 钉点；versionName/Code 断言仅在「版本号更新」task 改写为 1.4.7.19/14719
- [x] 0.3 本 task 完成

## 1. 批次 A — DataStore / Lifecycle / core-ktx / Coroutines

- [x] 1.1 **RED**：守卫断言 datastore-preferences `1.2.1`、lifecycle `2.11.0`、core-ktx `1.19.0`、coroutines-android / coroutines-core / coroutines-test `1.11.0`（进 catalog）；当前旧钉点下测试必须失败
- [x] 1.2 **GREEN**：写入上列钉点（coroutines-core 与 android/test 同钉 1.11.0）；lifecycle 保持 activity-compose exclude + force `1.13.0`
- [x] 1.2b 跑 `./gradlew :app:dependencies`（或等价）核对解析到的 `activity-compose`；若 ≠ `1.13.0` → STOP Ask，**禁止**偷偷改 force
- [x] 1.3 若 core-ktx 1.19 API 编译失败：该批内向前修调用方；禁 restore 整文件；禁关玻璃
- [x] 1.4 **BUILD**：`./gradlew :app:assembleDebug` 成功；失败 → `compile-red` STOP
- [x] 1.5 玻璃五件套 + `UnifiedDialogWidthRegressionTest`（Release unit）绿；失败 → `runtime-red` STOP
- [x] 1.6 本批完成（仅当 1.4 与 1.5 绿）

## 2. 批次 B — jsoup

- [x] 2.1 确认 1.6 已完成后才改 jsoup
- [x] 2.2 **RED**：守卫断言 jsoup `1.23.1`
- [x] 2.3 **GREEN**：catalog jsoup → `1.23.1`
- [x] 2.4 跑既有 `ArticleContentParser` / `HtmlLinkParser` / `TranslatedHtmlParagraphRealign` / `TranslationPostProcessor` **以及** `IthomeTableRegressionTest` / `IthomeTableHeaderHeuristicTest` / `IthomeTableParseReproTest`；失败向前修解析适配；禁删测骗绿；展示仍走 `DisplayCopyGateway`
- [x] 2.5 **BUILD**：`:app:assembleDebug` 成功
- [x] 2.6 玻璃五件套 + DialogWidth 绿
- [x] 2.7 本批完成

## 3. 批次 C — Window

- [x] 3.1 确认 2.7 已完成后才改 window
- [x] 3.2 **RED**：守卫断言 androidx.window `1.5.1`
- [x] 3.3 **GREEN**：catalog window → `1.5.1`；API 适配 **仅** `LightSpotAdaptiveInfo`（及其直接调用点）
- [x] 3.4 **禁止**修改 `RotationPageStatePreserver`、`RotationDataBootstrap`、横竖屏 overlay 合并、BackHandler 子栈
- [x] 3.5 **BUILD**：`:app:assembleDebug` 成功
- [x] 3.6 玻璃五件套 + DialogWidth 绿
- [x] 3.7 本批完成
- [x] 3.8 手测：无折叠屏设备时 manual-qa 折叠/分屏行 MUST 标「未测」，MUST NOT 勾 PASS

## 4. 批次 D — Media3（单独提交）

- [x] 4.1 确认 3.7 已完成后才改 media3
- [x] 4.2 **RED**：守卫断言 media3 `1.10.1`（exoplayer / ui / common / session 同钉）
- [x] 4.3 **GREEN**：写入 `1.10.1`；本提交 **不得**含 Retrofit/OkHttp 变更
- [x] 4.4 API 不兼容则只在播客/视频播放路径向前修
- [x] 4.5 **RED→GREEN**：`exo_player_surface_view.xml` 与 `exo_player_texture.xml` 在 media3 1.10 下 MUST 可 inflate（Robolectric 或等价单元测试；**禁止** connectedAndroidTest）；失败 → 该批 `runtime-red`
- [x] 4.6 **BUILD**：`:app:assembleDebug` 成功
- [x] 4.7 **BUILD Release/R8**：`:app:assembleRelease` 成功（禁擅自关 minify）；失败不得开 E
- [x] 4.8 玻璃五件套 + DialogWidth 绿
- [x] 4.9 本批完成（独立 commit）

## 5. 批次 E — Retrofit / OkHttp（单独提交，勿与 D 同 commit）

- [x] 5.1 确认 4.9 已完成后才改网络栈
- [x] 5.2 **RED**：守卫断言 retrofit 与 converter-gson `3.0.0`、okhttp 与 logging-interceptor `5.4.0`；OkHttp 本体断言 MUST 针对 **解析后的** runtime/compile classpath（不得只 grep toml）
- [x] 5.3 **GREEN**：catalog 新增 okhttp 本体 `5.4.0`；force（或等价）覆盖 `okhttp` **以及** 解析到的 `okhttp-android`/`okhttp-jvm`；interceptor 同钉；retrofit `3.0.0`；classpath **不得** 4.x 与 5.x 并存
- [x] 5.4 Retrofit 3 / OkHttp 5 调用方不兼容则在 `SummaryService` / 裸 OkHttp 客户端路径向前修；**禁止**只升 interceptor 不钉本体
- [x] 5.5 **BUILD**：`:app:assembleDebug` 成功
- [x] 5.6 **BUILD Release/R8**：`:app:assembleRelease` 成功（禁擅自关 minify）；失败不得开 F
- [x] 5.7 玻璃五件套 + DialogWidth 绿
- [x] 5.8 本批完成（独立 commit）

## 6. 批次 F — 测试栈

- [x] 6.1 确认 5.8 已完成后才改测试库
- [x] 6.2 **RED**：守卫断言 androidx.test.ext:junit `1.3.0`、espresso-core `3.7.0`、uiautomator `2.4.0`、androidx.test:core 与 rules `1.7.0`
- [x] 6.3 **GREEN**：写入上列钉点（含将硬编码 `androidx.test:core` / `rules` 升到 **1.7.0**）；**不跑** connectedAndroidTest
- [x] 6.4 若存在 androidTest 源码：`compileDebugAndroidTest` / `compileReleaseAndroidTest`（或项目等价）须绿
- [x] 6.5 **BUILD**：`:app:assembleDebug` 成功
- [x] 6.6 玻璃五件套 + DialogWidth 绿
- [x] 6.7 本批完成

## 7. 批次 G — macrobenchmark / baselineprofile 插件

- [x] 7.1 确认 6.7 已完成后才改 G
- [x] 7.2 **RED**：守卫断言 benchmark-macro-junit4 `1.4.1`、profileinstaller `1.4.1` 及 baselineprofile 插件目标线
- [x] 7.3 **GREEN**：macrobenchmark `1.4.1`；profileinstaller `1.4.1`（现 1.2.2）；baselineprofile 插件随本批升到与 1.4.1 匹配的线（现为 `1.5.0-alpha07`）
- [x] 7.3b **BUILD**：`:app:assembleDebug` 与 `:app:assembleRelease` 成功；失败不得 bump
- [x] 7.4 G 失败 → `compile-red`/`runtime-red` STOP；**不得** bump 1.4.7.19；**不得**用视觉降级换绿
- [x] 7.5 本批完成（仅当 7.4 未触发失败）

## 8. 版本号更新

- [x] 8.1 **仅当 1.6–7.5 全完成** 才执行本 task
- [x] 8.2 核对当前 `1.4.7.18` / `14718`，写入 `1.4.7.19` / `14719`（仅授权字段）
- [x] 8.3 改写 `V14718ToolchainPinGuardTest` **仅** versionName/versionCode 两处为 1.4.7.19/14719；V14719 守卫同步版本钉点 **RED→GREEN**
- [x] 8.4 **BUILD**：`:app:assembleDebug` 成功；产物 version 与目标一致
- [x] 8.5 **BUILD Release/R8**：`:app:assembleRelease` 成功（禁擅自关 minify）
- [x] 8.6 本 task 完成

## 9. README 与 UPGRADE 刷新

- [x] 9.1 UPGRADE：**新开** 1.4.7.19 块，列出 A–G 各批钉点、OkHttp force、失败出口、Haze `2.0.0-alpha03` 与 Backdrop `2.0.0` **未升**、Daemon JVM 21；禁止单句「依赖升级」
- [x] 9.2 G 必须已完成；禁止在 G 未完成时写 1.4.7.19 块并宣称已交付
- [x] 9.3 README：与 1.4.7.19 对齐
- [x] 9.4 自检：无重复、与 catalog 一致
- [x] 9.5 本 task 完成

## 10. 收尾

- [x] 10.1 确认 Haze/Backdrop/AGP/Gradle/BOM/Coil 未因本 change 升高
- [x] 10.2 无视觉降级 diff；无整文件 restore
- [x] 10.3 本 task 完成
