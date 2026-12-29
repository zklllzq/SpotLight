---
surface: android-native
req-deliver-change: frosted-to-liquid-glass
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

LightSpot 当前顶栏/底栏/横屏左栏使用 Chris Banes Haze 1.6.10 毛玻璃（API 31+），样式参数为 `blurRadius=20dp` / `noiseFactor=0.15` / 单层 `HazeTint(barColor.copy(alpha=0.30/0.24))`。iOS 26 液态玻璃（WWDC 2025）引入 real-time lensing（UV remap 边缘向内 warp）+ Fresnel specular（`pow(dot(dir,lightDir),specPower)*edgeFactor`）+ rim light（`pow(edgeFactor,2.5)*0.4`）+ adaptive shadow/tint，视觉质感显著优于静态高斯模糊。

当前 minSdk=26 维持 7 处 frosted 相关 `>= S` 降级分支 + 6 处非 frosted `< S` 早退，增加渲染管线复杂度。「资讯缓存」设置页命名与入口位置已不符合其承载内容（将承载液态玻璃开关等更多设置）。「我的习惯」页面三组别（关注主题/关注标签/近期阅读）用 `UnifiedCardContainer` + 卡片内自定义 Row 标题，未完全遵循 `unified-components.mdc` 的 `UnifiedSectionLabel` + `UnifiedCard` 组标签 + 卡片组规范。

端侧 LLM 推理后端为 MNN（CPU/OpenCL/Vulkan 按设备 SoC 自动选），Embedding 为 NPU（PreVec）+ OpenCL fallback。AGSL `RuntimeShader` 在 GPU 合成单元执行，与 LLM 推理存在潜在 GPU 抢占风险，但用户明示「推理期间不降级」。

## Goals / Non-Goals

**Goals:**

- 方案 B（默认）：Haze 多层 tint（基色 + 顶部白高光）+ rim light Canvas + `blurRadius 20→28dp` + `noiseFactor 0.15→0.06`
- 方案 C（开关开 + API 33+）：AGSL 单 pass 完成 blur + lensing（UV remap）+ Fresnel specular + rim light，以 iOS 26 液态玻璃视觉特征为目标
- 全局液态玻璃开关 `LocalLiquidGlassEnabled`，应用根 Composable 树顶层注入，所有 unified 视觉组件复用
- 统一渲染入口 `LiquidGlassBackgroundLayer` + 通用渲染器 `LiquidGlassRenderer`（RenderEffect 按 params key 缓存，动画期间零重建，inputScale 降采样）
- 推理期间**不降级**液态玻璃；不影响端侧 LLM 推理稳定性与速度（靠 GPU/NPU/CPU 错峰 + 单 pass + 静态不重算）
- 不影响页面切换/跳转/动画（blur 层跟随 `graphicsLayer` transform，RenderEffect 不重建）
- minSdk 26 → 31，删除 frosted 降级分支 + 非 frosted `< S` 早退
- 「资讯缓存」→「更多设置」改名 + 入口迁移至「其他工具」组别最下方 + icon `Tune`
- 「我的习惯」三组别拆为 `UnifiedSectionLabel` 组标签 + `UnifiedCard` 内容卡
- 液态玻璃开关纳入配置导入导出，`CONFIG_VERSION` 保持 1，跨 API 导入语义（31-32 尊重 true 但走方案 B）
- 版本号 `1.4.7.01`（`versionCode 14701`）

**Non-Goals:**

- `UnifiedDialog` / `UnifiedPanel` / `UnifiedCard` 接入液态玻璃（未来扩展，本 change 仅建立基础设施 + 顶栏/底栏/Rail）
- iOS 26 陀螺仪响应 specular（Android 无系统级陀螺仪 specular API；本 change 用静态光方向模拟 Fresnel，不追踪设备姿态）
- iOS 26 morphing（多 glass 元素融合，需 `GlassEffectContainer` 等价物；本 change 不实现元素间 morphing）
- 降低 minSdk 以下的兼容回退（minSdk 31 是破坏性变更，API≤30 不支持）
- 液态玻璃开关默认开（用户明示默认关）

