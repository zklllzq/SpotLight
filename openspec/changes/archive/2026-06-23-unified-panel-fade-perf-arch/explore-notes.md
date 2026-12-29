# explore-notes — unified-panel-fade-perf-arch

**版本**：1.4.6.15 | **项目根**：`/Users/kevincheung/Desktop/Cursor/LightSpot` | **INIT**：lightspot / unified-panel-fade-perf-arch / graphify query-only / explore→analyst / openspec CLI

---

## 一、代码探索（graphify + 定点读码）

### 需求 A：统一面板长内容滚动渐隐

**目标**：凡 `UnifiedPanel` / `GlobalPanelHost` 长内容触顶（`maxHeightFraction=0.75`）且可上下滑时，内容区上下渐隐，参考播客全屏字幕。

**参考（播客 `PodcastFullScreen.kt`）**：`LazyColumn` 外包 `Box`；顶/底各 **16dp** `surface` 渐变条；`pointerInteropFilter { false }`；遮罩相对可滚动内容**常驻**（不随 canScroll 显隐）。

**已有 Unified 能力（`HorizontalScrollFade.kt`）**：
- `VerticalScrollWithFadeEdge`：上层 16dp 遮罩、非 DstIn；**仅当** `scrollState` 可前/后可滚时绘制。
- 仅 `TagSelectionPanelContent` 已使用 + `LocalCardPanelBackground`。

**GlobalPanel 四类内容现状**：

| PanelContent | 滚动 | 渐隐 |
|--------------|------|------|
| TagSelection | `VerticalScrollWithFadeEdge` + `verticalScroll` | ✅ |
| InfoSelection | ≤8：`verticalScroll`；>8：`LazyColumn` | ❌ |
| AiInsightScope | `LazyColumn` | ❌ |
| HiddenTags | `FlowRow` 无显式滚动上限 | ❌ |

**缺口**：
1. 无 `LazyListState` 版渐隐包装（资讯/速览用 `LazyColumn`）。
2. `heightIn(520.dp)` 与壳层 0.75 屏高可能不一致。
3. 壳层 `UnifiedPanel` 不内建滚动/渐隐，由各 Content 分散实现。
4. 播客参考为**常驻**渐变 vs `VerticalScrollWithFadeEdge` **动态**显隐 — 产品需对齐。

**调用链**：`MainActivity` → `LocalGlobalPanelController` → `GlobalPanelHost` → `UnifiedPanelWithDialogHost` → `UnifiedPanel`；`HomeScreen` / `PodcastScreen` / `InferenceTaskListScreen` / `TopicClassificationScreen` 等发起。

### 需求 B：架构梳理（响应 / 动效 / 清晰 / 稳健 / 扩展）

```
MainActivity ─┬─ ui/screens/* + *ViewModel
              ├─ ui/components/Unified*
              └─ ui/adaptive/ChildPaneStackOverlay
AppContainer（god object，大量 DataStore + LLM + Repository）
```

- **响应**：巨型 Screen、`collectAsState`/`produceState` 广泛；面板重复订阅 `cachedItemsFlow`。
- **动效**：`UnifiedListAnimations`、`UnifiedPanel` 380ms；播客字幕独立动效；局部仍非 Unified。
- **扩展**：新 `GlobalPanelType` 改 `GlobalPanelHost` when；AI 走 `LlmTaskRouter` + DataStore 槽位。
- **本 change 边界建议**：渐隐为 UI 基础设施；架构交付 **文档 + 优先级清单 + 1 项可验证小改进**，非全面拆 `AppContainer`。

---

## 二、需求分析报告：v1.4.6.15 面板渐隐 + 架构提升

### 1. 问题定义

- **体验**：非 Tag 类面板长列表边缘硬切，与播客全屏字幕抛光不一致。
- **工程**：体量增长下响应/动效/模块边界需可执行梳理，避免无限重构。
- **紧迫性**：中；属 1.4.6.15 体验与工程质量并行项。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 阅读/播客用户 | 一致浮层体验 | 选资讯/标签列表边缘突兀 |
| AI 功能用户 | 速览面板可读 | 长列表无渐隐 |
| 维护者 | 可预测架构 | AppContainer、巨型 Screen |
| 设计规范 | Unified 单一真相 | 面板滚动未组件化 |

### 3. 约束

- 纵滑 chip 区：**禁止** DstIn、**禁止**为 overflow 改冻结边距（`unified-components.mdc`）。
- Android Compose；QA：installDebug + manual-qa，禁 androidTest。
- 1 需求 = 1 change；版本 bump 须用户授权。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|------|--------|------|------|
| Lazy 渐隐裁切/触摸 | 中 | 高 | 上层遮罩；manual-qa 全 Panel |
| 架构项膨胀 | 高 | 高 | proposal NOT in scope 写死 |
| 渐隐标准不一致 | 中 | 中 | 立项时定动态 vs 常驻 |
| 无性能基线 | 中 | 中 | manual 观测清单 |

### 5. 建议方向（产品策略）

- **A（推荐）**：先全 Panel 渐隐 + 文档化架构与 1 项低风险性能项。
- **B**：先拆 AppContainer，渐隐后置 — 1.4.6.15 可见收益弱。
- **C**：先基准再优化 — 周期长。

### 6. 待确认问题

- ~~渐隐：动态还是播客式常驻 16dp？~~ → **已确认（修订）**：
  - **视觉**：16dp 上下渐变遮罩，机制对齐播客全屏字幕（上层 overlay、`pointerInteropFilter { false }`、非 DstIn）。
  - **显隐**：**未溢出、不可滚动时不显示**；仅内容超出可滚动区域时显示顶/底渐隐（**不接受**短内容常驻淡边）。
  - 与当前 `VerticalScrollWithFadeEdge` **显隐逻辑一致**；差异在 Lazy 列表包装、全 Panel 覆盖、以及统一底色/高度计算。
- ~~`HiddenTags` 是否纳入？~~ → **已确认：纳入**
- ~~架构本 change 交付形态~~ → 见 analyst 方向 A；立项时再定代码边界
- **范围铁律（用户 2026-06-23）**：**仅限统一面板组件体系接入**（`UnifiedPanel` / `GlobalPanelHost` / `*PanelContent`）；其他 Screen/组件若需渐隐 **不在本次 change**

### 7. 用户已确认决定（STOP_1 前）

| 项 | 决定 |
|----|------|
| 渐隐行为 | 播客式 **常驻** 16dp 上下渐变遮罩 |
| HiddenTags | **纳入** |
| 范围 | **仅**统一面板接入；其他组件 **排除** |

---

## 三、graphify

- query：`UnifiedPanel` / `GlobalPanelHost` / `VerticalScrollWithFadeEdge` 社区 17，连 `MainActivity`、`ChildPaneStackOverlay`、各 Screen。
- 播客字幕渐隐：graph 未直连节点（实现仅在 `PodcastFullScreen`）。

**建议**：change `unified-panel-fade-perf-arch`；surface `mobile-native`。
