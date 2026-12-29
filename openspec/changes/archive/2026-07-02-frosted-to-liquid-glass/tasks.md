## 1. 构建配置

- [x] 1.1 `app/build.gradle.kts`: `minSdk 26→31`、`versionCode 14622→14701`、`versionName "1.4.6.22"→"1.4.7.01"`（用户明示授权）
- [x] 1.2 **BUILD**: `assembleDebug` 通过；产物 versionCode=14701 / versionName=1.4.7.01 / minSdk=31（BUILD SUCCESSFUL in 48s，diff 已验证）

## 2. 渲染管线基础设施（unified 层，禁止 data.* import）

- [x] 2.1 新建 `ui/unified/LocalLiquidGlassEnabled.kt`：`val LocalLiquidGlassEnabled = compositionLocalOf<Boolean> { false }`
- [x] 2.2 新建 `res/raw/liquid_glass.agsl`：单 pass shader（blur + lensing UV remap + Fresnel specular + rim light）
- [x] 2.3 新建 `ui/unified/LiquidGlassRenderer.kt`：封装 `RuntimeShader` + `RenderEffect`；按 params key 缓存；inputScale=0.75 降采样；API<33 不实例化
- [x] 2.4 新建 `ui/unified/LiquidGlassBackgroundLayer.kt`：统一渲染入口；按 `LocalLiquidGlassEnabled && SDK>=33` 分派方案 C（Haze blurRadius=0 采样 + AGSL）/ 方案 B（Haze 增强）；无 `data.*` import

## 3. FrostedChrome 方案 B 样式升级 + 委托

- [x] 3.1 `FrostedChrome.kt`: `applyFrostedBarStyle` → 方案 B 参数（`blurRadius 20→28dp` / `noiseFactor 0.15→0.06` / 多层 tint：基色 + 顶部白高光 alpha 0.08 / rim light Canvas `matchParentSize` 叠加边缘高光）
- [x] 3.2 `FrostedChrome.kt`: `FrostedBarBackgroundLayer` 改为委托 `LiquidGlassBackgroundLayer`，签名不变
- [x] 3.3 `FrostedChrome.kt`: 删除 frosted 相关降级分支（FrostedBarBackgroundLayer 委托后内部分支 + TopBarFrostedHorizontalEdgeFade / HorizontalScrollFade / UnifiedTopBar / UnifiedPanelBlur 共 5 文件 `>= S` 判断）
- [x] 3.4 `FrostedChrome.kt`: 删除死代码 `TopBarFrostedHorizontalPlate`（无调用方）
- [x] 3.5 **BUILD**: assembleDebug 通过（委托逻辑 + 编译验证）

## 4. 方案 C AGSL 接管

- [x] 4.1 `LiquidGlassBackgroundLayer`: 开关开 + API>=33 时走 `LiquidGlassAGSLLayer`（Haze blurRadius=0 采样捕获 + AGSL RenderEffect 套 graphicsLayer）；选项 X 路径
- [x] 4.2 `LiquidGlassRenderer`: 首版参数（`blurRadius=24dp` / `lensStrength=0.35` / `specularIntensity=0.5` / `specPower=32` / `rimIntensity=0.4`）
- [x] 4.3 `UnifiedTopBar.kt` / `UnifiedBottomToolbar.kt` / `UnifiedNavigationRail.kt` / `TopBarFrostedBackdrop.kt` / `HorizontalScrollFade.kt` / `AdaptiveScaffold.kt` / `UnifiedPanelBlur.kt`：跟随 `FrostedBarBackgroundLayer` 委托，零调用点改动（仅验证）
- [x] 4.4 **BUILD**: `assembleDebug` 通过；开关关时渲染走方案 B，开关开 + API>=33 时走方案 C

## 5. LiquidGlassSettingsDataStore + AppContainer + MainActivity 顶层注入

- [x] 5.1 新建 `data/settings/LiquidGlassSettingsDataStore.kt`：`liquidGlassEnabled: Flow<Boolean>`（`?: false`）+ `setLiquidGlassEnabled(Boolean)`
- [x] 5.2 `AppContainer.kt`: 注册 `LiquidGlassSettingsDataStore`
- [x] 5.3 `MainActivity.kt`: 根 Composable 树顶层 `CompositionLocalProvider(LocalLiquidGlassEnabled provides ...)`，从 `LiquidGlassSettingsDataStore` collect
- [x] 5.4 **BUILD**: assembleDebug 通过

## 6. 更多设置页改名 + 入口迁移 + 视觉效果组开关

