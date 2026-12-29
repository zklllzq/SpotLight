---
surface: mobile-native
req-deliver-change: unified-component-separation
version-bump-authorized: true
target-version-name: 1.4.6.16
target-version-code: 14616
---

## Context

- 现状：`ui/components/` 61 个 `.kt`；`UnifiedPanel.kt` 含壳 + `GlobalPanelHost` + 4 类 PanelContent + `AppContainer` Flow 订阅
- 决策来源：STOP_1 Q1–Q4、STOP_2 C1–C8（见 `critic-report.md`）
- 约束：`unified-components.mdc` chip 边距铁律；Material 禁用映射不变

## Goals / Non-Goals

**Goals:**

- 视觉 / 业务 / Screen 三层可机械判定（C3：`data.*` import 规则 + design 表）
- GlobalPanel 数据经 `PanelCoordinator`（C1），PanelContent 无 DataStore
- `ImageCacheRepository` 与现 DataStore 行为 + 配置导出 parity（C4）
- 61 文件迁移完毕，删除空 `ui/components/`（C8）
- 双 `.mdc` 与 README/UPGRADE 同步（C5）

**Non-Goals:**

- AppContainer 全面拆分
- 用户可见功能变更或缓存策略变更（B 方案已拒）
- androidTest

## Decisions

### D1 目录与 package

- `com.xmankevin.lightspot.ui.unified.*` ← 原纯视觉 Unified*
- `com.xmankevin.lightspot.ui.business.*` ← 原含 business/domain 的组件
- **无** `ui/components` re-export（C2）
- `UnifiedPanel` **壳**（blur、动画、header bar、maxHeightFraction）留 unified；**PanelContent** 实现迁 business/panel/

### D2 GlobalPanel 数据流（C1，细化 Q2）

```
Screen --openPanel(type, args)--> PanelCoordinator (Activity scope)
PanelCoordinator --collect--> FeedRepo / TopicDs / InsightDs ...
PanelCoordinator --state--> GlobalPanelHost --> BusinessUi*PanelContent(state, callbacks)
Screen VM：仅 emit 打开/确认/取消；不持有 Panel 内列表订阅
```

- `PanelCoordinator`：`ViewModel` 或 `AndroidViewModel` 挂 `MainActivity`；`GlobalPanelController` 调 coordinator
- TagSelection 本地 selected state 可在 PanelContent 内（无 DataStore），或 coordinator 暴露 — 优先 content 内 remember

### D3 ImageCacheRepository（C4）

- 接口：`get(url)`, `put(url, base64)`, `flow` 等与现 `ImageCacheDataStore` 对齐
- 实现：包装现有 DataStore（parity，非 Coil-only）
- `UnifiedImage`：加载成功 → `onCacheReady(url, bytes)` 回调；**默认**由调用方（VM/Coordinator/Repository helper）调 repo
- 配置导入导出：经 Repository，行为不变

### D4 归类规则（C3 strict + 表）

**规则**：文件顶层的 `import com.xmankevin.lightspot.data.` → business；否则 unified。

**须拆文件（规则冲突）**：

| 文件 | 处理 |
|------|------|
| `UnifiedTag.kt` | unified：`UnifiedTag` 本体；business：`InferenceTaskStatusAndBackendTags.kt` |
| `UnifiedPanel.kt` | unified：壳 + `UnifiedPanelHeaderBar` + scroll helpers；business：`panel/*PanelContent.kt` + `GlobalPanelHost` |
| `UnifiedImage.kt` | unified：Composable；business 侧 repo；去掉 composable 内 IO |

### D5 61 文件归类总表

