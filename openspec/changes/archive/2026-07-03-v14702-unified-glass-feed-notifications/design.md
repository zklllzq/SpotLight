---
surface: android-native
req-deliver-change: v14702-unified-glass-feed-notifications
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

LightSpot 1.4.7.01 引入 `LiquidGlassBackgroundLayer` + Haze 2.0 方案 B，但 `LocalLiquidGlassEnabled` 未驱动任何渲染；`UnifiedTopBar` 仍内联 duplicate Haze 逻辑；横屏使用 `FrostedLShapeChrome` L 形底板。用户要求 1.4.7.02 扩展 glass 至更多 unified 组件、顶栏 scroll 联动背板、移除 L 形回归独立顶栏/侧边栏，并修复资讯回顶/Feed/通知/云端档位等体验问题。

**STOP 决策摘要**：
- 开关：1.4.7.02 开/关均方案 B；未来开=C 关=B
- L 形：本版移除，独立顶栏 + Rail，haze 采样不变
- AI 画像：移除 trigger 默认，统一 follow per-cap 档位
- 顶栏渐隐：与背板 sync
- 回顶真顶：index=0 && offset=0
- Feed 动效：320ms newEnter / 520ms groupMove
- visual-preview：**跳过**（STOP_2 accept-risk）

## Goals / Non-Goals

**Goals:**
- 接线 `LocalLiquidGlassEnabled` 渲染分派（当前分支均 B，预留 C）
- 扩展 glass 至指定 unified 组件（页面 chrome 上下文）
- 顶栏背板 scroll 显隐 + 渐隐同步；移除 L 形
- 修复文章回顶、Feed 刷新/筛选、推理通知、云端档位

**Non-Goals:**
- 方案 C / AGSL / `haze-liquidglass`（mem-040）
- Dialog/Panel 内 unified 组件 glass（无 hazeSource）
- 改 chip 边距/行高（mem-004）
- bump CONFIG_VERSION
- visual-preview mockup 链

## Decisions

### D1 — 液态玻璃开关分派

**决策**：`LiquidGlassDispatch` 读 `LocalLiquidGlassEnabled`：
- **1.4.7.02**：无论 true/false → `SolutionB`（相同 Haze 参数）
- **Future**：true → `SolutionC`；false → `SolutionB`

**理由**：用户明确要求 1.4.7.01/02 开/关视觉相同，但须接线以便 C 接入后全局生效。

**QA**：单元测试断言分派路径被调用；设置页文案说明「当前均为增强毛玻璃效果」。

### D2 — UnifiedGlassSurface wrapper

**决策**：新增 public `@Composable UnifiedGlassSurface`（或在 `LiquidGlassBackgroundLayer` 暴露 wrapper），参数：`hazeState`、`barColor`、content lambda。各 unified 组件将 solid `background` 替换为 wrapper 底 + 前景。

**降级**：`hazeState == null` → scrim/solid（Dialog/Panel 外场景）。

**范围**：顶栏区、Feed 列表浮层、Article chrome — **不含** Dialog/Panel 内部。

### D3 — 顶栏背板 scroll 联动

**决策**：`UnifiedTopBar` 新增 `frostedBackplateVisible: Boolean`（默认 true 兼容旧调用）。宿主（`TopBarFrostedBackdropHost` / `UnifiedTopBarPageShell`）从 `LazyListState` 推导：

```kotlin
contentUnderTopBar = firstItem.offset - viewportStartOffset < topBarCoverPx
frostedBackplateVisible = contentUnderTopBar
```

scrim+haze 层外包 `animateFloatAsState(alpha)` 或 `AnimatedVisibility`。`TopBarFrostedHorizontalEdgeFade` alpha 绑定同一 visible 信号。

### D4 — 移除 L 形 chrome

**决策**：删除/停用 `FrostedLShapeChrome` L 形底板路径；横屏 `UnifiedTopBar` 与 `UnifiedNavigationRail` **独立**渲染 frosted（各自 `FrostedBarBackgroundLayer`）。全屏 `hazeSource` 仍由 `AdaptiveScaffold` / `TopBarFrostedBackdropHost` 提供，**采样链不变**。

### D5 — 文章回顶 one-shot

**决策**：`ArticleScreen` 使用专用 `scrollToTopArticle()`：`listState.scrollToItem(0, 0)`（无 scrollBy 分帧）；回顶期间 `LocalProgrammaticScrollInProgress` 保持 true 直至 layout settle + 320ms cooldown；body `animateItem` placement=null。

**真顶定义**：`firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0`。

### D6 — Feed 刷新