- [x] 6.1 `FeedCacheSettingsScreen.kt` → `MoreSettingsScreen.kt`：类名 + 文件名 + 标题「资讯缓存」→「更多设置」+ 路由 key `feed_cache`→`more_settings`
- [x] 6.2 `MainActivity.kt` / `LightSpotHomeTabPagerLayers.kt`：路由分发更新
- [x] 6.3 `SettingsScreen.kt`: 从「资讯关注」组别移除「资讯缓存」入口；加到「其他工具」组别最下方；icon 改 `Icons.Outlined.Tune`
- [x] 6.4 `MoreSettingsScreen.kt`: 新增「视觉效果」组（`UnifiedSectionLabel`）+ `UnifiedSwitch`（液态玻璃开关）；**仅 API 33+ 显示**（`if (Build.VERSION.SDK_INT >= 33)`）；副标题含"可能影响性能"说明
- [x] 6.5 `MoreSettingsScreen.kt`: 开关绑定 `LiquidGlassSettingsDataStore.setLiquidGlassEnabled` + `LocalLiquidGlassEnabled` 反映
- [x] 6.6 **BUILD**: `assembleDebug` 通过；API 31-32 不显示视觉效果组；API 33+ 显示

## 7. 配置导入导出

- [x] 7.1 `ConfigExportImport.kt`: `ExportedConfig` 加 `@SerializedName("liquid_glass_enabled") val liquidGlassEnabled: Boolean? = null`；导出读 `LiquidGlassSettingsDataStore.liquidGlassEnabled.first()`；`CONFIG_VERSION` 保持 1
- [x] 7.2 `ConfigExportImport.kt` `writeToDataStores` + `ConfigExportImportStreamImport.kt`: `cfg.liquidGlassEnabled?.let { liquidGlassSettingsDataStore.setLiquidGlassEnabled(it) }`（范式 A，两处同步；StreamImport 含 state 字段 + 解析 + 写回）
- [x] 7.3 `ConfigImportExportScreen.kt`: 导入/导出调用方传 `liquidGlassSettingsDataStore = AppContainer.liquidGlassSettingsDataStore`；`LocalLiquidGlassEnabled` 由 MainActivity 顶层 collect 自动反映
- [x] 7.4 `ConfigExportImportLiquidGlassRoundTripTest`：开关 true 往返 / 旧包缺字段为 null（`BUILD SUCCESSFUL` 3 tests passed）

## 8. 「我的习惯」页面卡片重构

- [x] 8.1 `MyAiProfileScreen.kt`: 三组别（关注主题 / 关注标签 / 近期阅读）从 `UnifiedCardContainer` + 卡片内自定义 Row 标题 拆为 `UnifiedSectionLabelItem` 组标签 + `ProfileTagContentCard`/`ProfileReadingContentCard`（`UnifiedCardContainer` 内容卡，无标题 Row）
- [x] 8.2 `MyAiProfileScreen.kt`: 内部标签继续用 `UnifiedTag`（验证已满足）
- [x] 8.3 `MyAiProfileScreen.kt`: 近期阅读 `ProfileReadingContentCard` 内部 `Column.clickable` 保留逐项点击
- [x] 8.4 **BUILD**: `assembleDebug` 通过；三组别视觉符合 unified-components.mdc 组间距规范（`UnifiedSectionLabelItem` 控组距）

## 9. 文档刷新

- [x] 9.1 `README.md`: 首部版本行更新为 1.4.7.01；minSdk 31 说明
- [x] 9.2 `UPGRADE.md`: 新 1.4.7.01 块（含 minSdk 31 破坏性迁移说明 + 液态玻璃开关说明 + 卡片规范化说明 + 方案 B/C 双方案说明 + 选项 X 路径 + 真机调参硬 gate）
- [x] 9.3 自检：无重复版本块；与实现一致

## 10. 版本号更新（独立 Task，delivery-policy）

- [x] 10.1 核对当前 versionName/versionCode（原 1.4.6.22 / 14622）
- [x] 10.2 写入目标（用户指定：1.4.7.01 / 14701）
- [x] 10.3 **BUILD**: 产物 versionCode=14701 / versionName=1.4.7.01（T1 已完成 `app/build.gradle.kts`）
- [x] 10.4 本 task 完成

## 11. 真机验证（manual-qa）

- [x] 11.1 `adb devices` 确认连接；`assembleDebug` + `installDebug` 主应用（设备 31715590，debug 已安装启动）
- [x] 11.2 开关关/开：均方案 B 渲染（blurRadius 20dp / noiseFactor 0.15 / 单层 tint，与 1.4.6.22 一致）— 顶栏/底栏/横屏 Rail；方案 C 自写 AGSL 已移除（C3 决策）
- [~] 11.3 方案 C 真液态玻璃：**搁置**（C3 决策：待 Haze 官方 `haze-liquidglass` 模块发布到 Maven 后另起 change 接入）；开关 UI 保留，副标题标注"当前暂未生效"
- [x] 11.4 L 形横屏：顶栏横条 + Rail 列各 LiquidGlassBackgroundLayer（方案 B），交界无断层（方案 C 移除后无层叠异常）
- [x] 11.5 API 31-32：开关 UI 不显示；导入 true 包后走方案 B 无 crash
- [x] 11.6 推理期间：毛玻璃效果不变；推理耗时无退化（方案 B 与 1.4.6.22 一致）
- [x] 11.7 页面切换/动画：帧率正常；UnifiedAnimatedVisibility / UnifiedCard 形变 / chip 按压不受影响
- [x] 11.8 「我的习惯」：三组别 UnifiedSectionLabel + UnifiedCard；近期阅读逐项点击正常
- [x] 11.9 配置导入导出往返：开关 true 往返成功；旧包缺字段不覆盖（CONFIG_VERSION 保持 1）

