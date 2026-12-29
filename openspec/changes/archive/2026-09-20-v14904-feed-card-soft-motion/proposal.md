# Proposal — v14904-feed-card-soft-motion（1.4.9.04 资讯卡列表柔和档）

## Why

资讯卡退场现在只有 100ms 淡出，切普通/AI、进退搜索时留下的卡会闪掉。人要的是：位移继续有回弹，进出更柔和，首页和搜索仍是同一列。现在就要进 1.4.9.04 包，动效落地后再写版本说明。

## What Changes

- **资讯卡列表柔和档（首页同一列）**：入场 450ms 淡入并带短位移；退场 300ms 淡出并缩到 0.94。位移仍走现有 Low + MediumBouncy。高度不改成弹簧。不改其它列表默认 320ms 位移。
- **新卡错开**：只给新出现的编号；45ms 一步，最多 8 张；第 9 张起一起到，这算做成。
- **搜索连续改字**：以最新一批编号为准，打断上一波进出，禁止排队播完再播下一波。
- **冷启动**：列表第一次出来不要入场动画（用户已写死）。回顶 / 甩动 / 遮罩期间仍关掉进出。
- **首页 TAB ↔ 搜索**：继续同一 `LazyColumn`、稳定 `feed_$link`。已向下滚过再进搜索，继续瞬间到位，禁止套 380ms 回顶。
- **AI 全量结果、专题「查看更多」**：补上同一档进出。本版不修专题页回顶顿挫。
- **失败标准**：为了「不卡」去关玻璃、关按压回弹、改标签冻结边距，本版即失败。
- **HomeScreen**：行数封顶 1071，只许再减；规格改动落在现有动效所有者，禁止另做会飞的卡。
- **版本**：`1.4.9.04` / `14904`；有存储变化（首页列表日期筛选落盘）。README / UPGRADE 须写全本会话主题与覆盖安装语义，禁止一句「优化动画」。动效进包后再写 gradle 与说明。

不改：unified 默认位移、卡片高度弹簧、底栏岛、HDR 角标、实况、chip 边距、命令目录（无新可点操作）、已提交的冷启动/分流快照。

## Capabilities

对照 `openspec/knowledge/capabilities/index.md`：现有 `unified-list-scroll` 只管滚动会话与 FastScrolling，不管资讯卡进出时长；`feed-refresh-visibility` 只管刷新可见与收起窗不重播位移。本版对外手感是新能力，并扩展两处列表接线与一则版本声明。

### New Capabilities

- `home-feed-list-motion`：资讯卡列表柔和进出、新卡错开、冷启动第一次无入场、搜索改字打断、首页与搜索同一列且已滚动瞬间到位、禁止降视觉换顺滑。

### Modified Capabilities

- `home-ai-feed-topic-clusters`：专题「查看更多」L2 须接同一档资讯卡进出；回顶顿挫不在本版。
- `ai-search-semantic`：AI 搜索全量结果页须接同一档资讯卡进出。
- `version-aware-data-migration`：14904 显式声明首页列表日期筛选存储变化与覆盖安装语义。

## Impact

- 动效所有者：`HomeFeedListItemAnimations.kt`、`newsFeedAnimateItemModifier`。
- 接线：`HomeScreenHeapsAndFeed` 已有；`AiSearchResultScreen`、`TopicHeapArticlesScreen` 补 `animateItem`。
- 场景机：`HomeSearchListScenePolicy`（瞬间到位）不改成 380ms。
- 冻结：`UnifiedBackToTopScroll` 380ms、`ListItemPlacementAnimationSpec` 320ms、`FileSizeBudget` HomeScreen 1071。
- 版本：`app/build.gradle.kts`、`LightSpotMigrationManifest`、`ToolchainPinGuardTest`、README、UPGRADE。
- 单测：现有 `HomeFeedListItemAnimationsTest` / `HomeFeedListMotionPolicyTest` 改时长与错开；补打断、全量页/专题 L2 接线守卫；禁降视觉四件套须绿。
- 无新依赖、无新持久化、无新 CLI 命令。

## 项目记忆合规

| mem | 本 change 如何遵守 |
|-----|-------------------|
| mem-076 / mem-087 / mem-098 | 加长进出时仍完整方案 C 与按压回弹；禁降视觉四件套单测必须绿 |
| mem-003 / mem-092 / mem-194 / mem-198 / mem-186 / mem-193 / mem-199 / mem-159 / mem-265 | 不另建采源、不加回 Haze、不合并 LayerBackdrop |
| mem-004 / mem-079 / mem-086 | 不改 chip 冻结边距，不把 Tag 改回 Popup |
| mem-011 | 不改 `feedSectionsAndLabels` 筛选缓存 |
| mem-090 / mem-227 | 不拆已提交冷启动/快照，动画期间不整表替换内存列表 |
| mem-083 / mem-258 | UPGRADE/README 写全主题；七阶段完成后再写版本字段 |
| mem-176 | 本版不碰岛/角标/实况，STOP_1 已接受仍可升 1.4.9.04 |
| mem-231 | Screen 不新增 AppContainer 直读；motion 不塞进 HomeViewModelDependencies |
| mem-109 | 不把列表下标写进杀进程恢复 |
| mem-042 | 禁止 restore / 对照 HEAD 还原 |
| mem-249 | 无新可点操作，不改命令目录 |
| mem-257 | 按已有画布落地进出时长与回弹，不重问范围 |
| mem-188 / mem-180 / mem-181 | 每轮 G-MEM；冲突须 Ask；Phase 7 整段 digest |
