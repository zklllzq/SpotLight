# android-build-toolchain Specification

## Purpose

LightSpot Android 构建工具链与计划外库钉点：AGP/Gradle/BOM/Coil 走 1.4.7.18 拆批；1.4.7.19 再按 A–G 升 DataStore/Lifecycle/jsoup/Window/Media3/Retrofit/OkHttp/测试栈/macrobenchmark，且不得因升库改 Haze/Backdrop 或旋转页面树。

## Requirements

### Requirement: Split-batch toolchain upgrade order

本 change 对构建工具链与 Compose/Coil 的升级 MUST 按两批顺序执行：批次 A 仅升级 AGP 与 Gradle Wrapper；批次 B 仅在批次 A 的 `:app:assembleDebug` 成功后，升级 Compose BOM、Coil、对齐 `activity-compose` force，并写入应用版本 1.4.7.18 / 14718。MUST NOT 在同一未门禁提交中混合「仅工具链」与「BOM/Coil/版本」且跳过 A 门禁。

#### Scenario: Batch A completes before Batch B starts

- **WHEN** 执行者准备修改 Compose BOM 或 Coil 或 versionName/versionCode
- **THEN** 仓库 MUST 已处于 AGP 9.3.1 与 Gradle 9.5.0，且最近一次 `:app:assembleDebug` 在该工具链下成功
- **AND** MUST NOT 在 AGP/Gradle 仍为 9.1.1/9.3.1 时合并 BOM/Coil/版本变更作为「已完成工具链升级」

#### Scenario: Batch A does not bump app version

- **WHEN** 仅完成批次 A
- **THEN** versionName/versionCode MUST 仍为升级前值（1.4.7.17 / 14717）
- **AND** Compose BOM 与 Coil 钉点 MUST 仍为升级前值

### Requirement: Target dependency pins after Batch B

批次 B 完成后，主工程 MUST 钉在：AGP 9.3.1、Gradle Wrapper 9.5.0、Compose BOM 2026.08.00、Coil 3.5.0（catalog 中全部 Coil3 artifact 共用该版本）、KGP 2.4.10、versionName `1.4.7.18`、versionCode `14718`。Haze 与 Backdrop 版本 MUST NOT 因本 change 升高。

#### Scenario: Pins readable from build files

- **WHEN** 审查 `build.gradle.kts`、`gradle/wrapper/gradle-wrapper.properties`、`gradle/libs.versions.toml`、`app/build.gradle.kts`
- **THEN** 上述钉点 MUST 与目标一致
- **AND** Haze/Backdrop 坐标版本 MUST 与本 change 开始前相同

### Requirement: activity-compose force aligns to BOM

批次 B MUST 将 `activity-compose` 的 force 版本对齐到 Compose BOM 解析出的版本。若对齐后仍出现 duplicate R 或资源合并冲突，执行者 MUST 扩大排查至 lifecycle-compose 相关传递依赖与 exclude，MUST NOT 通过关闭或削弱液态玻璃采样绕过。

#### Scenario: Force matches BOM-resolved version

- **WHEN** 批次 B 依赖解析完成
- **THEN** 被 force 的 `androidx.activity:activity-compose` 版本 MUST 等于 BOM 解析版本

#### Scenario: Residual duplicate R expands investigation

- **WHEN** force 对齐后仍报告 duplicate R / 资源冲突
- **THEN** 修复路径 MUST 包含对 lifecycle-compose 传递链的排查或 exclude 调整
- **AND** MUST NOT 以满足编译为由禁用 Haze、改为 tint-only、或拆除按压形变

### Requirement: Compile-red and runtime-red stop rules

工具链升级过程中，编译失败与门禁范围内的运行时/回归失败 MUST 停止宣称交付完成，并分别以 `compile-red` / `runtime-red` 上报。MUST NOT 使用关闭 Haze、tint-only 背景、或拆除按压形变作为使构建或测试变绿的手段。

#### Scenario: Assemble failure is compile-red

- **WHEN** `:app:assembleDebug` 或（批次 B）`:app:assembleRelease` 失败
- **THEN** 该状态 MUST 视为 `compile-red`
- **AND** MUST NOT 通过视觉降级手段继续标为通过

#### Scenario: Glass regression failure is runtime-red

