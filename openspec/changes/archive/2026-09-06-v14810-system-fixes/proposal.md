# Proposal — v14810-system-fixes（1.4.8.10 系统性修复与优化）

## Why

1.4.8.09 后真机暴露一批跨子系统问题：AI 画像推理卡片与 LiveUpdate 全程停在「加载模型中」且 icon 错误；统一面板未沉浸适配手势导航小白条、圆角与屏幕曲率不对应；资讯在已有正确缓存下仍联网加载、自动缓存设置不生效；推理详情温度采集失真；LiveUpdate 权限双轨导致开关状态错误；统一菜单多选误收起、滑动误触。另有设置页功能治理（四个未启用功能、横屏开关 release 化）与业务架构/持久层梳理两项架构优化。这些问题分属五段子系统但共享契约缺口（缓存命中契约、LiveUpdate 装配契约、系统圆角读取），须一次系统性治理，避免修一处回归一处。

## What Changes

### BUG 修复

1. **AI 画像阶段链**：修复画像端侧推理全程停「加载模型中」——队列 worker 不得用「准备中」覆写外部协调器生命周期任务的阶段；首轮生成开始前补报「生成中」类阶段；LiveUpdate icon 对画像任务以主 LLM pipeline 为准，禁止回退取 Embedding backend。
2. **统一面板沉浸**：GlobalPanel（M3 ModalBottomSheet 路径）显式处理导航栏 insets，面板正确沉浸/避让手势小白条；Dialog window 与 Activity edge-to-edge 策略对齐。
3. **推理详情温度**：`captureInferenceExecutionRuntimeSnapshot` 统一写入电池温度/限频比/热档（复用 `InferenceThermalGovernor` 口径），任务完成时向执行日志追加 thermal 摘要；debug 日志采集与导出联动该口径。
4. **LiveUpdate 权限**：区分「通知权限」与「实时活动（promoted/流体云）」两轨；权限回调与 ON_RESUME 双刷新；未授权时优先尝试直达 ColorOS 流体云开关页，失败回落说明文案 + 系统通知设置。
5. **资讯缓存命中**：统一三链路（列表展示 / 自动缓存 / RSS 刷新）的缓存键与命中判定——Repository 命中即同步 warm Coil 并禁网展示；导入配置后不再 blanket 清封面缓存态；backfill 先查命中再联网。
6. **自动缓存生效**：「始终 / 仅 WLAN」设置变更与导入完成后立即触发一轮自动缓存；缩短调度链延迟；已全文缓存的文章仍离线预取媒体；缩小 UI 性能门闩对后台 IO 的阻塞范围。
7. **面板/弹窗圆角**：抽取公共「系统屏幕圆角读取」组件（读四角 RoundedCorner、监听配置变化、API<31 回落）；面板顶角跟随系统（直板机四角、折叠屏/平板上两角）；窄面板底角保持直角（用户已决）；弹窗背板四角接入同一组件。
8. **菜单多选收起**：`UnifiedMenuItem` 增加 keepOpen 能力，多选场景点击不收起；点菜单外部或返回键收起。

### 体验优化

1. 不感兴趣向量整理与 AI 画像：RSS 源名不得作为不感兴趣标签进入向量文本与画像 themes；历史数据（NI 向量库、画像 notInterestedThemes）清理；手动输入内容恰好等于 RSS 源名时按「用户手动输入优先」保留（边界规则见 design）。
2. 推理时间轴阶段描述一行放不下时按可用宽度动态分段显示。
3. 推理时间轴扩展阶段调色板，消除 ≥6 段统一灰。
4. 预向量化 LiveUpdate 卡片标题/副标题去重；逐项核查全部 AI 能力 LiveUpdate 文案装配。
5. 不感兴趣确认弹窗：类型选择与手动输入可二选一/二选二/都不选；都不选时以资讯正文走默认整理（用户已决）。
6. 阅读洞察、研究简报、问题盒子、关注对象：全部入口（设置 Tab、设置 L2、竖屏 overlay、主题页胶囊、文章菜单）仅 debug 可见；老数据保留不删。
7. 直板机横屏开关 release 生效（去掉 `DEBUG &&` 二次闸断）；与 HDR 显示开关同组，组标签改「界面显示」。
8. 统一弹窗背板四角跟随系统圆角（公共组件，见 BUG-7）。
9. 统一菜单滚动翻找时，主手势为滚动则抑制松手选中（touch slop / scroll 协商）。

### 架构优化

1. 业务架构梳理：产出架构治理文档（分层、耦合点、跳转/滑动热点清单），并修复已定位的热点（跳转延迟与滑动顿挫按热点清单逐项架构正修，禁止降视觉/动效）；**清偿 Screen 直读 AppContainer 既有违规**（HomeScreen、ArticleScreen 等逐页收口到本页 ViewModel，守卫测试驱动、逐页独立验证的风险规避策略）。
2. 持久层梳理：产出持久层治理文档（存储总表、查询/写入/快照/清理联动），并对齐清理联动缺口；不感兴趣向量库保持独立（删资讯不影响 AI 画像数据），并在清理数据设置页新增独立的「不感兴趣数据」清理卡片；AI 结果目录与系统「清除缓存」的语义边界在治理文档中写明。

