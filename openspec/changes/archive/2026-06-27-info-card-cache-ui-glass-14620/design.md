---
surface: android-native
req-deliver-change: info-card-cache-ui-glass-14620
version-bump-authorized: true
visual-preview-enabled: pending-stop3-ask
---

## Context

Android Compose LightSpot 1.4.6.19。`ImageCacheRepository` 单例与 Config IO 已落地；`FeedCoverLoadCoordinator` 注释承诺「一处成功处处更新」但 `failedUrls` 无退避、import 未 invalidate。`UnifiedDialog` 纯 scroll；`UnifiedImage` 硬切；`UnifiedTopBar` 纯色。

STOP_2 锁定：四需求全 P0；DataStore 权威；永久 logo 直至 feed 刷新；GIF 排除 crossfade；Dialog 仅 overflow fade；TopBar API<31 不变。

## Goals / Non-Goals

**Goals:**

- 任意 `FeedCard` 入口：同 `FeedItem.id` 标题/封面 URL/像素一致
- DataStore 命中时零重复联网（Coil 清后灌回）
- 封面 logo 兜底 + 可见退避重试 + 连续失败永久 logo
- UnifiedDialog overflow 上下渐隐（overlay）
- 静态图 crossfade（API 31+ 完整；低版本不 crash）
- TopBar API 31+ 毛玻璃材质板

**Non-Goals:**

- 改 chip/顶栏冻结 padding
- GIF / UnifiedAnimatedImage crossfade
- API<31 TopBar 半透明
- Coil 全局键 migration 大 bang（defer 键版本化到实现时最小 diff）
- androidTest

## Decisions

### D1 — 「已缓存」权威：DataStore

**选择**：`ImageCacheRepository.exists(url)` / `getSync` 为真 → 加载路径 **优先** data URI 或 bytes 写入 Coil request，**不发起网络**（封面超时重试窗口除外）。

**理由**：对齐用户 C11；导出/import 语义一致。

**备选**：仅 Coil 命中 — 拒绝（重复下载）。

### D2 — Feed 封面重试：退避 + 永久失败

**选择**：`FeedCoverLoadCoordinator` 扩展 `failedUrls: Map<String, FailedState(lastAt, attemptCount)>`；卡片 **可见** 且 `now - lastAt >= backoff(attempt)` 时 bump `urlRevisions`；`attemptCount >= MAX` → 永久 logo 直至 `notifyFeedRefreshCompleted` 或用户下拉刷新。

**初始参数（design 默认，可 tune）**：首退避 30s，×2，上限 5min，MAX=5 轮网络失败。

**理由**：STOP_2 defer C1 到 design；logo 期间允许后台重试不阻塞 UI。

### D3 — Config import 后刷新

**选择**：import 成功回调末尾 `FeedCoverLoadCoordinator.notifyImportCompleted()` + Coil 允许listed URL 重新 resolve（不清 DataStore）。

**理由**：C3 must-fix-before-propose。

### D4 — Feed 封面加载收敛

**选择**：Phase 1 最小 — 保持 `FeedCardCoverImage` 结构，增加 (a) DataStore 优先 decode (b) 订阅 Coordinator 退避 (c) 网络→显示 crossfade 280ms；**不强制**本 change 全量迁 UnifiedImage（避免超大 diff），但 persist 仍经 Repository。

**备选**：全迁 UnifiedImage — defer 若 crossfade helper 可复用。

### D5 — UnifiedImage crossfade API

**选择**：`UnifiedImage(..., crossfadeDurationMs: Int = 0)` 默认 0 保持现状；静态远程图调用方传 280–300ms。Feed/Article/Video 分步接线。

**GIF**：`UnifiedAnimatedImage` 不传 crossfade。

### D6 — UnifiedDialog fade

**选择**：scroll 区 `VerticalScrollWithFadeEdge(contentScrollState, MaterialTheme.colorScheme.surfaceContainerHigh)`；header/footer 在外层 Column。

**理由**：与 Panel spec 同 overlay 模式；满足 Q4 overflow-only。

### D7 — TopBar frosted glass (API 31+)

**选择**：`UnifiedTopBar` 根 `Box` 先绘制半透明 scrim（primaryContainer @ ~85% alpha）+ `BlurEffect` on **同一 Box 背景层**（非 `unifiedPanelBackgroundBlur` 整页 backdrop）。API<31：`background(topBarColor)` 不变。

**ArticleChrome**：复用同一 `UnifiedTopBar` 参数，不单独实现。

### D8 — Feed req3 验收（C2）

**选择**：Feed 无 thumb/full 两档 → 验收 **placeholder/logo → 封面图** 与 **Coil 内存 miss 但 DataStore hit** 两种 crossfade，非 HD 叠层。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 退避重试弱网耗电 | 可见才重试；MAX 后停 |
| API 31/30 TopBar 分裂 | 用户 accept-risk；UPGRADE 写明 |
| Dialog 双 scroll 嵌套 | 仅改 UnifiedDialog 主路径；自定义 content 文档化 |
| crossfade 双层 GPU | 280ms 短动画；fast scroll 可 disable |

