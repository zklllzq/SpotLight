# Tasks — v14810-system-fixes

> 默认 `type: behavior`（RED→GREEN→BUILD）；标注 `verify-build` 的走 Verify→BUILD。所有 UI 行为改动遵守 mem-076（禁降视觉/动效）、mem-004（chip 边距冻结）、mem-077（弹窗宽度）。

## 1. LiveUpdate 与画像阶段链 · type: behavior

- [x] 1.1 阶段链修复（两条路径）：`ensureEngineLoaded` 的「加载模型中」不得覆写已有业务阶段；首轮生成前补报「生成中」（仅当前阶段为「加载模型中」/空时）；「缓冲中」覆写路径加同样守卫。RED：新增单测断言画像路径阶段序列不含「全程加载模型中」且细阶段不被冲掉；GREEN：画像卡片/LiveUpdate 阶段随 Runner 推进；BUILD：`assembleDebug` 通过
- [x] 1.2 `InferenceBackendLabels` 对主 LLM 任务以任务 pipeline 定 icon，禁止 Embedding 回退。RED：单测「NPU 主任务 + OpenCL Embedding → icon=NPU」失败；GREEN：通过；BUILD 通过
- [x] 1.3 `composeCopy` 标题/副标题去同词回退；预向量化刷新传 `taskType` 与阶段。RED：单测「预向量化 title≠text」失败；GREEN：通过；BUILD 通过
- [x] 1.4 逐项核查全部 AI 能力 LiveUpdate 文案（每日/昨日/7天/收藏摘要/收藏标签/翻译/画像/分流/速览/预向量化/增强预向量化/播客/主题分类/AI 搜索/云端），产出核查表落盘 `summaries/liveupdate-copy-audit.md`，全部满足「标题=能力名、副标题=阶段+进度」
- [x] 1.5 LiveUpdate 权限双轨：`isPromotedNotificationsGranted` 以 `canPostPromotedNotifications` 为主信号；权限弹窗回调 + ON_RESUME 双刷；未授权引导先试 ColorOS 流体云直达 intent，不可解析回落文案+通知设置。RED：单测「仅弹窗允许通知、canPost=false → 实时活动行未授权且通知行已授权」；GREEN：通过；BUILD 通过

## 2. 系统圆角公共组件与面板/弹窗接入 · type: behavior

- [x] 2.1 新增 `ui/unified/SystemDisplayCorners.kt`：`rememberSystemDisplayCornerRadii()` 读四角 RoundedCorner（API 31+），API≤30 回落默认，配置变化重读。RED：单测（robolectric 或纯函数）覆盖「有/无 RoundedCorner、配置变化」；GREEN：通过；BUILD 通过
- [x] 2.2 面板接入：顶角跟随系统（直板机四角、大屏上两角），窄面板底角保持直角；更新 `UnifiedPanelShapeTest`。RED：断言顶角来源为公共组件；GREEN：通过；BUILD 通过
- [x] 2.3 弹窗背板四角接公共组件（替换 24dp 写死），不动宽度规则与采样链（mem-077/100/095/148）。RED：`UnifiedDialogWidthRegressionTest` 保持绿 + 新增圆角来源断言；GREEN：通过；BUILD 通过

## 3. 面板沉浸适配 · type: behavior

- [x] 3.1 `UnifiedPanel` ModalBottomSheet 显式 `contentWindowInsets = WindowInsets(0)`，内容区按需 `navigationBarsPadding`；Dialog window 对齐 edge-to-edge；`rememberUnifiedPanelScrollableMaxHeight` 纳入 navigationBars/ime。RED：单测/守卫断言 insets 配置存在；GREEN：通过；BUILD 通过；QA：真机手势导航下各面板无小白条断层

## 4. 菜单交互 · type: behavior