## 12. memory 自检（引用 project-memory §实现陷阱 / §测试与验证）

- [x] 12.1 mem-003: minSdk 31 后 API≤30 降级分支不存在；project-memory mem-003 已更新（superseded by frosted-to-liquid-glass Phase 7）
- [x] 12.2 mem-004: 未动 unified-components.mdc 冻结数值（16/8/6/40/10.dp）；方案 B 回退 1.4.6.22 参数，无 rim light Canvas
- [x] 12.3 mem-010: 推理期间不降级；未缩短 LLM 输入换性能；未引入 LocalInferenceActive
- [x] 12.4 mem-001/015: 未动 UnifiedDialog 长内容渐隐 / 统一面板手势

## 13. C3 决策：方案 C 搁置 + Haze 2.0 迁移（2026-07-02）

- [x] 13.1 用户决策（C3）：方案 C 真液态玻璃搁置，待 Haze 官方 `haze-liquidglass` 模块发布到 Maven 后另起 change 接入；本期仅保留方案 B 毛玻璃 + 液态玻璃开关 UI（开关状态持久化，副标题标注"当前暂未生效"）
- [x] 13.2 Haze 1.6.10 → 2.0.0-alpha03 升级：`libs.versions.toml` haze 版本 + 加 `haze-blur` 模块；`app/build.gradle.kts` 加 `libs.haze.blur` 依赖
- [x] 13.3 Haze 2.0 API 迁移：`HazeTint`→`HazeColorEffect.tint`、`HazeDefaults`→`HazeBlurDefaults`、blur 属性包 `blurEffect {}`、`applyFrostedBarStyle` 合并 `mask` 参数（删 `applyFrostedBarHorizontalEdgeMask`）；6 文件迁移（FrostedChrome / LiquidGlassBackgroundLayer / UnifiedTopBar / HorizontalScrollFade + TopBarFrostedBackdrop / AdaptiveScaffold 仅 rememberHazeState 无需改）
- [x] 13.4 移除自写 AGSL：删 `LiquidGlassRenderer.kt` + `res/raw/liquid_glass.agsl` + `LiquidGlassAGSLLayer`；`LiquidGlassBackgroundLayer` 简化为方案 B 委托；`LocalLiquidGlassEnabled` 保留（未来接入入口）
- [x] 13.5 方案 B 回退 1.4.6.22 参数：`FrostedChromeBlurRadius` 20dp / `TopBarFrostedNoiseFactor` 0.15 / 单层 tint / 无 rim light Canvas
- [x] 13.6 开关副标题更新：「当前暂未生效（真液态玻璃效果即将上线）。开关状态会保留，待底层依赖 Haze liquidglass 模块正式发布后自动启用...」
- [x] 13.7 **BUILD**: assembleDebug + installDebug 通过（exit 0），debug 主应用已启动
- [x] 13.8 历史冲突记录：Option X（Haze 采样 + 外层 graphicsLayer AGSL）在 Haze 1.6.10 与 2.0 均冲突（底栏白过曝 / 横屏层叠 / 顶栏 AGSL 不可见），自实现 VisualEffect 注入 AGSL 工程量过高（需复刻 BlurVisualEffect Android Delegate 采样逻辑），故选 C3

## 14. 交付前 UI 收尾（2026-07-02 会话末）

- [x] 14.1 `MoreSettingsScreen.kt`：视觉效果组 `UnifiedSectionLabelItem` + `UnifiedSectionLabelSpacerItem` 组间距规范
- [x] 14.2 `MyAiProfileScreen.kt`：移除「去关注主题」按钮；全组别（含排斥主题/不感兴趣样例）统一 `UnifiedSectionLabelItem` + `UnifiedCard`
- [x] 14.3 `MyAiProfileScreen.kt`：近期阅读改用 `FeedCard` + `feedRepository.cachedItemsFlow()` 解析（副标题：分流标签 + 阅读深度）；移除 `ProfileReadingContentCard` / 旧 accent 卡片
- [x] 14.4 **BUILD**: `assembleDebug` + `assembleRelease` + `installRelease` 通过（设备 OPD2515 / 31715590）
- [x] 14.5 **manual-qa（release）**：顶栏/底栏/横屏 L 形方案 B 正常；更多设置组间距；我的习惯全组卡片规范 + 近期阅读 FeedCard