**决策**：
- `HomeViewModel.refresh()` 用户触发路径设 `forceImmediateVisibleUpdate = true`，跳过 `shouldDeferFeedListReplace()`
- `schedulePendingFeedRefreshFlush` 在保护窗解除时 **立即** flush（非仅 250ms 轮询）
- 可选：refresh 完成时同步下发 precomputed sections（减少 Default 线程空窗）

### D7 — Feed 筛选动效

**决策**：Lazy key `"feed_${link}"`（section header `"header_${label}"`）；新建 `rememberHomeFeedListMotionPolicy` 镜像 `rememberInferenceTaskListMotionPolicy`（320/520ms）。

### D8 — 推理通知

**决策**：`InferenceService` channel → `IMPORTANCE_LOW`；delete 旧 DEFAULT channel 或新 CHANNEL_ID；`setCategory(CATEGORY_SERVICE)`。接受 FGS ongoing 通知仍可见（STOP_2 accept-risk）。

### D9 — 云端 DeepSeek 档位

**决策**：
- DataStore key `cloud_model_capability_${cap.key}` → `"deepseek-v4-pro"|"deepseek-v4-flash"`
- `DeepSeekModel.modelIdForCapability` 读 override，缺省走现有 map
- **删除** `modelIdForAiProfileCloudRefresh` trigger 分派；AI 画像 follow `AI_USER_PROFILE` capability 设置
- UI：`AiCapabilitySettingsScreen` 第 4 capsule（云端档位），仅 cloud/hybrid 模式启用
- Export：`capability_cloud_models: Map<String,String>? = null`

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 开关开/关视觉相同用户困惑 | 设置页文案 + UPGRADE 说明 |
| Tag glass + Popup 裁切 | mem-004：仅背景层 matchParentSize |
| Feed 去 filterKey duplicate link | 状态层 dedup + 单测 |
| L 形移除横屏视觉回归 | manual-qa 横屏顶栏+Rail |
| OEM FGS 仍 peek | accept-risk；LOW + silent category |

## Migration Plan

1. 实现 + unit tests
2. `assembleDebug` + manual-qa 清单
3. 发版 1.4.7.02；UPGRADE 说明 L 形移除、开关语义、云端档位字段

## Open Questions

（无 — STOP_1/2 已决）

## 项目记忆合规

见 proposal §项目记忆合规；本 design 不违反 mem-004/040；Feed/回顶遵循 mem-013/011。

**本 change 跳过视觉 mockup 审阅**（visual-preview disabled）。

---

## 统一审计报告

> 分支：`frosted-to-liquid-glass` | 更新：2026-07-02T19:00:00+08:00

### 一句话结论

计划覆盖 8 项用户诉求、memory 合规、TDD 任务链完整；视觉 mockup 已豁免；**可进入 Phase 5 实现**，横屏 L 形移除与 Feed stable key 为主要回归点。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 需求已在 explore/critic 澄清 |
| 0B health | SKIP | 非阻塞；实现前 BUILD/单测门禁在 tasks §8 |
| 1 CEO | DONE | 范围清晰，8 项同版合理；开关语义/L 形移除已用户确认 |
| 2A design-consultation | DONE | design D1–D9 决策完整 |
| 2B-a plan-design-review | DONE | UI 规格在 spec + manual-qa；无 mockup |
| 2B-b 视觉定稿 | SKIP | `visual_preview.enabled=false`，`approved=true` 豁免 |
| 3 eng-review | DONE_WITH_CONCERNS | 见下方 concerns |
| 4 investigate | SKIP | 非单 bug change |

### 你已确认的决定

- 开关：1.4.7.02 开/关均方案 B；未来开=C 关=B
- L 形移除，独立 TopBar + NavigationRail；haze 采样不变
- AI 云端档位：移除 trigger，统一 follow 能力管理
- 回顶真顶 index=0 offset=0；Feed 动效 320/520ms
- visual-preview 跳过

### 待你决定

（无 — 审计无阻塞项）

### 专业修改摘要

1. **tasks §2.4** 建议实现时按组件分子 commit，降低 glass+Popup 回归风险
2. **tasks §3.3** L 形移除须 grep `FrostedLShapeChrome` 全调用点（`FrostedChrome.kt`、`TopBarFrostedBackdrop.kt`）并补横屏 manual-qa
3. **tasks §5.4** stable key 前须确认 feed items link 唯一性（mem-033）
4. **tasks §2.1** 单测须断言 **分派函数被调用**（非仅视觉），验收开关已接线

### 明确不做（NOT in scope）

方案 C/AGSL、Dialog/Panel glass、chip 边距改动、CONFIG_VERSION bump、visual mockup

### Memory 合规

**PASS** — mem-003/004/039/040/013/007/011/033/010 均在 proposal/design/tasks 显式引用；无 override。

**VERDICT:** 可实施

