# explore-notes — unified-component-separation

**版本**：目标 `1.4.6.16` / `14616`（当前 `1.4.6.14` / `14614`）| **项目根**：`/Users/kevincheung/Desktop/Cursor/LightSpot` | **INIT**：lightspot / unified-component-separation / graphify query / mobile-native

---

## 一、代码探索（graphify + 定点读码）

### 问题陈述（用户）

统一**视觉交互**组件参杂**业务逻辑** — 不对。应分层：

| 层 | 职责 | 允许 |
|----|------|------|
| **Unified 视觉交互** | 布局、动效、按压、渐隐、主题 token | 业务相关 **参数** 传入/回调传出；**禁止** 直连 DataStore/Repository/领域编排 |
| **Unified 业务逻辑组件** | 跨 Screen 复用的业务 UI 块（FeedCard 级、播客卡、摘要区） | 可依赖 domain/data model；**不**承担 shell/动效基础设施 |
| **其它业务组件** | Screen 专属或单次业务块 | 放 `ui/screens/*Components` 或 feature 包 |

`.cursor/rules/unified-components.mdc` 列 **Unified*** 为视觉基础设施；实际 `ui/components/` **61 个 .kt**，混层严重。

### 组件目录体量（行数 Top）

| 文件 | 行 | 问题级 |
|------|-----|--------|
| `UnifiedPanel.kt` | 1421 | **P0** — 壳 + GlobalPanelHost + 4 类 PanelContent + DataStore 订阅 |
| `SummaryCard.kt` | 1080 | P1 — 领域 FeedItem + AI 文案（规则例外「独立视觉卡片」需重定边界） |
| `UnifiedTag.kt` | 709 | P2 — 含 `InferenceTaskStatusAndBackendTags` 等领域 tag |
| `UnifiedPodcastCard.kt` | 530 | P1 — PodcastEntry/Status/Type + 格式化 |
| `UnifiedSummarySection.kt` | 434 | P1 — LLM subtitle / AiCapability / CloudPipelineLabel |
| `UnifiedImage.kt` | 422 | P2 — 加载成功后写 `imageCacheDataStore` |
| `AiUserProfileChangeDialog.kt` | 381 | P1 — insight diff 领域 |
| `UnifiedWebVideoPlayer.kt` | 382 | P2 — 播放逻辑（偏 infra） |

**相对纯净（抽样）**：`UnifiedButton`/`UnifiedDialog`/`UnifiedCard`/`UnifiedTopBar`/`UnifiedMenu`/`HorizontalScrollFade`/`InteractiveChipOverflow` — 以 Modifier/动效/主题为主。

### P0：`UnifiedPanel.kt` 业务耦合（graphify 确认）

```
MainActivity → GlobalPanelHost → UnifiedPanelWithDialogHost → UnifiedPanel
                                    ├─ TagSelectionPanelContent（偏 UI + 本地 state）
                                    ├─ InfoSelectionPanelContent → AppContainer.feedRepository / articleInsight / notInterested
                                    ├─ AiInsightScopePanelContent → 同上 + FeedCard
                                    ├─ HiddenTagsPanelContent → topicClassificationDataStore + dismiss 副作用
                                    └─ rememberCachedFeedItems() → FeedRepository + ArticleInsightRepository.sort
```

- **3+ DataStore Flow** 在组件内 `collectAsState`/`produceState`
- **Feed 过滤/排序** 在 remember 层，非 Screen/ViewModel
- **GlobalPanelHost** when 分发 — 新 Panel 类型持续堆进同一文件

### 其它 `data.*` import（ui/components）

| 文件 | 耦合 |
|------|------|
| `NotInterestedConfirmDialog` | `NotInterestedReasonType` |
| `TrackCrossfadeDurationSettingCard` | `PodcastSettingsDataStore` 常量 |
| `PodcastAutoContinueStopLogic` | `PlaybackState` 纯逻辑 |
| `AnomalyStrip` | `AnomalyAlert`（注释：被动渲染，可接受 model 参数） |
| `PodcastPlaybackProgressLabels` | `PlaybackState` |

### 架构 ASCII（现状）

```
ui/screens/*Screen + *ViewModel  ──调用──►  ui/components/Unified*（视觉+业务混）
                                              │
AppContainer（god object）◄──直连 collect───┘
data/* Repository / DataStore
```

**目标**：

```
Screen/ViewModel ──state+回调──► UnifiedVisual*（纯参数）
              └──► BusinessUi*（FeedCard/Summary/PanelContent 等，可收 model）
              └──► FeatureComponents（Screen 级）
AppContainer 仅 ViewModel/UseCase 触达
```

### graphify 要点