## Decisions

### D1: 方案 C 采用 AGSL 接管所有视觉处理，Haze 1.6.10 仅做背景采样捕获（开关开时）

**选择**（STOP_5 实施暴露技术阻塞后用户决策选项 X）：
- Haze 1.6.10 `hazeSource`/`hazeEffect` 机制做背景采样捕获（`blurRadius=0`，只画清晰采样源到目标层，不 blur）
- AGSL `RuntimeShader` + `RenderEffect.createRuntimeShaderEffect` 套在 Haze 采样层之上 `graphicsLayer`，对清晰背景做单 pass blur + lensing（UV remap 真折射）+ Fresnel specular + rim light
- AGSL `src` = Haze 画的清晰背景内容 → 真折射（对清晰像素 UV remap，非对已 blur 像素位移）

**技术事实**（Phase 5 调研）：
- Android `RenderEffect.createRuntimeShaderEffect` 的 shader `src` 只能采样所应用 View 自身栅格化输出，**不能跨 View 采样背景**
- Haze 1.6.10 `HazeEffectScope` 不支持完全自定义 RenderEffect 注入（那是 Haze 2.0 `VisualEffect` 接口，但 2.0 是 alpha03，生产风险高）
- Haze `hazeSource`/`hazeEffect` 是 Android 上唯一成熟的背景采样捕获基础设施
- `blurRadius=0` 合法（#686 fix），Haze 只画采样源不 blur

**替代方案**：
- Haze+AGSL 叠加（Haze blur 20dp + AGSL 后处理 lensing 对已 blur 像素，非真折射）—— 否决，效果打折
- 升级 Haze 2.0 alpha03 用 VisualEffect —— 否决，alpha 风险

**理由**：选项 X 满足"AGSL 完全接管视觉渲染"意图——AGSL 接管所有视觉处理（blur+lensing+specular+rim），Haze 仅提供背景采样捕获基础设施（非视觉处理）；用 Haze 1.6.10 stable 无 alpha 风险；真折射（对清晰背景 UV remap）达 iOS 26.5 级别。morphing（多 glass 融合）作为下个 change 目标。

### D2: 全局开关 `LocalLiquidGlassEnabled` 应用根顶层注入

**选择**：`val LocalLiquidGlassEnabled = compositionLocalOf<Boolean> { false }`（unified 层定义，禁止 `data.*`）；`MainActivity` 根 Composable 树顶层 `CompositionLocalProvider` 注入，高于 `AdaptiveScaffold`/`TopBarFrostedBackdropHost`/`UnifiedDialog`/`UnifiedPanel`。

**替代方案**：每页独立注入 / AdaptiveScaffold 层注入。

**理由**：开关是全局液态玻璃方案总开关，后续任意 unified 视觉组件（Dialog/Panel/Card）接入时直接 `LocalLiquidGlassEnabled.current`，无需各页重复注入；顶层一次注入全树共享，子树禁止覆盖，避免状态不一致。

### D3: 推理期间不降级，靠 GPU/NPU/CPU 错峰 + shader 优化

**选择**：不订阅推理状态、不引入 `LocalInferenceActive`、推理期间液态玻璃效果不变。

**替代方案**：订阅 `OnDeviceLlmManager` 推理状态，推理中降级为方案 B scrim。

**理由**：用户明示「推理期间不允许降级」。LLM 推理主负载在 CPU（MNN CPU 后端）或 NPU（Embedding），AGSL 在 GPU 合成单元，硬件资源错峰；主 LLM 若用 OpenCL/Vulkan GPU 后端，shader 单 pass + 降采样（inputScale 0.75）+ 静态不重算（无内容变化时图层不 invalidate）+ RenderEffect 缓存使 GPU 占用短促。若真机验证发现推理耗时退化 > 5%，**不降级**，改走 shader 内部进一步降采样 / 减少 lensing 采样次数（参数级优化，视觉无感知差异）。