### 交付物

- 版本号更新：versionName `1.4.8.10` / versionCode `14810`（调用消息明示）。
- README + UPGRADE 刷新（新 1.4.8.10 版本块，覆盖全部主题）。

## Capabilities

### New Capabilities

- `live-update-notification`: Live Update（promoted/流体云）权限双轨判定、开关状态源、引导跳转与通知文案/icon 装配契约。
- `system-display-corners`: 系统屏幕圆角读取公共组件（四角、配置变化重读、API 回落）及面板/弹窗接入。
- `unified-menu-interaction`: 统一菜单项选择行为（多选 keepOpen、滚动/选择手势协商）。
- `not-interested-vector`: 不感兴趣向量整理的输入来源约束（RSS 源禁入）、用户输入优先与历史数据清理。
- `experimental-feature-visibility`: 未启用功能（阅读洞察/研究简报/问题盒子/关注对象）的 debug-only 可见性门控。

### Modified Capabilities

- `ai-task-orchestration`: AI 画像端侧阶段上报链与 LiveUpdate icon 来源。
- `inference-task-list-ui`: 推理详情温度展示口径、时间轴图例分段与调色板。
- `power-thermal-telemetry`: 温度/限频口径进入推理快照与执行日志。
- `global-panel-coordinator`: 面板导航栏沉浸与圆角策略。
- `feed-cover-coordination`: 封面命中即禁网契约、导入后缓存态保持。
- `image-cache-repository`: Repository→Coil warm 同步与命中判定统一。
- `config-import-export`: 导入后缓存键一致性与自动缓存立即调度。
- `article-content-rendering`: 正文缓存命中门槛与自动缓存媒体预取。
- `pre-vectorization-runtime`: 预向量化 LiveUpdate 文案去重与调度门闩范围。
- `hdr-display`: 设置组「界面显示」与横屏开关 release 化。
- `ai-profile-settings`: 画像 themes 剔除 RSS 源。
- `app-architecture-snapshot`: 架构与持久层治理文档及热点修复范围。
- `settings-viewmodel-boundary`: 清偿 Screen 直读 AppContainer 既有违规（逐页收口本页 ViewModel）。

## Impact

- **代码**：`ui/components/UnifiedPanel.kt`、`ui/unified/UnifiedGlassSurface.kt`、`UnifiedDialog.kt`、`UnifiedMenu.kt`、`UnifiedInteractiveChrome.kt`、`data/llm/*`（AiProfileRunner/Scheduler、LlmTaskRouter、OnDeviceTaskQueue、InferenceBackendLabels、InferenceExecutionRuntimeSnapshot/Report）、`service/InferenceService.kt`、`InferenceLiveUpdateNotification.kt`、`util/LiveUpdatePermissionHelper.kt`、`FeedRepository`/`FeedCacheDataStore`/`FeedCoverLoadCoordinator`/`ImageCacheCoordinator`/`ArticleContentAutoCache`/`ConfigExportImport`、`ui/screens/*`（Home/InferenceTaskList/MoreSettings/Settings/PermissionCheck/Article/TopicClassification）、`MainActivity.kt`。
- **新组件**：系统圆角公共组件（`ui/unified/`）；菜单 keepOpen 参数。
- **文档**：README、UPGRADE、架构治理与持久层治理文档。
- **回归约束**：ANR 禁降视觉/动效（mem-076）；chip 边距冻结（mem-004）；弹窗宽度禁拉满（mem-077）；feed 缓存三连（mem-011/090/154）；旋转回归（mem-105/112）；均须配回归单测。

## 项目记忆合规

本 change 触达的禁区与用户强调及遵守方式：

- **mem-076/087（ANR 禁降视觉）**：架构热点修复只动采样链路/调度/重组隔离，不砍 blur/形变；配 `*RegressionTest`。
- **mem-004（chip 边距铁律）**：菜单误触修复只动手势协商（slop/scroll），不改任何边距/行高。
- **mem-077/001/100/095/148（弹窗体系）**：弹窗背板圆角只换 shape 来源，不动宽度规则、渐隐遮罩与采样链。
- **mem-011/090/154（feed 缓存）**：缓存契约对齐 `CoilCacheCleaner` 与 `FeedCachePrunePolicy`；分组缓存不写入筛选结果。
- **mem-105/112/107（旋转）**：横屏 release 化后回归旋转过渡与共享 LazyListState。
- **mem-034/062/010（LLM/预向量化）**：画像阶段修复不缩输入、不绕过 `NativeInferenceContentionPolicy`；预向量化文案修复不动看门狗。
- **mem-231（Screen 禁直读 AppContainer）**：本 change **清偿既有违规**——HomeScreen/ArticleScreen 等逐页收口到本页 ViewModel（用户本轮明示），守卫测试（`HomeScreenSubscriptionGuardTest`/`SettingsScreenNoAppContainerGuardTest`）驱动，豁免仅三条进程门控不动。
- **mem-083（UPGRADE 全主题覆盖）**：1.4.8.10 条目覆盖本 change 全部大主题。
