# Tasks — v14704-unified-bugfix-image-cache-dcs

> **Wave:** P0 = 6 BUG · P1 = 图片缓存 · P2 = DCS  
> **Order:** P0 → P1 → P2（STOP_1）  
> **TDD:** RED → GREEN → BUILD per task（mem-056）

---

## Wave P0 — 统一组件 6 BUG

### Task P0-1: BUG#1 标签长按 UnifiedMenu publish
- [x] **RED** — `TopicTagChipWithMenuGridTest`: 长按 → 期望 `publish` 行为（mock overlay state）
- [x] **GREEN** — 常驻 `UnifiedMenu` + 修复 LazyColumn/Pager/Popup 长按手势；**禁止** Screen 级 Provider
- [x] **BUILD** — `:app:assembleDebug`
- [ ] **QA** — logcat `UniMenuFix publish … TopStart`；用户复现关注主题标签菜单
- [ ] 本 task 完成

### Task P0-2: BUG#2 Menu Haze PageContent 优先
- [x] **RED** — `ResolveMenuChromeHazeSnapshotTest`
- [x] **GREEN** — `FrostedChrome.resolveMenuChromeHazeSnapshot` 优先 PageContent + 回退链
- [x] **BUILD**
- [ ] **QA** — design.md Haze 验收矩阵 #1–#4
- [ ] 本 task 完成

### Task P0-3: BUG#3 二级菜单 dismiss 重置
- [x] **RED** — `UnifiedMenuOverlayStateTest`
- [x] **GREEN** — dismiss 路径重置 submenuExpanded + submenuSlot
- [x] **BUILD**
- [ ] 本 task 完成

### Task P0-4: BUG#4 纵向渐隐 frosted 回落
- [x] **RED** — `ResolveVerticalScrollFadeHazeStateTest`
- [x] **GREEN** — overlay host 内 FrostedBackdrop → PageContent 回落（同 VRI）
- [x] **BUILD**
- [ ] **QA** — 添加标签/已隐藏标签面板渐隐非纯色
- [ ] 本 task 完成

### Task P0-5: BUG#5 Panel 短内容高度
- [x] **RED** — `UnifiedPanelHeightTest`
- [x] **GREEN** — sheet 紧贴内容 + `UnifiedPanelMinContentHeight=200dp`
- [x] **BUILD**
- [ ] **QA** — 已隐藏标签面板高度
- [ ] 本 task 完成

### Task P0-6: BUG#6 Panel 底角系统圆角
- [x] **RED** — `UnifiedPanelShapeTest`
- [x] **GREEN** — `UnifiedPanelSheetShape` 动态底角
- [x] **BUILD**
- [ ] **QA** — 面板底角与系统屏圆角对齐（API 31+ 真机）

### Task P0-7: Debug log 包 DEBUG
- [x] 将 `UniMenuFix`/`UniPanelFix` `Log.d` 包 `if (BuildConfig.DEBUG)`
- [x] 本 task 完成

---

## Wave P1 — 统一图片缓存

### Task P1-1: Core data layer（Resolver/Writer/Pruner/Coordinator）
- [x] **RED** — Resolver/Writer/Pruner 单测
- [x] **GREEN** — 新层 + Repository delete/stream API
- [x] **BUILD**
- [x] 本 task 完成

### Task P1-2: Prune + CoilCleaner 联动
- [x] **RED** — Pruner + CoilCleaner 单测
- [x] **GREEN** — CacheCleaner/FeedRepository.purge 联动
- [x] **BUILD**
- [x] 本 task 完成

### Task P1-3: Feed 封面 Repository-first + Referer 单键
- [x] **RED** — Referer 重试单测
- [x] **GREEN** — `FeedCardCoverImage`；删 `FeedCoverImageCacheKeys` 双键
- [x] **BUILD**
- [x] 本 task 完成

### Task P1-4: 正文/GIF/UnifiedImage 管线
- [x] **RED** — Cached phase / GIF 单测
- [x] **GREEN** — `ArticleBodyImage`/`NativeArticleRenderer`/`UnifiedAnimatedImage`
- [x] **BUILD**
- [x] 本 task 完成

### Task P1-5: 全屏 + AutoCache + 删 legacy
- [x] **GREEN** — ArticleScreen 全屏 Repository-first；AutoCache；移除 JPEG85 等
- [x] **BUILD**
- [x] 本 task 完成

### Task P1-6: image-cache-repository spec delta 归档就绪
- [x] 对照 change spec 与实现
- [x] 本 task 完成

---

## Wave P2 — Display Copy System

### Task P2-0: openspec display-copy-system + rules 铁律
- [x] 新建 main spec 占位（archive 时 sync）；更新 `code-standards.mdc` + `unified-components.mdc`
- [x] 本 task 完成