### D4: CONFIG_VERSION 保持 1，范式 A 纳入导入导出

**选择**：`ExportedConfig.liquidGlassEnabled: Boolean? = null` + `@SerializedName("liquid_glass_enabled")`；导出读 `LiquidGlassSettingsDataStore.liquidGlassEnabled.first()`；导入 `cfg.liquidGlassEnabled?.let { setLiquidGlassEnabled(it) }`（`writeToDataStores` + `ConfigExportImportStreamImport` 两处同步）；`CONFIG_VERSION` 不升。

**替代方案**：非空 `Boolean = false` + 无条件写回（旧包会覆盖本地）。

**理由**：范式 A（`Boolean? = null` + `?.let`）确保旧包缺字段时 Gson 得 null → `.let` 不执行 → 保留设备当前值；跨 API 导入语义：33+ 导出 true → 31-32 导入后 DataStore 值为 true 但开关 UI 不显示（API<33 整组不渲染），渲染时 `LocalLiquidGlassEnabled && API>=33` 判断，31-32 本就走方案 B，值 true 无影响；设备升级到 33+ 时开关自动显示且为 true。

### D5: 「我的习惯」拆 `UnifiedSectionLabel` 组标签 + `UnifiedCard` 内容卡

**选择**：三组别从 `ProfileAccentSectionCard`（`UnifiedCardContainer` + 卡片内自定义 Row 标题）拆为 `UnifiedSectionLabel` 组标签 + `UnifiedCard` 内容卡；近期阅读用 `UnifiedCard(onClick = {})` 空点击 + 内部 `Column.clickable` 保留逐项点击。

**替代方案**：保留 `UnifiedCardContainer` + 仅清理自定义 Row。

**理由**：符合 `unified-components.mdc`「组间距（`UnifiedSectionLabel`）」规范；`UnifiedCard` 提供完整视觉样式（组圆角/容器色/组内分隔线）；近期阅读是列表内多项点击，整卡 onClick 不适用，用空 onClick + 内部 clickable 保留交互。

### D6: iOS 26 液态玻璃视觉目标参数（方案 C 首版）

**选择**：AGSL shader 实现 4 层（参考 Ken Sorrell web 复刻 + iOS 26 参考）：
1. **Lensing（UV remap）**：边缘法线方向位移，采样 UV 沿到边缘距离衰减，`lensStrength` 控制位移幅度
2. **Blur**：多采样高斯，`blurRadius` 控制半径
3. **Fresnel Specular**：`spec = pow(max(dot(dir, lightDir), 0.0), specPower) * edgeFactor`，静态光方向（不追踪陀螺仪，`lightDir` 编译期常量）
4. **Rim light**：`rim = pow(edgeFactor, 2.5) * 0.4`

首版参数起点：`blurRadius=24dp` / `lensStrength=0.35` / `specularIntensity=0.5` / `specPower=32` / `rimIntensity=0.4`；inputScale=0.75。

**视觉验收硬 gate（STOP_4 用户决策）**：首版参数仅为起点，**Phase 5 真机调参为硬 gate** —— AGSL shader 参数必须在真机上反复调参至 iOS 26.5 液态玻璃级别（lensing 边缘位移幅度 / Fresnel 高光位置与强度 / rim 光带宽度对标 iOS 26.5 参考图），**未达标不进 Phase 7**。参数集中在 `LiquidGlassRenderer`，不动调用方。

**替代方案**：延到 Phase 5 真机调参 / 中等参数 / visual-review=yes 跑 mockup 定稿。

**理由**：用户明示「以 iOS 26.5 效果为目标定首版参数」+ STOP_4 反馈「iOS 26.5 级别统一液态玻璃设计语言应该在本期落地」；visual-review=no 靠真机对标（adb screencap 对比 iOS 26.5 参考图），不增加 mockup 环节；Phase 5/6 反复调参至达标。