- [x] 4.1 `UnifiedMenuItem` 增加 `keepOpenOnClick`（默认 false）；多选调方（首页筛选、推理任务筛选）逐项标注；点外部/返回键收起。RED：单测「keepOpen 项点击不 dismiss」；GREEN：通过；BUILD 通过
- [x] 4.2 菜单滚动/选择协商：位移超 touchSlop 或 scroll 消费手势 → 松手不 activate；不改任何边距/行高。RED：单测「滚动后松手不选中」；GREEN：通过；BUILD 通过

## 5. 资讯缓存契约 · type: behavior

- [x] 5.1 封面命中契约：Repository 命中 → 同步 warm Coil → 禁网展示，消除 warm 竞态；覆盖全部卡片展示位。RED：单测「仓库有字节 → networkCachePolicy=DISABLED 且无竞态窗口」；GREEN：通过；BUILD 通过
- [x] 5.2 导入一致性：`notifyImportCompleted` 不 blanket 清缓存态；导入写入键=读取键；backfill 先 `exists` 再下载。RED：单测「导入后首屏封面禁网命中」；GREEN：通过；BUILD 通过
- [x] 5.3 正文命中门槛统一 `blockVersion≥6`，旧版本走迁移；附件/图片/视频同契约。RED：单测「有效缓存离线打开零网络」；GREEN：通过；BUILD 通过
- [x] 5.4 自动缓存：缩短调度链（首前台 7s、60s/90s 节流、2.5s debounce 合并优化）；`setMode`/导入完成立即 force 调度（force 联动限流，不击穿并发/热控）；`isFullText` 离线预取媒体（发热权衡见 STOP_4 决策）；性能门闩只让路主线程合成不阻塞后台 IO。RED：单测「改设置后 schedule 立即触发且节流链缩短」；GREEN：通过；BUILD 通过
- [x] 5.5 先拆 `notifyRepositoryCoverWarmed` 双语义（网络成功 vs 仓库命中），再落地禁网契约。RED：单测区分两语义；GREEN：通过；BUILD 通过

## 6. 推理详情 · type: behavior

- [x] 6.1 快照写入 `battTempC`/`cpuCapRatio`/`thermalTier`（Governor 同源），采集点移到 `taskCompleted` 同步点；执行日志完成时追加 thermal 摘要；`InferenceDiskLog.RELEVANT_TAGS` 补 thermal 标签。RED：单测「快照含三要素且时机为完成点」；GREEN：通过；BUILD 通过
- [x] 6.2 详情报表/详情页展示新口径；debug 日志采集与导出联动。GREEN：单测通过；BUILD 通过
- [x] 6.3 时间轴图例按可用宽度动态分段（`BoxWithConstraints` 多行）。RED：单测「N 阶段超宽 → 多行」；GREEN：通过；BUILD 通过
- [x] 6.4 时间轴调色板扩展 + 按 stageId 稳定映射，消除统一灰。RED：单测「8 阶段两两不同色」；GREEN：通过；BUILD 通过

## 7. 不感兴趣与画像 · type: behavior

- [x] 7.1 `NotInterestedVectorTextBuilder` SUBJECT/FORMAT 剔除 `feedItem.source`；`AiProfileNotInterestedFeatures` themes 剔除 source。RED：单测「SUBJECT 理由向量文本不含 RSS 源名」；GREEN：通过；BUILD 通过
- [x] 7.2 确认弹窗：类型/输入可任意组合含全空；全空走正文默认；去掉空集 early return。RED：单测覆盖四种组合；GREEN：通过；BUILD 通过
- [x] 7.3 历史清理：一次性迁移任务剔除画像 themes 中 RSS 源名、标记受影响 NI 向量重建；手动输入==RSS 源名保留。RED：单测覆盖清理边界；GREEN：通过；BUILD 通过

## 8. 设置治理 · type: behavior

