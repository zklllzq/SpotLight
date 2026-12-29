# Proposal — v14905-ai-triage-merge-ignore（1.4.9.05 AI分流合并忽略与修复）

## Why

1.4.9.05 要把四件看得见的故障和两件分流操作一次做完：正文 PNG（尤其透明底）底部大矩形、弹窗/面板背后糊不是从 0 渐变且收起时闪到 0、Debug「异常 TIPS」对不上现网异常组、杀掉后再进 AI 列表只见异常组；普通组加「合并」、骤增组加「忽略」。版本号已写明 1.4.9.05 / 14905。现在就要写进包，不能再拖一版。

## What Changes

- **PNG 正文图**：打开时按新规则重画，不清图片缓存。同一链接以后再进也不能再出现底部那几块矩形。禁止给已缓存正文图加淡入淡出，禁止误伤 GIF。
- **弹窗/面板背后糊**：打开须从 0 渐变出现；收起须渐变回 0，禁止渐变到一半突然闪到 0。暗色遮罩现状可接受。跟手、方案 C 玻璃、不准 tint-only、不准 `FLAG_BLUR_BEHIND`、不准改弹窗宽度躲问题。
- **Debug**：设置「更多」里「异常 TIPS」改为「AI 分流分组调试」，按钮和场景对齐现网异常组（骤增、已读、忽略、普通组关注/合并），不再注入旧分流卡 tip。注入不落盘。命令目录同步改名。
- **冷启动 AI 列表**：第一屏就必须有普通组，不能只见异常组再闪成完整列表。杀掉前是哪种列表，回来还是哪种；若是 AI，组必须完整。350ms 内画出第一屏；约 1 秒只挡住「整表一下子换掉」；刷新/分流/预向量化不额外往后推。完整组写入首屏快照。
- **合并**：普通组标签右侧、「关注」左侧加「合并」。点开与点组标题同一套议题目录；卡右「合并到这里」。源组消失，卡片用现有列表位移动效进目标组。以后增量/全量分到源目录仍显示在目标组。目录最底「合并规则」+「取消合并」。禁止并进未分类、禁止异常组当源或目标、禁止并进自己；允许 A→B→C；允许多源并进同一目标。标题可换行，左右边距不改。
- **忽略**：骤增异常组标签右侧、「已读」左侧加「忽略」。组立刻去掉，该抽出话题名以后骤增不再出组。目录在合并规则下方「已忽略的骤增话题」+「取消忽略」。
- **落盘与备份**：合并/忽略写入现有分流店，并进配置导入导出。覆盖安装保留规则。
- **CLI + MVVM**：新按钮完整命令、竖屏链和横屏链。页面只订本页 ViewModel。适配器禁止写 tab / 子页 / 滚动。
- **死代码**：全仓扫没用到的错误实现和未调用枝；扫不完本版不能过关。禁止误删命令目录、测试、反射、Graph 装配。
- **版本**：`1.4.9.05` / `14905`。有存储变化（合并规则、忽略规则、导入导出）。README / UPGRADE 写全本会话主题。

不改：chip 冻结边距、Haze、Router 能力入口、`<queries>`、弹窗默认宽度、HomeScreen / UnifiedPanel 行数只许再减、滚动写进杀进程恢复、为 350ms 关玻璃。

## Capabilities

对照 `openspec/knowledge/capabilities/index.md`：现有 `home-ai-feed-topic-clusters` 有组、异常组、议题目录，没有用户合并/忽略；`liquid-glass-rendering` 有 overlay 采源，没有「糊从 0 收到 0」；`article-content-rendering` 没有透明 PNG 底部矩形；`app-cli-command-catalog` 仍是 `debug.anomaly`；`version-aware-data-migration` / `config-import-export` 尚未登记 14905 规则键。

### New Capabilities

- `inbox-triage-heap-merge-ignore`：用户合并/忽略规则、目录底部分组、双按钮组标签、落盘与导入导出、增量/全量仍按规则显示。
- `debug-ai-heap-scenarios`：Debug「AI 分流分组调试」对齐现网异常组，注入不落盘。

### Modified Capabilities