### D7: `FrostedBarBackgroundLayer` 委托给 `LiquidGlassBackgroundLayer`

**选择**：新建 `LiquidGlassBackgroundLayer`（unified 层统一入口），`FrostedBarBackgroundLayer` 改为委托，保持签名不变，9 个现有调用点零改动。

**理由**：保护现有调用链（`UnifiedBottomToolbar`/`FrostedLShapeChrome`/`NavigationRailFrostedStrip`/`TopBarFrostedHorizontalEdgeFade` 等），降低改造风险；未来其他组件接入时直接调 `LiquidGlassBackgroundLayer`。

## Risks / Trade-offs

- **[AGSL shader 真机调参达 iOS 26.5 级别]** → Phase 5 真机调参为硬 gate（STOP_4 决策），参数反复调至 lensing/Fresnel/rim 对标 iOS 26.5 参考图，未达标不进 Phase 7；shader 参数集中在 `LiquidGlassRenderer`，不动调用方
- **[GPU 与 LLM 推理抢占]** → 不降级；shader 单 pass + 降采样 + 静态不重算 + RenderEffect 缓存；T6 验证推理耗时退化 < 5%；若超阈值走参数级优化（进一步降采样 / 减少 lensing 采样次数）
- **[`createRuntimeShaderEffect` 与 `hazeSource` 采样兼容]** → 选项 X 路径：Haze blurRadius=0 画清晰采样源到目标层，AGSL RenderEffect 套在该层 graphicsLayer 上对清晰背景做 blur+lensing+specular+rim；T6 真机验证 AGSL src 正确采样 Haze 画的内容；若 Haze blurRadius=0 仍有残留 blur pass，半径 0 视觉等效清晰
- **[L 形横屏 AGSL 拐角 lensing 失真]** → `FrostedLShapeChrome` 容器 `graphicsLayer { clip = false }`；shader 边缘处理按矩形分桶（顶栏横条 + Rail 列分别 `LiquidGlassBackgroundLayer` 实例，共用 pageHazeState）；T6 真机验证无交界断层
- **[多组件同屏 RenderEffect 缓存命中]** → `rememberLiquidGlassRenderEffect` 按 params key 缓存；顶栏+底栏+横屏 Rail params 相同则复用同一 RenderEffect 实例；T6 验证
- **[minSdk 31 破坏性]** → UPGRADE 迁移说明明确告知 API<31 用户无法升级；README 同步
- **[mem-003 语义变化]** → Phase 7 supersedes 更新 memory（降级分支已不存在）
- **[「我的习惯」近期阅读整卡 onClick 与列表项点击张力]** → `UnifiedCard(onClick = {})` 空点击 + 内部 `Column.clickable`；Phase 5 验证按压动效不干扰列表项点击

## Migration Plan

1. **构建配置**：`app/build.gradle.kts` `minSdk 26→31` / `versionCode 14622→14701` / `versionName "1.4.6.22"→"1.4.7.01"`
2. **渲染管线**：先建 `LiquidGlassBackgroundLayer` + `LiquidGlassRenderer` + `LocalLiquidGlassEnabled`，再改 `FrostedBarBackgroundLayer` 委托，最后调样式参数（方案 B）+ AGSL shader（方案 C）
3. **开关 + DataStore**：建 `LiquidGlassSettingsDataStore` → `AppContainer` 注册 → `MainActivity` 顶层注入 → `MoreSettingsScreen` 视觉效果组
4. **配置导入导出**：`ConfigExportImport.kt` + `ConfigExportImportStreamImport.kt` + `ConfigImportExportScreen.kt` + 单测
5. **页面改名**：`FeedCacheSettingsScreen`→`MoreSettingsScreen` + 路由 + 入口迁移
6. **「我的习惯」卡片重构**：`MyAiProfileScreen.kt` 三组别拆分
7. **文档**：README 首部版本行 + UPGRADE 新 1.4.7.01 块（含 minSdk 31 迁移说明 + 液态玻璃开关说明 + 卡片规范化说明）
8. **回滚**：若 AGSL 真机验证失败，开关默认关（方案 B）已可独立发版；方案 C 可延迟到下个版本

