## ADDED Requirements

### Requirement: Unplanned library sequential bumps for 1.4.7.19

本 change 对计划外库的升级 MUST 按批次 A→G 顺序执行：未完成上一批验收（该批 `assembleDebug` 或该批规定单测绿，且未出现 compile-red/runtime-red）MUST NOT 开始下一批。批次 D（media3）与批次 E（Retrofit/OkHttp）MUST NOT 落在同一 git 提交。versionName/versionCode MUST NOT 在 A–G 全部验收完成前改为 `1.4.7.19` / `14719`。

#### Scenario: Next batch waits on previous gate

- **WHEN** 执行者准备修改 jsoup 版本
- **THEN** 仓库 MUST 已完成批次 A 的 datastore/lifecycle/core-ktx/coroutines 钉点且最近一次 `:app:assembleDebug` 成功
- **AND** MUST NOT 在批次 A 仍为旧钉点时把 B–G 与 A 混为一次未门禁提交

#### Scenario: Version bump waits for A through G

- **WHEN** 仅完成批次 A–F 或更少，或批次 G 未验收
- **THEN** versionName/versionCode MUST 仍为 `1.4.7.18` / `14718`
- **AND** MUST NOT 宣称已交付 1.4.7.19

#### Scenario: G failure blocks 1.4.7.19

- **WHEN** 批次 G（macrobenchmark 或 baselineprofile 插件）失败
- **THEN** 执行者 MUST 停止批次 G 并向前修或 Ask
- **AND** MUST NOT 写入 1.4.7.19 / 14719
- **AND** MUST NOT 用视觉降级使 G 变绿

### Requirement: Media3 1.10 HDR PlayerView layouts inflate

批次 D 将 media3 升到 `1.10.1` 后，`app/src/main/res/layout/exo_player_surface_view.xml` 与 `exo_player_texture.xml` MUST 仍能 inflate。MUST NOT 仅以玻璃回归单测作为该批 runtime 门禁。验收 MUST 使用单元测试（Robolectric 或等价），MUST NOT 使用 connectedAndroidTest。

#### Scenario: HDR layout inflate is a batch D gate

- **WHEN** 批次 D 声称验收完成
- **THEN** 上述两个 PlayerView 布局 MUST 已有自动化 inflate 证据且通过
- **AND** 玻璃五件套通过 **不得** 单独视为 D 批 runtime 通过

### Requirement: Target library pins after 1.4.7.19 A–F

A–F 完成后，主工程 MUST 钉在：datastore-preferences `1.2.1`、lifecycle 同族 `2.11.0`、core-ktx `1.19.0`、kotlinx-coroutines-android、kotlinx-coroutines-core 与 kotlinx-coroutines-test `1.11.0`、jsoup `1.23.1`、androidx.window `1.5.1`、media3 `1.10.1`、retrofit 与 converter-gson `3.0.0`、okhttp 与 logging-interceptor `5.4.0`、androidx.test.ext:junit `1.3.0`、espresso-core `3.7.0`、uiautomator `2.4.0`、androidx.test:core 与 androidx.test:rules `1.7.0`、benchmark-macro-junit4 与 profileinstaller `1.4.1`、versionName `1.4.7.19`、versionCode `14719`。Haze MUST 仍为 `2.0.0-alpha03`，Backdrop MUST 仍为 `2.0.0`。AGP 9.3.1、Gradle 9.5.0、Compose BOM 2026.08.00、Coil 3.5.0 MUST NOT 因本 change 改变。

#### Scenario: Pins readable from catalog after A–F

- **WHEN** 审查 `gradle/libs.versions.toml` 与 `app/build.gradle.kts` 的版本与 force
- **THEN** 上列库钉点 MUST 与目标一致
- **AND** haze 与 backdrop 版本字符串 MUST 与本 change 开始前相同

### Requirement: OkHttp 5.4.0 core pin and force