- **WHEN** 规定的玻璃/ANR 回归单测失败，或真机方案 B/C 冒烟失败
- **THEN** 该状态 MUST 视为 `runtime-red`
- **AND** 交付 MUST 停止直至向前修复或经用户 Ask 改范围

### Requirement: Glass and ANR regression gate for Batch B

批次 B 完成判定 MUST 同时满足：（1）下列单元测试全部通过：`AnrNoDegradeVisualMotionRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest`、`UnifiedDialogWidthRegressionTest`；（2）真机上液态玻璃方案 B 与方案 C 均完成顶栏/底栏/弹窗/按压冒烟。缺任一则 MUST NOT 标记本 change 回归通过。

#### Scenario: Missing Scheme C smoke blocks pass

- **WHEN** 仅完成方案 B 真机冒烟且单测全绿
- **THEN** 批次 B 回归 MUST NOT 记为通过

#### Scenario: Four-suite unit tests required

- **WHEN** 声称批次 B 单测门禁通过
- **THEN** 上述五个测试类 MUST 均已执行且通过

### Requirement: Release assemble verification required

批次 B MUST 成功执行 `:app:assembleRelease`（或项目等价 release 组装任务）。MUST NOT 为通过本要求而擅自关闭既有 release minify/R8 配置（除非经用户 Ask 授权）。

#### Scenario: Release assemble succeeds on Batch B

- **WHEN** 批次 B 钉点已写入
- **THEN** `:app:assembleRelease` MUST 成功退出

### Requirement: UPGRADE documents KGP out-of-matrix risk

README 与 UPGRADE 的 1.4.7.18 条目 MUST 写明 AGP/Gradle/BOM/Coil/版本钉点、拆批策略，并 MUST 明确陈述：KGP 2.4.10 官方完整支持 AGP 上限为 9.1.0，本版使用 AGP 9.3.1，属超出完整支持表且已知接受风险。

#### Scenario: UPGRADE names matrix risk

- **WHEN** 读者打开 UPGRADE 中 1.4.7.18 块
- **THEN** 文中 MUST 出现 KGP 2.4.10 与 AGP 9.3.1 超出完整支持表的说明
- **AND** MUST 列出本版工具链与库钉点

### Requirement: Visual degrade hard ban

为实现或修复本 change 相关失败，实现 MUST NOT：关闭或短路方案 B Haze；在按压/形变期将玻璃降为 tint-only；拆除可交互 Tag/按钮的按压形变或松手回弹。违反本条的变更 MUST 视为验收失败。

#### Scenario: Tint-only press path rejected

- **WHEN** 某补丁在手指按下期间将可见 chrome 的 live blur 换为仅 scrim/tint
- **THEN** 该补丁 MUST NOT 作为本 change 的合法修复被接受

### Requirement: Unplanned library sequential bumps for 1.4.7.19

计划外库升级 MUST 按批次 A→G 顺序执行：未完成上一批验收 MUST NOT 开始下一批。批次 D（media3）与批次 E（Retrofit/OkHttp）MUST NOT 落在同一 git 提交。versionName/versionCode MUST NOT 在 A–G 全部验收完成前改为 `1.4.7.19` / `14719`。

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

media3 `1.10.1` 后，`exo_player_surface_view.xml` 与 `exo_player_texture.xml` MUST 仍能 inflate。验收 MUST 使用单元测试（Robolectric 或等价），MUST NOT 使用 connectedAndroidTest。玻璃五件套通过 **不得** 单独视为 D 批 runtime 通过。

#### Scenario: HDR layout inflate is a batch D gate

- **WHEN** 批次 D 声称验收完成
- **THEN** 上述两个 PlayerView 布局 MUST 已有自动化 inflate 证据且通过

### Requirement: Target library pins after 1.4.7.19 A–G

A–G 完成后，主工程 MUST 钉在：datastore-preferences `1.2.1`、lifecycle 同族 `2.11.0`、core-ktx `1.19.0`、kotlinx-coroutines-android/core/test `1.11.0`、jsoup `1.23.1`、androidx.window `1.5.1`、media3 `1.10.1`、retrofit 与 converter-gson `3.0.0`、okhttp 与 logging-interceptor `5.4.0`、androidx.test.ext:junit `1.3.0`、espresso-core `3.7.0`、androidx.test:core 与 rules `1.7.0`、profileinstaller `1.4.1`（macrobenchmark 模块、uiautomator、benchmark-macro-junit4 与 baselineprofile 插件已于 2026-10-03 移除）、versionName `1.4.7.19`、versionCode `14719`。Haze MUST 仍为 `2.0.0-alpha03`，Backdrop MUST 仍为 `2.0.0`。AGP 9.3.1、Gradle 9.5.0、Compose BOM 2026.08.00、Coil 3.5.0 MUST NOT 因 1.4.7.19 计划外升库而改变。