## Open Questions

- ~~STOP_3 Ask：surface 确认（android-native）+ 视觉审阅启用（visual-review-yes/no）~~ → 已决：surface=android-native / visual-review=no（豁免签字关，靠 T11 真机验证）
- Phase 5 真机调参：AGSL shader 首版参数微调
- Phase 6 QA：推理耗时退化基线对比（开关关 vs 开，同输入，多次取中位）/ 多组件同屏 GPU 占用 / L 形横屏交界

## 统一审计报告

> 分支：main | 更新：2026-07-02T02:30+08:00 | 模式：HOLD SCOPE | 阶段：1 CEO + 2B-a + 3 eng

### 一句话结论

plan 已可实施：方案 B/C 双方案 + 全局开关 + 基础设施 + minSdk 31 + 设置页改名 + 卡片规范化 + 版本 1.4.7.01，决策/风险/memory 合规完整，3 处小补充后进 Phase 5。

### 阶段状态（表）

| 阶段 | 状态 | 说明 |
|---|---|---|
| 0A office-hours | SKIP | 问题清晰 |
| 0B health | SKIP | 新功能+重构，health 基线非关键 |
| 1 plan-ceo-review | DONE | Step 0 0A/0B/0C 分析 + 0C-bis 选 B 理想架构 + 0F HOLD SCOPE；复杂度 ~25 文件超阈值但每项用户明示/技术必需无冗余；11-section 精简审计 PASS |
| 2A design-consultation | SKIP | design.md 已写 |
| 2B-a plan-design-review 文字 | DONE | UI 规格完整（方案 B/C 参数 + iOS 26.5 目标 + 视觉效果组开关 UI + 卡片规范）；visual-review=no 豁免 2B-b mockup |
| 3 plan-eng-review | DONE | 架构（委托+顶层注入+缓存）/ 测试（往返单测+委托单测+真机）/ 性能（单 pass+降采样+不降级）/ 边界（跨 API 导入+L 形+31-32 隐藏）PASS |
| 4 investigate | SKIP | 非 bug |

### 你已确认的决定

- 方案 B+C 都做，开关控制（INIT）
- 开关默认关（INIT + stop2-d-2）
- AGSL 完全接管渲染（stop1-d）
- 开关仅 API 33+ 显示（stop1-d）
- 推理期间不降级（用户明示）
- 开关副标题含性能说明（stop2-d-c）
- 方案 C 是 P0（stop2-d-c）
- 「我的习惯」同 change（stop2-d-c）
- 31-32 尊重 true 但走方案 B（stop2-d-5）
- 仅顶栏液态 + 卡片规范化（卡片不模糊）（stop2-d-6）
- surface=android-native / visual-review=no（STOP_3）
- 0C-bis B 理想架构 / 0F HOLD SCOPE（STOP_4）
- 版本 1.4.7.01 / versionCode 14701（INIT 授权）

### 待你决定

- 无阻塞项；3 处小补充（见下方专业修改摘要）已直接补入 plan，无需 Ask
- **STOP_4 用户追加决策**：iOS 26.5 级别液态玻璃视觉必须本期落地 → 选 B（维持 visual-review=no，Phase 5/6 真机调参为硬 gate，未达标不进 Phase 7）→ 已更新 design.md D6 + Risks + tasks T11.3 + specs/liquid-glass-rendering 方案 C 验收标准

### 专业修改摘要

1. **T2.2 agsl shader `lightDir` uniform 明确化**：D6 说静态光方向不追踪陀螺仪，`lightDir` 应为编译期常量或 uniform 但运行期不变 → 已在 design.md D6 明确"静态光方向（不追踪陀螺仪）"
2. **T11.6 推理耗时基线测量方法明确化**：Open Questions 已补"开关关 vs 开，同输入，多次取中位"
3. **T4.1 `hazeSource` 采样路径真机验证**：D3 Risks 已列"`createRuntimeShaderEffect` 与 `hazeSource` 采样兼容"→ 回退方案为对内容层 `graphicsLayer` 直接套 RenderEffect（绕过 Haze 采样）