批次 E MUST 在 version catalog 增加 okhttp 本体 `5.4.0`，并将运行时解析的 `com.squareup.okhttp3:okhttp` **以及** OkHttp 5 平台 artifact（`okhttp-android` 与/或 `okhttp-jvm`，以实际解析为准）对齐到 `5.4.0`（force 或等价 resolution）。logging-interceptor MUST 同为 `5.4.0`。MUST NOT 只升 interceptor 而让本体或平台 artifact 未钉死。MUST NOT 在同一 configuration 的 classpath 上同时出现 okhttp 4.x 与 5.x。

#### Scenario: OkHttp version is single-sourced

- **WHEN** 批次 E 依赖解析完成
- **THEN** 主工程解析到的 okhttp 本体版本 MUST 为 5.4.0
- **AND** logging-interceptor 版本 MUST 为 5.4.0
- **AND** 若 classpath 出现 `okhttp-android` 或 `okhttp-jvm`，其版本 MUST 为 5.4.0
- **AND** 自动化守卫 MUST 断言 **解析后的** runtime/compile classpath（不得仅匹配 catalog 字符串）中上述坐标为 5.4.0，且 MUST NOT 同时解析到 okhttp 4.x 与 5.x

### Requirement: Window bump does not modify rotation tree

批次 C 升级 androidx.window 时，实现 MUST NOT 修改 `RotationPageStatePreserver`、`RotationDataBootstrap`、横竖屏 overlay 合并方式或 BackHandler 子栈。API 适配 MUST 限于 `LightSpotAdaptiveInfo` 及其直接调用点。

#### Scenario: Rotation types unchanged in window batch

- **WHEN** 审查批次 C 的 diff
- **THEN** MUST NOT 出现对 `RotationPageStatePreserver` 的行为修改
- **AND** `LightSpotAdaptiveInfo` 仍 MUST 使用 `WindowInfoTracker` / `FoldingFeature` 作为窗口姿态来源
- **AND** 若未在折叠屏/分屏上手测，manual-qa 对应行 MUST 记「未测」，MUST NOT 记 PASS

### Requirement: TDD pin guards before catalog edits

每一库批次 MUST 先存在会因旧钉点失败的自动化断言（新建 `V14719UnplannedDepPinGuardTest` 或该批回归测），再修改 `libs.versions.toml`。`V14718ToolchainPinGuardTest` MUST 仅更新 versionName/versionCode 断言以匹配 1.4.7.19/14719，MUST NOT 删除其对 AGP/BOM/Coil 的钉点断言。

#### Scenario: Pin test is red on old version

- **WHEN** 尚未把 datastore-preferences 改为 1.2.1
- **THEN** 针对 1.2.1 的守卫测试 MUST 失败
- **AND** 将该版本写入 toml 后该断言 MUST 通过

### Requirement: UPGRADE 1.4.7.19 covers all bump themes

README 与 UPGRADE 的 1.4.7.19 条目 MUST 列出 A–G 各批钉点、OkHttp force、失败出口、Haze/Backdrop 未升，且 MUST NOT 以单句「依赖升级」代替分批说明。

#### Scenario: UPGRADE names each batch

- **WHEN** 读者打开 UPGRADE 中 1.4.7.19 块
- **THEN** 文中 MUST 分别出现 datastore/lifecycle/jsoup/window/media3/retrofit/okhttp/测试栈/macrobenchmark 的目标版本或等价分批标题
- **AND** MUST 写明 Haze 与 Backdrop 未升

### Requirement: No visual degrade on library compile-red

计划外库升级过程中的 compile-red 与 runtime-red MUST 遵守既有 Visual degrade hard ban：MUST NOT 关闭 Haze、tint-only、或拆除按压形变以使构建或测试变绿。

#### Scenario: Library assemble failure is compile-red

- **WHEN** 任一 A–G 批次的 `:app:assembleDebug` 失败
- **THEN** 该状态 MUST 视为 `compile-red`
- **AND** MUST NOT 通过视觉降级手段继续标为通过