- `home-ai-feed-topic-clusters`：第一屏完整普通组；杀掉后恢复列表模式且 AI 组完整；组标签双按钮接线。
- `article-content-rendering`：正文 PNG（含透明底、新旧数据、同一链接以后）不再在底部画出大矩形。
- `liquid-glass-rendering`：Panel/Dialog 背后糊从 0 渐变到满、再渐变回 0，禁止中途闪 0。
- `cold-start-brand-shell`：350ms 第一屏；1 秒只挡整表替换；关联任务不额外延后；首屏快照含完整组。
- `app-cli-command-catalog` / `app-cli-product-sync`：合并、忽略、取消、调试改名；竖屏+横屏链。
- `config-import-export`：导出/导入合并规则与已忽略骤增话题。
- `version-aware-data-migration`：14905 声明上述存储变化与覆盖安装语义。
- `ui-component-layering`：`UnifiedSectionLabelItem` 支持右侧两枚动作钮，标题可换行，冻结边距不改。

## Impact

- 糊：`UnifiedOverlayBackdrop.kt`（量化与隐藏清零时序），Panel/Dialog 共用宿主。
- PNG：`NativeArticleImageBlock` / `ArticleBodyImage` / `UnifiedImage` 透明路径；不清 Coil 键，运行时按解码尺寸收盒子。
- 分流：`InboxTriageDataStore` + `InboxTriageHeapCoordinator` + `HomeInboxHeaps` + `ColdStartFirstScreenStore`；规则在展示/落座层，增量仍只 merge pending（mem-255）。
- UI：`UnifiedSectionLabel`、`HomeScreenHeapsAndFeed`、`HeapIndexPanelContent`；目录规则卡走 `UnifiedCard` + `UnifiedCardRow` + `UnifiedCapsuleButton`。
- Debug：`MoreSettingsScreen` / 对应 VM + `DebugInboxAnomalyScenario` 改成现网组场景。
- CLI：`CliProductSurface` / `CliCatalog` / `lsctl` 说明。
- 迁移：`LightSpotV14905Migration`；导入导出登记分流店规则键。
- 预算：`HomeScreen.kt` ≤1071、`UnifiedPanel.kt` ≤1016，只许再减。
- 无新依赖。禁止往 `LlmTaskRouter` 加能力入口。

## 项目记忆合规

| mem | 本 change 如何遵守 |
|-----|-------------------|
| mem-002 | 修 PNG 不给 Cached 正文图加 crossfade；GIF 仍排除 |
| mem-003 / mem-076 / mem-087 / mem-092 | 修糊不得拆 Backdrop、tint-only、拆形变、加回 Haze |
| mem-004 / mem-079 / mem-086 | 双按钮扩 Unified 参数；禁止改 16/8/6/40/10 |
| mem-007 | 稳定窗改为 1 秒，且**只**挡整表替换；350ms 是第一屏；用户已覆盖约 8 秒旧值 |
| mem-011 / mem-214 | 合并/忽略不写进 `feedSectionsAndLabels` 异步缓存；标题表合并不整表替换 |
| mem-015 / mem-051 / mem-064 | 糊与暗色同源进度、draw 阶段更新 GraphicsLayer |
| mem-042 | 禁擅自回滚 / 对照 HEAD |
| mem-066 / mem-077 / mem-095 / mem-148 / mem-100 | 禁窗口模糊、禁拉满弹窗、禁自采、Overlay alpha 须 ModulateAlpha、嵌套走 OverlayCaptureStack |
| mem-083 | UPGRADE/README 写全主题，禁止一句「修复与优化」 |
| mem-090 / mem-227 | 完整组写入首屏快照；禁止二次冷启动才看到普通组；禁止内存列表被旧快照整表盖掉 |
| mem-109 | 滚动仍不写进杀进程恢复；本版硬验收的是列表**模式**与 AI **组内容** |
| mem-231 | Screen 不直读 AppContainer；data 层零 `AppContainer` 标识符 |
| mem-246 / mem-249 / mem-247 / mem-260 | 新可点操作进目录；适配器不写 tab；关面板走宿主；让开顶底栏只裁列表视口 |
| mem-255 | 自动分流仍只 merge pending；用户规则是展示/落座层 |
| mem-188 / mem-180 / mem-181 | 每轮 G-MEM；冲突须 Ask；Phase 7 整段 digest |
