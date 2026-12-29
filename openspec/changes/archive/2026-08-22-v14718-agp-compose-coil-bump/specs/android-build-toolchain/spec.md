## ADDED Requirements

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