#### Scenario: Pins readable from catalog after A–G

- **WHEN** 审查 `gradle/libs.versions.toml` 与 `app/build.gradle.kts` 的版本与 force
- **THEN** 上列库钉点 MUST 与目标一致
- **AND** haze 与 backdrop 版本字符串 MUST 与 1.4.7.18 收尾时相同

### Requirement: OkHttp 5.4.0 core pin and force

批次 E MUST 在 version catalog 钉 okhttp 本体 `5.4.0`，并将运行时解析的 `okhttp` **以及** 平台 artifact（`okhttp-android` / `okhttp-jvm`）对齐到 `5.4.0`。logging-interceptor MUST 同钉。MUST NOT 只升 interceptor。MUST NOT 同一 configuration 上同时出现 okhttp 4.x 与 5.x。自动化守卫 MUST 断言 **解析后的** classpath，不得仅匹配 catalog 字符串。

#### Scenario: OkHttp version is single-sourced

- **WHEN** 批次 E 依赖解析完成
- **THEN** 主工程解析到的 okhttp 本体与平台 artifact（若出现）MUST 为 5.4.0
- **AND** logging-interceptor MUST 为 5.4.0
- **AND** MUST NOT 同时解析到 okhttp 4.x 与 5.x

### Requirement: Window bump does not modify rotation tree

升级 androidx.window 时 MUST NOT 修改 `RotationPageStatePreserver`、`RotationDataBootstrap`、横竖屏 overlay 合并或 BackHandler 子栈。API 适配 MUST 限于 `LightSpotAdaptiveInfo` 及其直接调用点。无折叠屏手测时 manual-qa MUST 记「未测」，MUST NOT 记 PASS。

#### Scenario: Rotation types unchanged in window batch

- **WHEN** 审查 window 批次 diff
- **THEN** MUST NOT 出现对 `RotationPageStatePreserver` 的行为修改
- **AND** 若未在折叠屏/分屏上手测，manual-qa 对应行 MUST 记「未测」

### Requirement: TDD pin guards before catalog edits

每一库批次 MUST 先存在会因旧钉点失败的自动化断言，再改 `libs.versions.toml`。`V14718ToolchainPinGuardTest` MUST 仅更新 version 断言以匹配当前交付版本，MUST NOT 删除其对 AGP/BOM/Coil 的钉点。

#### Scenario: Pin test is red on old version

- **WHEN** 尚未把目标库改为新钉点
- **THEN** 针对新钉点的守卫测试 MUST 失败
- **AND** 写入 toml 后该断言 MUST 通过

### Requirement: UPGRADE 1.4.7.19 covers all bump themes

README 与 UPGRADE 的 1.4.7.19 条目 MUST 列出 A–G 各批钉点、OkHttp force、失败出口、Haze/Backdrop 未升，MUST NOT 以单句「依赖升级」代替分批说明。

#### Scenario: UPGRADE names each batch

- **WHEN** 读者打开 UPGRADE 中 1.4.7.19 块
- **THEN** 文中 MUST 分别出现 datastore/lifecycle/jsoup/window/media3/retrofit/okhttp/测试栈/macrobenchmark 的目标版本或等价分批标题
- **AND** MUST 写明 Haze 与 Backdrop 未升

### Requirement: No visual degrade on library compile-red

计划外库升级的 compile-red 与 runtime-red MUST 遵守 Visual degrade hard ban：MUST NOT 关闭 Haze、tint-only、或拆除按压形变以使构建或测试变绿。

#### Scenario: Library assemble failure is compile-red

- **WHEN** 任一 A–G 批次的 `:app:assembleDebug` 失败
- **THEN** 该状态 MUST 视为 `compile-red`
- **AND** MUST NOT 通过视觉降级手段继续标为通过

### Requirement: 1.4.8.01 targetSdk 37 pin