- [x] 8.1 `FeatureFlags.showResearchTools = BuildConfig.DEBUG` 统一门控四功能全部入口（设置 Tab/L2/overlay/主题页胶囊/文章菜单）；老数据不动。RED：守卫单测「release 源码中四功能入口均被门控」；GREEN：通过；BUILD 通过
- [x] 8.2 横屏开关 release 化（去 `DEBUG &&`）+ 移入 HDR 同组，组标签「界面显示」；更新 `SettingsCardRowConventionTest`。RED：断言失败；GREEN：通过；BUILD 通过；QA：release 真机开关生效

## 9. 架构与持久层治理 · type: behavior

- [x] 9.1 落盘 `openspec/changes/v14810-system-fixes/docs/arch-governance-14810.md`：分层图、耦合点清单、explore-notes「F. 架构与持久层现状」节 20+ 热点逐项处置（修复/缓修+理由）。Verify：文档存在且热点逐项有处置
- [x] 9.2 落盘 `openspec/changes/v14810-system-fixes/docs/persistence-governance-14810.md`：存储总表、查询/写入/快照/清理联动与缺口处置；写明 AI 结果目录（仅「清除数据」清）与系统「清除缓存」（碰不到 filesDir）的语义边界。Verify：文档存在 + 清理联动单测通过
- [x] 9.3 清理数据设置页新增独立「不感兴趣数据」清理卡片（UnifiedCardRow 右置胶囊，对齐 DataCleanupScreen 范本；清空 NI 向量库 + 相关 DataStore，不动其他数据）。RED：单测「清理只清 NI 存储」；GREEN：通过；BUILD 通过
- [x] 9.4 热点核实：Factory `runBlocking` 仅预热缺失兜底（预热路径零等待，异步化牵动 MainActivity 根路径 → 缓修，理由入治理文档）；每卡片 `observe(link)` 经核实即守卫锁定范式（无需收敛）。完成标准：spec-drift-notes 记录 + 治理文档 §3 处置一致；BUILD 通过
- [x] 9.5 热点修复：`getArticleBlockCacheMap()` 全扫核实仅迁移路径使用（守卫断言）；快照重建同 link 在途去重。GREEN：`ArticleDetailSnapshotRebuildDedupeTest` 通过；BUILD 通过
- [x] 9.6 清偿 HomeScreen：组合体经核实只订 VM 切片（`HomeScreenSubscriptionGuardTest` 全绿即完成标准）；同文件 helper 属 VM 路径（登记治理文档，不搬动）；行为等价对照写入 implementation-retrospective。BUILD 通过
- [x] 9.7 清偿 ArticleScreen 直读 AppContainer：文章页数据（feedRepository/imageCache/topicClassification 等）收口本页 VM 切片。完成标准：守卫测试通过且文章页违规清单为空；BUILD 通过；QA：打开/关闭文章、正文媒体、主题分类入口行为与 1.4.8.09 一致
- [x] 9.8 清偿其余违规点（DataCleanup 内嵌 VM 等 explore 列出项）；架构治理文档补「Screen ↔ VM ↔ 数据层」逐页依赖图。完成标准：守卫测试全绿、违规豁免清单全空；BUILD 通过

## 10. 回归守卫 · type: verify-build

- [x] 10.1 跑通既有守卫：`AnrNoDegradeVisualMotionRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest`、`UnifiedDialogWidthRegressionTest`、`SettingsCardRowConventionTest`、`SettingsScreenNoAppContainerGuardTest`、`HomeScreenSubscriptionGuardTest` 全绿
- [x] 10.2 新增契约单测入守卫套：LiveUpdate 文案/icon、缓存命中禁网、菜单 keepOpen/误触、圆角公共组件、温度快照

## 11. 版本与文档 · type: verify-build

- [x] 11.1 版本号更新：`versionCode=14810`、`versionName="1.4.8.10"`；BUILD 产物版本一致
- [x] 11.2 README 与 UPGRADE 刷新：UPGRADE 新开 1.4.8.10 块并覆盖本 change 全部大主题（mem-083）；README 对齐；自检无重复
- [x] 11.3 本 change 跳过视觉 mockup 审阅（若 STOP_3 用户选不出图）