- `graphify explain Unified` → `UnifiedHorizontalChipScrollRow` 调用链偏 Screen，相对干净
- `graphify query GlobalPanelHost FeedRepository` → `InfoSelectionPanelContent`/`HiddenTagsPanelContent` 与 `FeedRepository`/`FeedCard`/`rememberDisplayCopyState` 同子图
- `graphify path UnifiedPanel AppContainer` → 经 panel content / feed cache 间接耦合

### 规范对齐

- `unified-components.mdc` / `code-standards.mdc`：Unified 必用、chip 边距铁律 — **重构时禁止** 为 overflow 改冻结 dp
- `SummaryCard` 列为 Material Card **例外** — 本次需写入新 taxonomy，避免与「Unified 视觉」混名

---

## 二、需求分析报告：统一组件架构分层

### 1. 问题定义

- **核心**：`ui/components/` 命名空间下 **视觉基础设施** 与 **业务 UI** 未分离，导致测试难、复用边界模糊、Unified 规则难执行。
- **来源**：历史快速迭代 — Panel/Feed/AI/播客能力堆进 `UnifiedPanel.kt` 等。
- **紧迫性**：中高 — 非阻塞发版，但阻碍后续 feature 与架构演进；用户明确要求 **全盘梳理**。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 功能开发 | 加 Panel/卡片不碰 DataStore 规则 | 不知改 UnifiedPanel 还是 Screen |
| 维护者 | 可预测分层 + 文档 | 1421 行单文件、AppContainer 直连 UI |
| 设计/规范 | Unified = 单一视觉真相 | 业务 tag/摘要逻辑散落 Unified* |
| 用户 | 无感知（若 refactor 正确） | 回归风险在 Panel/Feed/画像 |

### 3. 约束

- **1 需求 = 1 change**；TDD；Mobile QA = installDebug + manual-qa
- **版本 bump 已授权**：`1.4.6.16` / `14616`（规则：`1.4.6.14`→`14614`，去点拼接）
- **文档必刷**：`/Users/kevincheung/Desktop/Cursor/LightSpot/README.md`、`UPGRADE.md`（新版本块）
- **chip/边距铁律**：迁移时 **只搬代码**，不改 16/8/6/40/10dp
- **禁止** 一轮拆光 AppContainer — 分 phase task

### 4. 风险

| 风险 | 可能 | 影响 | 应对 |
|------|------|------|------|
| 大 bang 重构 | 高 | 高 | proposal 分 Phase：taxonomy+lint → P0 迁移 → P1 |
| Panel 行为回归 | 中 | 高 | TDD + manual-qa 全 Panel 类型 |
| SummaryCard 例外冲突 | 中 | 中 | design 明确「BusinessUiCard」命名空间 |
| 命名 churn | 中 | 低 | 优先搬文件/拆 composable，少 rename public API |

### 5. 建议方向（产品/工程策略）

1. **Taxonomy First（推荐）** — 写 `app-architecture` spec + 目录约定（`ui/unified/` visual vs `ui/business/`）；ARCHITECTURE.md 表；再按优先级迁移。**优**：低风险可验收；**劣**：首版用户无感知。
2. **P0 Surgical** — 仅拆 `UnifiedPanel`（壳留 components，PanelContent→`ui/panels/` + ViewModel 喂数据）。**优**：最大耦合点；**劣**：taxonomy 滞后易再混。
3. **Doc-only** — 只更新 rules + 清单。**优**：零回归；**劣**：不满足用户「优化架构」。

**推荐组合**：方向 1 + 方向 2 的 P0 作为 Phase5 首批 task。

### 6. 待确认问题（STOP_1 Ask 已闭合）

| # | 决策 | option id |
|---|------|-----------|
| Q1 业务 UI 命名 | **BusinessUi*** 命名空间；`SummaryCard` 迁入业务层，取消「视觉例外」 | `naming-business-ui` |
| Q2 Panel 数据 | **各 Screen ViewModel 喂数**；PanelContent 只收 State+回调 | `panel-screen-vm` |
| Q3 UnifiedImage 缓存 | **上移到 Repository/UseCase**；UnifiedImage 只渲染+回调 | `image-cache-up-repo` |
| Q4 本轮 scope | **61 文件全盘迁移**（高风险大 diff） | `scope-full-61` |

---

## 三、版本与文档（state 同步）

| 字段 | 当前 | 目标 | 依据 |
|------|------|------|------|
| versionName | `1.4.6.14` | `1.4.6.16` | 用户指定 |
| versionCode | `14614` | `14616` | `UPGRADE.md` 惯例 |
| 待改 | `app/build.gradle.kts` L155-156 | | |
| README | `/Users/kevincheung/Desktop/Cursor/LightSpot/README.md` | 架构分层说明 + 版本 | doc_refresh |
| UPGRADE | `/Users/kevincheung/Desktop/Cursor/LightSpot/UPGRADE.md` | **新块** `1.4.6.16` | strategy: new-version-section |

**surface**：`mobile-native`

**建议 change 名**：`unified-component-separation`（已创建 OpenSpec change）