After this change ships, the main app module MUST pin `versionName` to `1.4.8.01`, `versionCode` to `14801`, and `targetSdk` to `37`. `compileSdk` MUST remain `37`. `minSdk` MUST NOT change.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts`
- **THEN** `targetSdk` MUST be `37`
- **AND** `versionName` MUST be `1.4.8.01`
- **AND** `versionCode` MUST be `14801`

#### Scenario: Version pin guard test

- **WHEN** `V14801VersionPinGuardTest` runs
- **THEN** it MUST assert the 1.4.8.01 / 14801 / targetSdk 37 pins
- **AND** `V14720VersionPinGuardTest` MUST remain unchanged as historical pin

### Requirement: Release APK enables classical v3 signing only

Release signing configuration MUST enable v1, v2, and **classical v3** APK signing with the existing release keystore. Post-quantum v3.2 signing MUST NOT be enabled in this change.

#### Scenario: Gradle signing flags

- **WHEN** release `signingConfig` is reviewed
- **THEN** `enableV3Signing` MUST be `true`
- **AND** there MUST be no v3.2 / PQC signing flag enabled

#### Scenario: Overlay install certificate unchanged

- **WHEN** a release APK is built and verified with `apksigner verify --print-certs`
- **THEN** the signing certificate SHA-256 MUST match the previous public release built with the same keystore
- **AND** UPGRADE MUST document the verification step

### Requirement: Android 17 glass and ANR regression gate

TargetSdk 37 delivery MUST pass the existing glass/ANR regression suite before marking the change complete: `AnrNoDegradeVisualMotionRegressionTest`, `LiquidGlassBlurBackendAnrRegressionTest`, `InteractiveChromePressBlurNoTintOnlyRegressionTest`, `UnifiedTagPressTransformRegressionTest`, `UnifiedDialogWidthRegressionTest`.

#### Scenario: Five-suite unit gate

- **WHEN** claiming Android 17 regression pass
- **THEN** all five listed test classes MUST have been executed and passed on the release unit test variant

### Requirement: 1.4.8.02 version pin

After this change ships, the main app MUST pin `versionName` to `1.4.8.02` and `versionCode` to `14802`. `targetSdk` / `compileSdk` / `minSdk` MUST remain as left by 1.4.8.01 unless a later authorized change says otherwise. Historical pin tests for prior versions MUST remain.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts`
- **THEN** `versionName` MUST be `1.4.8.02`
- **AND** `versionCode` MUST be `14802`

#### Scenario: Version pin guard test

- **WHEN** `V14802VersionPinGuardTest` (or equivalent) runs
- **THEN** it MUST assert the 1.4.8.02 / 14802 pins
- **AND** prior version pin guard tests MUST remain as historical pins

### Requirement: 1.4.8.03 version pin

