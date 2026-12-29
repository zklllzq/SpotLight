---
surface: android-native
req-deliver-change: v14704-unified-bugfix-image-cache-dcs
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

1.4.7.04 merges three audited plans: 6 unified component bugs, image cache five-capability pipeline, and Display Copy System. Phase 1 logcat proved BUG#1 is gesture/publish chain failure (no tag `UniMenuFix publish`), not missing overlay provider. Implementation order: **P0 BUG → P1 image cache → P2 DCS** (STOP_1 decision).

## Goals / Non-Goals

**Goals:**

- Fix menu/panel/fade regressions at FrostedChrome / UnifiedMenu / UnifiedPanel shared layers
- Repository-authoritative image cache for cover + body + GIF + fullscreen
- Gateway + Display* rendering for all user-visible copy
- versionName `1.4.7.04` / versionCode `14704`

**Non-Goals:**

- LLM / pre-vec / AI insight changes
- Fullscreen hero gallery open defects (mem-045/053)
- Solution C liquid glass Maven
- Automated androidTest / Espresso

## Decisions

### D1 — BUG#1: persistent UnifiedMenu + gesture fix (not extra Provider)

**Choice:** Align tag menus with top-bar pattern (`UnifiedMenu` always composed, `expanded` from `longPressedTag`); fix `interactiveChipTapGestures` / LazyColumn+Pager long-press delivery.

**Rationale:** logcat shows top-bar `publish` on same screen; zero tag publish. mem-049 forbids screen-level overlay fork.

**Alternatives rejected:** Duplicate `UnifiedMenuOverlayProvider` on TopicClassificationScreen (plan stale).

### D2 — BUG#2: PageContent-first with fallback (accept-with-fallback-qa)

**Choice:** `resolveMenuChromeHazeSnapshot` prefers `LocalPageContentHazeState`, then existing chain.

**Rationale:** TopBar haze source excludes filter row; podcast+ menu visibly wrong.

**Mitigation:** Four-scene QA matrix in tasks; Subcompose uses fallback without cross-VRI.

### D3 — BUG#4: same-VRI frosted fallback in overlay host

**Choice:** `resolveVerticalScrollFadeHazeState` falls back FrostedBackdrop → PageContent when overlay haze null inside overlay host.

**Constraint:** mem-055 — never cross-VRI page haze in dialog/panel VRI.

### D4 — Image cache: approach C + Referer single key

**Choice:** Repository authoritative; Coil disk as decode cache; delete dual Referer keys.

**Migration:** UPGRADE notes one-time cover re-fetch after upgrade; no automatic binary migration of legacy keys.

### D5 — DCS: Gateway + coalescer scheme A; lazy sidecar recompute

**Choice:** Fingerprint sidecar; recompute on first open per link after upgrade (must-fix-before-propose).

**Rationale:** Avoid cold-start full corpus format; mem-047 requires rules file updates for Display iron laws.

### D6 — Phase 6 QA: user manual verification

User performs device QA; agent delivers installDebug + logcat evidence for BUG fixes.

## Risks / Trade-offs

| Risk | Mitigation |
|------|------------|
| PageContent haze Subcompose regression | Fallback chain + 4-scene matrix |
| NativeArticleRenderer triple touch (BUG/cache/DCS) | Strict P0→P1→P2 task order |
| Large change blast radius | tasks.md P0/P1/P2 waves |
| Single-test green ≠ device fix | manual-qa + UniMenuFix log evidence |

## Migration Plan

1. Ship P0 bugfixes + unit tests; user verifies menus/panels
2. Ship P1 cache; document Referer key migration in UPGRADE
3. Ship P2 DCS; lazy sidecar recompute on article open
4. Rollback: revert by wave if Phase 6 fails (git revert scoped commits)

## Open Questions

- None blocking propose; BUG#5 ModalBottomSheet height may need device iteration in Phase 5

## 项目记忆合规

See proposal.md §项目记忆合规 — all high-confidence mem entries addressed in design decisions D1–D6.

## BUG#2 Haze 验收矩阵

| # | 场景 | 步骤 | 期望 |
|---|------|------|------|
| 1 | 播客 TAB 「+」 | 打开顶栏溢出菜单 | 菜单背板模糊含顶栏+筛选+正文 |
| 2 | 首页顶栏菜单 | 打开任一顶栏菜单 | 同上，无空白采样区 |
| 3 | 设置分屏/子页 | 设置子页打开菜单 | 菜单可交互、不卡死；haze 可用或回退 |
| 4 | 文章浮层 | 文章页打开顶栏/上下文菜单 | 不误采其它 Tab shell haze |

## Referer 单键迁移说明（UPGRADE 摘要）

- 旧版：Coil/清理器可能存 Referer / no-Referer 双键
- 新版：每 URL 单 canonical 键；miss 时带 Referer 重试一次
- 升级后首次加载部分封面可能重新下载一次；Repository 条目按 URL 保留

## 本 change 跳过视觉 mockup 审阅

Phase 3 STOP_3 Ask 待定；默认不启用 visual-preview 链 unless user selects `visual-review-yes`.