### 明确不做（NOT in scope）

- UnifiedDialog / UnifiedPanel / UnifiedCard 接入液态玻璃（未来扩展）
- iOS 26 陀螺仪响应 specular（Android 无系统级 API）
- iOS 26 morphing（多 glass 元素融合）
- 降低 minSdk 以下的兼容回退
- 液态玻璃开关默认开

### Memory 合规

**PASS** — 触达 memory 条目：
- mem-003 topbar-frosted-glass（high）：minSdk 31 后降级分支不存在，一致；Phase 7 supersedes 更新
- mem-004 chip-layout-margins（high）：未动冻结数值；rim light Canvas 仅 matchParentSize 叠加
- mem-010 llm-prompt-quality（high）：推理不降级，不缩短 LLM 输入换性能
- mem-001/015 unified-dialog-fade / unified-panel-gesture（high）：本 change 不动 Dialog/Panel 液态玻璃
- mem-018/029 foreground-task-lease / capability-userstop：不适用

无违规；无 §历史反复 重复。

**VERDICT: 可实施**（3 处小补充已入 plan，无阻塞）

---

## 方案 C 搁置决策（C3，2026-07-02 Phase 5/6 间）

### 冲突事实

- **Option X（Haze 采样 + 外层 `graphicsLayer` AGSL `RenderEffect`）在 Haze 1.6.10 与 2.0.0-alpha03 均冲突**：
  - Haze 1.6.10：`hazeEffect` 内部 `RenderEffect` 与外层 `Modifier.graphicsLayer { renderEffect = AGSL }` 冲突 → 白块/透明/异常
  - Haze 2.0：内部改用 `GraphicsLayer`（`withGraphicsLayer`）采样，但 `hazeEffect` 最终绘制仍被外层 `graphicsLayer renderEffect` 二次处理 → 底栏白过曝 / 横屏 L 形层叠白色 / 顶栏 AGSL 不可见（真机实测 2026-07-02）
- **自实现 `VisualEffect` 注入 AGSL**：需复刻 `BlurVisualEffect` 的 Android Delegate 采样逻辑（`GraphicsLayer` 捕获 source areas + 坐标变换 + `RenderEffect.createRuntimeShaderEffect` + `drawImage`），工程量 2-3 天，Haze 2.0 alpha `@ExperimentalHazeApi` API 变化风险，且官方 `haze-liquidglass` 未发布无法参考发布版实现

### C3 决策（用户选定）

- 方案 C 真液态玻璃**搁置**，待 Haze 官方 `haze-liquidglass` 模块发布到 Maven Central 后**另起 change** 接入（官方模块已实现 refraction + depth blur + specular + Fresnel + chromatic aberration + Canvas fallback，正是产品目标）
- 本期保留：方案 B（Haze 2.0 毛玻璃，1.4.6.22 参数）+ 液态玻璃开关 UI（`LocalLiquidGlassEnabled` + `LiquidGlassSettingsDataStore`，开关状态持久化，副标题标注「当前暂未生效」）
- 移除：自写 `LiquidGlassRenderer` + `res/raw/liquid_glass.agsl` + `LiquidGlassAGSLLayer`
- morphing（多 glass 融合）同样作为后续 change 目标

### 落地状态

- Haze 2.0 迁移完成（6 文件）+ 方案 B 稳定 + 开关 UI 保留 + 配置导入导出 round-trip + 「我的习惯」卡片规范化 + minSdk 31 + 版本 1.4.7.01
- `assembleDebug` + `installDebug` 通过，debug 主应用已启动（设备 31715590）
- 本期不达液态玻璃产品目标（方案 C 搁置），但渲染管线统一 + 开关入口 + DataStore 已就绪，官方模块发布后接入成本降低