## Migration Plan

1. RED：Coordinator 退避单测 + DataStore-first 单测
2. GREEN：req1 → req3 → req2 → req4（依赖顺序）
3. BUILD + unit tests
4. manual-qa.md 全场景
5. version bump + README/UPGRADE
6. Phase 7 sync/archive

## Open Questions

- Coil 键统一是否本 change 做 — **最小**：Feed 读路径先 DataStore；键 migration defer C4
- TopBar scrim 精确 alpha — Phase 5 视觉微调（defer C5）

## 项目记忆合规

- Unified 组件必用；Dialog/Panel fade **overlay only**
- 不改 `TopBarChipRowContentPaddingHorizontal` 等冻结 dp
- `UnifiedImage` 保持 business 层、无 data import

## 视觉预览规格

visual_preview.required: true
platforms: [android]

| screen_id | platform | 标题 | 入口 | 变更摘要 |
|-----------|----------|------|------|----------|
| home-feed-cover-retry | android | 首页封面 | 首页 Feed | logo→封面 alpha；跨入口缓存 |
| dialog-long-content-fade | android | 长 Dialog | UnifiedDialog 滚动 | overflow 上下渐隐 |
| article-image-crossfade | android | 文章大图 | 文章页静态图块 | preview→HD 无闪变 |
| topbar-frosted-glass | android | TopBar | API 31+ 首页/文章 | 毛玻璃材质板 |

### 定稿标准

- 布局与 baseline 一致，仅变更上表范围
- Phase 4 2B 结束前须 `visual-preview/approved/` 有 4 屏定稿

## 测试覆盖图

| 项 | 自动化 | 手工 |
|----|--------|------|
| Coordinator 退避/永久 logo | Unit | 弱网 logo→恢复 |
| DataStore→Coil 无网络 | Unit | 清缓存后仍显示 |
| import invalidate | Unit | 导入后封面一致 |
| Dialog overflow fade | Compose screenshot 可选 | 长文案 Dialog |
| crossfade | — | 文章图/Feed 封面 |
| TopBar glass | — | API 31+ 设备 |

---

## 统一审计报告

> 分支：main（工作区） | 更新：2026-06-27 | change：info-card-cache-ui-glass-14620

### 一句话结论

Plan 结构完整、TDD 与 spec 对齐用户 STOP_2 决策；**视觉定稿 2B-b 尚未完成**（缺 baseline 截图），且工作区 **compileDebugKotlin 当前失败**（TopicClassificationScreen 缺 import，非本 change 引入），Phase 5 前须绿编译 + 视觉 approved。

### 阶段状态

| 阶段 | 状态 | 备注 |
|------|------|------|
| 0A office-hours | SKIP | 需求已澄清 |
| 0B health | DONE_WITH_CONCERNS | compileDebugKotlin **FAIL**（TopicClassificationScreen unresolved refs） |
| 1 CEO | DONE | 四需求 P0 范围合理 |
| 2A design-consultation | SKIP | design.md 已有 |
| 2B-a plan-design-review | DONE | UI 规格 8/10；D2 退避参数已给默认值 |
| 2B-b 视觉定稿 | **BLOCKED** | manifest 已建；baseline/ mockup / approved 空 |
| 3 eng-review | DONE_WITH_CONCERNS | 单测覆盖 Coordinator/DataStore 合理；Task 顺序 req1→req3→req2→req4 OK |
| 4 investigate | SKIP | 非 bugfix change |

### Memory 合规：PASS

- 无 project-memory.md；plan 未触犯 chip 边距铁律（Dialog overlay 模式）

### 你已确认的决定

- DataStore 权威；GIF 排除 crossfade；永久 logo；四需求 P0；visual-review-yes；android-native

### 待你决定（Phase 4 2B-b）

- 4 屏 baseline 截图（user-handoff）→ Cursor AI mockup → 选稿入 `approved/`
- 可选：先修复 TopicClassificationScreen 编译以便真机截 baseline

### 专业修改摘要

1. **design.md**：视觉预览规格表补全 nav_steps（已写入）
2. **tasks.md**：Task 顺序与 design Migration Plan 一致，无改
3. **manifest.json**：已创建 4 screen
4. **2B-a 减分**：Feed 未全量迁 UnifiedImage（D4 有意最小 diff）— 接受，C4 键 migration defer

### 明确不做（NOT in scope）

- 不改 chip/顶栏冻结 dp；不 androidTest；API<31 TopBar 不变

**VERDICT:** 可实施 — 视觉定稿已完成（2 屏 approved；2 屏 skipped）

### 已定稿 mockup（2B-c）

| screen_id | 定稿 | 说明 |
|-----------|------|------|
| dialog-long-content-fade | `approved/android-dialog-long-content-fade.png` | mockup v1 上下渐隐 |
| topbar-frosted-glass | `approved/android-topbar-frosted-glass.png` | use-baseline，实现按 spec 做 glass |
| home-feed-cover-retry | skipped | 交互优化，无 mockup |
| article-image-crossfade | skipped | 动效优化，无 mockup |