After 1.4.8.03 ships, the main app MUST pin `versionName` to `1.4.8.03` and `versionCode` to `14803`. Historical pin tests for 1.4.8.02 and earlier MUST remain.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts` after this release
- **THEN** `versionName` MUST be `1.4.8.03`
- **AND** `versionCode` MUST be `14803`

#### Scenario: Version pin guard test

- **WHEN** `V14803VersionPinGuardTest` (or equivalent) runs
- **THEN** it MUST assert the 1.4.8.03 / 14803 pins

### Requirement: 1.4.8.02 glass and ANR regression gate

Delivery of 1.4.8.02 list-scroll work MUST pass: `AnrNoDegradeVisualMotionRegressionTest`, `LiquidGlassBlurBackendAnrRegressionTest`, `InteractiveChromePressBlurNoTintOnlyRegressionTest`, `UnifiedTagPressTransformRegressionTest`, and `UnifiedDialogWidthRegressionTest`.

#### Scenario: ANR suite green before install claim

- **WHEN** claiming this change ready for debug install verification
- **THEN** the listed ANR/glass unit tests MUST have passed on the release unit test variant

### Requirement: 1.4.8.08 version pin

After 1.4.8.08 ships, the main app MUST pin `versionName` to `1.4.8.08` and `versionCode` to `14808`. Historical pin tests for 1.4.8.07 and earlier MUST remain. Historical 1.4.8.07 pin guards MUST lock the UPGRADE `{#upgrade-14807}` section, MUST NOT require the current package to stay on 14807.

#### Scenario: Build file pins readable

- **WHEN** reviewing `app/build.gradle.kts` after this release
- **THEN** `versionName` MUST be `1.4.8.08`
- **AND** `versionCode` MUST be `14808`

#### Scenario: Historical 14807 guard stays on documents

- **WHEN** `V14807VersionPinGuardTest` (or equivalent) runs on 1.4.8.08
- **THEN** it MUST lock the 14807 UPGRADE anchor
- **AND** MUST NOT fail solely because current `versionName` is `1.4.8.08`

### Requirement: 1.4.8.07 version pin

After 1.4.8.07 shipped, historical pin tests MUST lock the UPGRADE `{#upgrade-14807}` section and historical capabilities. Historical 1.4.8.03 pin guards MUST lock the UPGRADE `{#upgrade-14803}` section, MUST NOT require the current package to stay on 14803 or 14807.

#### Scenario: Historical 14807 documents remain

- **WHEN** `V14807VersionPinGuardTest` (or equivalent) runs
- **THEN** it MUST lock the 14807 UPGRADE anchor and `versionCode 14807` in that section
- **AND** MUST NOT require current `versionName` to stay `1.4.8.07`

### Requirement: 1.5.1.04 toolchain pin

Current shipping toolchain MUST use AGP **9.5.3**, Kotlin **2.4.21**, Gradle Wrapper **9.9.4**, Java bytecode target **25**, NDK **30.0.16248370**, build-tools **37.0.0**, CMake **4.1.2**, Compose BOM **2026.12.00**, Coil **3.7.0** (every Coil3 artifact shares this catalog pin), Lifecycle **2.11.1**, MockK **1.14.13**, Robolectric **4.18.1**, and Kyant Backdrop **2.0.2**. `versionName` MUST be `1.5.1.04` and `versionCode` MUST be `15104`. The 1.5.1.04 package keeps the 1.5.1.03 toolchain pins. Version code `15103` remains the previous package. MNN MUST be built without Vulkan and without QNN. sqlite-vec MUST be tag `v0.1.10-alpha.4`. The SQLite amalgamation headers used to compile that extension MUST be **3.54.1**. Compose BOM MUST be **2026.12.00** (UI / Foundation / Animation / Runtime **1.13.1**, Material3 **1.5.0**). `compileSdk` minor API level MUST be **37.2** because Kyant Backdrop 2.0.2 requires it. `targetSdk` MUST remain **37**. Version codes **15017** through **15104** MUST be declared with no storage changes. Historical pins for 1.5.1.03 and earlier MUST remain as records and MUST NOT require the current package to stay on those versions.

#### Scenario: Build files pin 1.5.1.04

- **WHEN** reviewing the build files after this release
- **THEN** `versionName` MUST be `1.5.1.04`
- **AND** `versionCode` MUST be `15104`
- **AND** AGP MUST be `9.5.3`
- **AND** Gradle Wrapper MUST be `9.9.4`
- **AND** the MNN setup script MUST NOT enable Vulkan or QNN

### Requirement: 1.5.1.03 toolchain pin

The 1.5.1.03 toolchain pin is historical. That release used AGP **9.5.3**, Kotlin **2.4.21**, Gradle Wrapper **9.9.4**, Java bytecode target **25**, NDK **30.0.16248370**, build-tools **37.0.0**, CMake **4.1.2**, Compose BOM **2026.12.00**, Coil **3.7.0**, Lifecycle **2.11.1**, MockK **1.14.13**, Robolectric **4.18.1**, Kyant Backdrop **2.0.2**, `versionName` `1.5.1.03`, and `versionCode` `15103`. Current shipping pins are the 1.5.1.04 requirement. This requirement MUST NOT require the current package to stay on `1.5.1.03` or `versionCode` `15103`.

#### Scenario: Build files pin 1.5.1.03

- **WHEN** reviewing the 1.5.1.03 historical pin
- **THEN** that record MUST keep `versionName` `1.5.1.03`
- **AND** that record MUST keep `versionCode` `15103`
- **AND** the current package MUST NOT be required to stay on `15103`

### Requirement: 1.5.0.07 toolchain pin

The 1.5.0.07 toolchain pin is historical. That release used AGP **9.5.0**, Kotlin **2.4.21**, Gradle Wrapper **9.9.3**, Java bytecode target **25**, NDK **30.0.16248370**, build-tools **37.0.0**, CMake **4.1.2**, Compose BOM **2026.09.00**, `versionName` `1.5.0.07`, and `versionCode` `15007`. MNN was built without Vulkan and without QNN. sqlite-vec was tag `v0.1.10-alpha.4`. The SQLite amalgamation headers used to compile that extension were **3.54.1**. The Gradle Wrapper bumps from **9.8.2** to **9.9.1** and from **9.9.1** to **9.9.3** did not change AGP, Kotlin, NDK, build-tools, CMake, Compose BOM, the Java bytecode target, or the native runtime pins. Current shipping pins are the 1.5.1.04 requirement. This requirement MUST NOT require the current package to stay on `1.5.0.07`, `versionCode` `15007`, AGP **9.5.0**, or Gradle Wrapper **9.9.3**.

#### Scenario: Build files pin 1.5.0.07

- **WHEN** reviewing the 1.5.0.07 historical pin
- **THEN** that record MUST keep `versionName` `1.5.0.07`
- **AND** that record MUST keep `versionCode` `15007`
- **AND** AGP in that record MUST be `9.5.0`
- **AND** Gradle Wrapper in that record MUST be `9.9.3`
- **AND** the current package MUST NOT be required to stay on `15007` or Gradle Wrapper `9.9.3`

### Requirement: 1.4.9.14 toolchain and native runtime pin

The 1.4.9.14 toolchain pin is historical. That release used AGP **9.5.0**, Kotlin **2.4.21**, Gradle Wrapper **9.8.2**, Java bytecode target **25**, NDK **30.0.16248370**, build-tools **37.0.0**, CMake **4.1.2**, Compose BOM **2026.09.00**, `versionName` `1.4.9.14`, and `versionCode` `14914`. MNN was built without Vulkan and without QNN. sqlite-vec was tag `v0.1.10-alpha.4`. The SQLite amalgamation headers used to compile that extension were **3.54.1**. Current shipping pins are the 1.5.1.04 requirement. This requirement MUST NOT require the current package to stay on `1.4.9.14`, `versionCode` `14914`, or Gradle Wrapper **9.8.2**.

#### Scenario: Build files pin 1.4.9.14

- **WHEN** reviewing the 1.4.9.14 historical pin
- **THEN** that record MUST keep `versionName` `1.4.9.14`
- **AND** that record MUST keep `versionCode` `14914`
- **AND** AGP in that record MUST be `9.5.0`
- **AND** the MNN setup script MUST NOT enable Vulkan or QNN
- **AND** the current package MUST NOT be required to stay on `14914` or Gradle Wrapper `9.8.2`

### Requirement: 1.4.8.07 Gradle wrapper pin

As of 1.4.8.07 the wrapper pin was Gradle Wrapper **9.7.1** with AGP 9.3.1. That pin MUST remain a historical record and MUST NOT replace the current 1.5.1.04 pins. Historical 9.5.0 pins remain as 1.4.7.18 records.

#### Scenario: Wrapper is 9.7.1

- **WHEN** reviewing the Gradle Wrapper after this release
- **THEN** the wrapper version MUST be `9.7.1`
- **AND** AGP MUST remain `9.3.1`

### Requirement: 1.4.9.07 version and Backdrop 2.0.1 pin

The 1.4.9.07 pin is historical. That release set `versionName` to `1.4.9.07`, `versionCode` to `14907`, and Kyant `backdrop` to `2.0.1`. The bump did not change the glass scheme away from Kyant Backdrop, did not reintroduce Haze, and did not change Compose BOM `2026.08.00`. If 2.0.1 had failed to compile, the build was required to stay failed rather than strip Backdrop. Current shipping backdrop is the 1.5.1.04 pin. This requirement MUST NOT require the current package to stay on backdrop `2.0.1`.

#### Scenario: Gradle pins readable

- **WHEN** reviewing the build files after this change
- **THEN** `versionName` MUST be `1.4.9.07`
- **AND** `versionCode` MUST be `14907`
- **AND** that record MUST keep backdrop `2.0.1`
- **AND** the current package MUST NOT be required to stay on backdrop `2.0.1`

#### Scenario: Incompatible Backdrop does not strip glass

- **WHEN** backdrop 2.0.1 fails to compile with Compose BOM `2026.08.00`
- **THEN** the build MUST remain failed until the pin is compatible
- **AND** the glass implementation MUST still be Kyant Backdrop
