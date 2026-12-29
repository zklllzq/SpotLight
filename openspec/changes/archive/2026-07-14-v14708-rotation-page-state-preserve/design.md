---
surface: android-native
req-deliver-change: v14708-rotation-page-state-preserve
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

L2/L3/L4 在竖屏 overlay（MainActivity）与横屏右栏（LightSpotHomeTabPagerLayers）两套互斥子树间 remount。`LazyListState` saveable 已共享；丢失的是筛选行 scroll、选中态（Flow 空初值 LaunchedEffect）、presented 门控、animateItem 首帧、背板闪。

**STOP_2 用户决策（约束 design）**：
- **A2**：不允许旋转迟滞 → **不**改 `beginFreeze` 时长（32ms 保持）
- **S4**：横屏 L2 须 slide → PagerLayers 设置子页 `AdaptivePaneAnimatedContent` 由 Replace 改 Push（仅 direction，不改路由表）
- **S5**：PortraitForegroundPageCaptureHost L2 动画修复纳入 1.4.7.08
- **A1/A3/A4/S1/S2**：must-fix-before-propose（见 spec）

## Goals / Non-Goals

**Goals:**
1. 五机制 A–E 层级无关 API；L2 全量 D，四页全量 A–E；L3 推理详情 bootstrap+presented
2. Preserver 委托 RemountMemory + HeavyContentGate，spec+单测锁等价
3. 播客 scroll `podcast:article_pane` 统一 namespace（design 写死）
4. 横屏 L2 Push slide
5. 1.4.7.08 + README/UPGRADE

**Non-Goals:**
- freeze 时长变更（用户 A2）
- movableContentOf / 合并横竖屏树
- 播客全屏
- 进程杀后 Preserver 持久化（S3 accept-risk）
- key(orientation) Haze/Backdrop 策略变更

## Decisions

### D1: RotationPageStatePreserver（A）

```kotlin
object RotationPageStatePreserver {
  data class PageState(
    var selectedFilter: String? = null,
    var selectedFilterTags: Set<String> = emptySet(),
    var presented: Boolean = false,
  )
  fun stateFor(pageKey: String): PageState
}
@Composable fun rememberRotationPageState(pageKey: String): RotationPageStateHandle
```

- `SettingsSubPageRemountMemory` / `ArticleHeavyContentGateMemory` **委托** `stateFor`，不删对外 API
- L3 文章仍走 contentKey；推理 `"inference:$taskId"`
- **A1**：单测 + 对照测试 `rememberArticleHeavyContentReady` 与 Preserver presented 语义一致

### D2: RotationDataBootstrap（B）

```kotlin
@Composable fun <T> collectAsStateWithBootstrap(
  flow: Flow<T>,
  holder: RotationBootstrapHolder<T>,
): State<T>
```

- ReadLater / NotInterested / Topic flows + Inference historyRecords
- MyAiProfile 收编 `MyAiProfileCachedFeedBootstrap`

### D3: shouldResetSelection（C）

`UnifiedListAnimations.kt` 纯函数 + 单测；Topic/ReadLater 删除自写 settled 分支

### D4: 重挂动画抑制（D）

- `presented` 命中 → 该 Screen 子树根 `CompositionLocalProvider(LocalHomeFeedSkipInitialListAnimations provides true)`
- `remember(presentedOnEnter)` 锁定首帧；**禁止** 480ms delay
- **A4**：禁止在 HomeScreen/Feed 层 provides

### D5: scroll hoist（E）

`AdaptivePaneScrollStates.kt`：
- `topicClassificationTopicRow` / `readLaterCategoryRow` → 传入 `UnifiedTopBarFilterTagRow(listState=...)`
- 播客文章：竖屏 `ArticleDetailOverlay` 与横屏 `podcast_child:article_pane` **统一** saveable key `podcast:article_pane`（**A3 写死**）

### D6: 横屏 L2 Push（S4）

`LightSpotHomeTabPagerLayers.kt` 设置 L2 `AdaptivePaneAnimatedContent`：
- `direction = PaneNavDirection.Push`（进入/退出 slide）
- **方向/时长/曲线沿用现有 `PaneNavDirection.Push` 常量**（与竖屏 L2 slide 同向同时长，不新引入动画参数）
- 保留 ai_search_result / inference_tasks 内容键合并逻辑
- 不改 `openSubPage` / BackHandler

### D7: 背板闪（无 freeze 延长）

依赖 Preserver 减少空态重绘 + 现有 orientation 动画路径；**不**改 `OrientationTransition.beginFreeze` delay。若验收仍闪，Phase 5 仅允许架构正修（观察范围/错峰），禁止降 blur（mem-076）。

## 项目记忆合规

见 proposal §项目记忆合规；Phase 5 触禁区须 STOP。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| Preserver 破坏 L3 文章 gate | A1 等价单测 |
| 播客 key 统一影响竖屏 overlay | 只改 saveable namespace，不动 pushToStack |
| D Local 误伤 Feed | A4 子树 provides + 单测 |
| 横屏 Push 与 Replace 混用 | 仅 settings L2 块改 direction |

## Open Questions

- 无（STOP_2 已决策）

## 统一审计报告（Phase 4）

> 分支：v14708-rotation-page-state-preserve | 更新：2026-07-14T00:10+08:00

### 一句话结论
方案扎实可实施；Phase 4 补 2 小项（D6 Push 常量、tasks 6.2 补丁核对）后进 Phase 5。

### 阶段状态
| 轮 | 状态 |
|----|------|
| 0B 体检 | DONE（回归四件套+弹窗宽度全绿） |
| 1 CEO | DONE |
| 2B 设计 | DONE_WITH_CONCERNS → 已补 D6 常量句 |
| 3 工程 | DONE（mem-094 feed warmup 交互 Phase 5 单测锁） |
| 4 根因 | DONE |

### Memory 合规：PASS
mem-004 / mem-042 / mem-056 / mem-076 / mem-083 / mem-086 / mem-088 / mem-094（待 Phase 5）/ mem-099–101（不触碰）

### 明确不做
freeze 时长 / movableContentOf / 合并横竖屏树 / 播客全屏 / 杀进程持久化 / key(orientation) Haze/Backdrop

**VERDICT:** 可实施