### Task P2-1: DisplayCopyGateway + Coalescer + 单测
- [x] **RED** — Gateway/Coalescer/emoji+CJK 单测
- [x] **GREEN** — `util/display/*`；删 `ArticleInlineTypography`
- [x] **BUILD**
- [ ] 本 task 完成

### Task P2-2: 文章 6 路径 + sidecar 指纹
- [x] **GREEN** — 收敛 `ArticleHelper`；lazy 首启重算策略
- [x] **BUILD**
- [ ] 本 task 完成

### Task P2-3: DisplayRichText + 文章 UI 迁移
- [x] **GREEN** — `DisplayRichText`；Title/Heading/Paragraph 改 Display*
- [x] **BUILD**
- [ ] 本 task 完成

### Task P2-4: Feed 高亮 + DisplayAnnotatedText（Phase 2 范围）
- [x] **GREEN** — `displayCopyForUi` internal；`feedBundle`
- [x] **BUILD**
- [ ] 本 task 完成

---

## 版本与文档

### Task: 版本号更新
- [x] 当前：`1.4.7.03` / `14703` → 目标：`1.4.7.04` / `14704`
- [x] 写入 `app/build.gradle.kts`
- [x] BUILD 产物 versionName 一致
- [ ] 本 task 完成

### Task: README 与 UPGRADE 刷新
- [x] UPGRADE：新增 1.4.7.04 块（6 BUG + 图片缓存 + DCS + Referer 迁移说明）
- [x] README 对齐
- [ ] 本 task 完成

---

## 验证（Phase 6 · 用户自行真机）

### Task: P0 全 TAB Menu/Panel/Dialog 回归
- [ ] `./gradlew :app:assembleDebug :app:installDebug`
- [ ] `./gradlew :app:testDebugUnitTest`
- [ ] 用户真机：关注主题/播客/设置/面板/Dialog（STOP_2 accept-risk QA scope）
- [ ] 本 task 完成

### Task: P1 断网 + prune 抽样
- [ ] 用户真机：断网冷启封面/正文；7 天 prune 抽样（可选）
- [ ] 本 task 完成

### Task: P2 文章排版验收
- [ ] 用户真机：CJK/emoji 排版；sidecar 升级后首开文章
- [ ] 本 task 完成

---

**本 change 跳过视觉 mockup 审阅**（STOP_3 `visual-review-no` · `approved` 豁免）

---

## 统一审计报告

> 分支：`frosted-to-liquid-glass` | 更新：2026-07-06T12:40:00+08:00

### 一句话结论

Plan 可实施：P0/P1/P2 wave 清晰，BUG#1 根因已由 logcat 修正方向，memory 合规 PASS；范围偏大需在 Phase 5 严格按 wave 交付，BUG#5 ModalBottomSheet 高度为唯一高不确定点。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 问题/方案已在 explore+critic+logcat 澄清 |
| 0B health | SKIP | 未跑全量 health（非阻塞） |
| 1 CEO | DONE | 三 plan 合一 scope 合理，1 change 1 版本 |
| 2A design-consultation | SKIP | design.md 已含 DESIGN 级决策 |
| 2B-a plan-design-review | DONE_WITH_CONCERNS | Haze 矩阵/Referer/sidecar 已写入 design；scope 大 |
| 2B-b 视觉定稿 | SKIP | `visual-review-no` · approved 豁免 |
| 3 eng-review | DONE | TDD 每 task、单测清单齐全；P0→P1→P2 降交叉风险 |
| 4 investigate | DONE | BUG#1 logcat 证伪 Provider 假设，锁定手势链 |

**Memory 合规：PASS**（mem-004/049/051/055/005/056/047 均在 proposal/design/tasks 体现）

### 你已确认的决定

- 三 plan 全进 1.4.7.04 · wave P0→P1→P2
- BUG#1 手势/常驻 menu 修复（非补 Provider）
- BUG#2 PageContent 优先 + 四场景 QA
- Referer 单键 + UPGRADE 说明
- sidecar lazy 重算
- Phase 6 用户自行真机 QA
- 跳过 visual mockup 审阅

### 待你决定

- （无阻塞项）Phase 5 若 BUG#5 真机仍顶 max，是否接受仅文档化 Material3 限制或继续迭代 constraints

### 专业修改摘要

1. **P0-1** 已对齐 logcat：`UniMenuFix publish` TopStart 为验收硬条件
2. **P1-3** Referer 迁移写入 UPGRADE，避免用户误以为缓存丢失
3. **P2-0** rules 铁律须同 PR 落地（mem-047）
4. **测试覆盖图**：P0 六单测 + P1 Resolver/Writer/Pruner + P2 Gateway/Coalescer；真机 QA 三组由用户执行

### 明确不做（NOT in scope）

LLM/预向量化 · 全屏 hero open defects · Solution C · androidTest · Figma/mockup 链

**VERDICT:** 可实施（DONE_WITH_CONCERNS — scope 体量；BUG#5 待 Phase 5 验证）