**ui/unified/**（38）

AdaptiveScaffold, ExpandableContentMotion, HorizontalScrollFade, VerticalScrollFadeLogic, IconScaffolding, InteractiveChipOverflow, OverlayCompositionFreeze, ScrollQualityState, UnifiedAdaptiveTabBar, UnifiedAnimatedImage, UnifiedBackHandler, UnifiedBottomToolbar, UnifiedButton, UnifiedCard, UnifiedCardGradientSelectionBorder, UnifiedCheckbox, UnifiedDialog, UnifiedEmptyState, UnifiedFilterDropdownBar, UnifiedFlowTagRow, UnifiedListAnimations, UnifiedMenu, UnifiedMenuSettingRow, UnifiedNavigationRail, UnifiedOptionValue, UnifiedPager, UnifiedPagerIndicator, UnifiedPanelBlur, UnifiedPanel（壳+helpers）, UnifiedSharedTransition, UnifiedShellPanelOverlay, UnifiedSlider, UnifiedSwitch, UnifiedTag（核心）, UnifiedTextField, UnifiedTip, UnifiedTopBar, UnifiedTopBarFilterTagRow, DisplayText, DisplayToast, FollowTagSelectChipGrid, TopicTagChipWithMenuGrid, LazyColumnWithFadeEdge（若在 HorizontalScrollFade）

**ui/business/**（23）

AiUserProfileChangeDialog, AnomalyStrip, ChartView, ChatBubble, MediaBlock, NotInterestedConfirmDialog, PodcastAutoContinueStopLogic, PodcastIcons, PodcastPlaybackProgressLabels, StreamingText, SummaryCard, TrackCrossfadeDurationSettingCard, UnifiedInsightComponents, UnifiedPodcastCard, UnifiedSummarySection, UnifiedWebVideoPlayer, VideoPlayerView, UnifiedImage（回调层薄封装若需）, panel/InfoSelectionPanelContent, panel/AiInsightScopePanelContent, panel/HiddenTagsPanelContent, panel/TagSelectionPanelContent, panel/GlobalPanelHost, InferenceTaskStatusAndBackendTags

（测试文件随源文件 package 迁移至对应 test 目录）

### D6 Q2 ↔ C1 分工

| 场景 | 数据来源 |
|------|----------|
| GlobalPanel 四类 | PanelCoordinator |
| SummaryCard / Feed 列表 Screen | 各 Screen ViewModel |
| UnifiedPodcastCard on 播客 Screen | Podcast ViewModel |
| Settings 卡片 TrackCrossfade | Settings ViewModel 传常量/State |

## Risks / Trade-offs

| 风险 | Mitigation |
|------|------------|
| 61 文件大 diff 回归 | 全矩阵 manual-qa；分批 BUILD；task 分 batch |
| import 遗漏编译通过但运行时错 | `./gradlew :app:compileDebugKotlin` 每 batch；grep 旧 package 为 0 |
| Coordinator 生命周期 | Activity `viewModels()` 单例；Panel dismiss 清 state |
| 单次 commit 难 bisect | task 注释 batch；design 保留 batch 顺序 |
| UnifiedTag 拆文件 churn | 先 business 新文件再删 unified 内函数 |

## Migration Plan

1. 建 `ui/unified`、`ui/business`、`PanelCoordinator`、`ImageCacheRepository` + 测试
2. Batch U1：纯 unified 文件搬迁（无逻辑变）
3. Batch U2：UnifiedPanel 壳 vs panel content 拆分 + Coordinator 接线
4. Batch B1：SummaryCard、Podcast、SummarySection、Dialogs
5. Batch B2：Image repo + UnifiedImage 回调
6. 全仓 import 扫尾；删 `ui/components`
7. mdc + README + UPGRADE + version
8. manual-qa 全矩阵

## Open Questions

（已闭合 — 见 critic C1–C8）

---

## 统一审计报告

> 分支：main | 更新：2026-06-23

### 一句话结论

Plan 与用户 C1–C8 / Q1–Q4 决策一致，可进入 TDD；**DONE_WITH_CONCERNS** — 61 文件单版本 + 单次 commit 回归与 bisect 风险高，须严格按 task BUILD 门禁与全矩阵 manual-qa。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 问题与方案已清晰 |
| 0B health | SKIP | 存量代码库 |
| 1 CEO | DONE | 价值：维护边界；风险：无用户可见收益 |
| 2B plan-design-review | DONE | mobile-native；三层 taxonomy 满足 Unified 规范 |
| 3 eng-review | DONE | Coordinator + Repository 可测；import 扫尾需 grep 门禁 |
| 4 investigate | SKIP | greenfield 架构非 bug |

### 你已确认的决定

- BusinessUi / ui/unified + ui/business / 无 re-export
- PanelCoordinator + Screen emit intents（Q2 细化）
- ImageCacheRepository parity
- strict data.* 归类；61 文件；全矩阵 QA；单次 commit

### 待你决定

（无 — 已全部 Ask 闭合）

### 专业修改摘要

- tasks.md 已含 8 组 + 版本/README/UPGRADE 独立 Task
- design 61 文件表与磁盘 `wc -l` = 61 一致
- proposal Mitigation 对齐 C8

### 明确不做（NOT in scope）

- AppContainer 全拆、chip 边距、androidTest、Coil-only 缓存

**VERDICT:** DONE_WITH_CONCERNS — 可 `prep-apply`；concerns = 大范围 refactor + commits-single-end

