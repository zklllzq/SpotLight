# STOP_6 全文 — v14901-app-cli

## 查阅包 lite

| 项 | 值 |
|---|---|
| 真机验收 | 用户声明阶段 5 已真机验收；本关不再要求重走清单 |
| 未关闭缺陷 | 全量单测 3653 完成、0 失败（两条源码守卫已对齐现结构） |
| 门禁三项 | 真机：用户称阶段 5 已完成；无 BUG：单测已绿；无新需求：成立。过关：没问题，可以收尾 |
| 真机环轮次 | 0（阶段 5 已走 lsctl；阶段 6 未新开缺陷环） |
| retrospective | 已定稿（最终行为已写；Phase 6 仅对齐守卫） |

## 两条红灯（事实）

1. `ArticleBackToTopMotionSuppressTest`：`ArticleScreen` 现用 `ProvideUnifiedListScroll`，守卫仍找 `ProvideFastScrolling`。
2. `ArticleSessionFinalizeGuardTest.portraitTabSwitch_snapsThenResetsTarget`：切 Tab 已抽到 `applyTabSelection`（仍是先 snap 再 reset），守卫仍切 `onItemSelected = {` … `useNavigationRail = false` 窗口。

按 mem-056：禁止为绿测改用户已验收的生产回顶/切 Tab。mem-046：禁止对齐 HEAD 改回顶动效。

## 已选

- 回顶守卫：只改守卫对准现在的写法，不动回顶动效
- 切 Tab 关文守卫：只改守卫对准现在的写法，不动切页关文逻辑
- 过关：没问题，可以收尾

## 守卫对齐结果

- `ArticleBackToTopMotionSuppressTest`：2/2 通过（`ProvideUnifiedListScroll` + `UnifiedListScroll` 内仍建 `ProvideFastScrolling`）
- `ArticleSessionFinalizeGuardTest`：3/3 通过（窗口改为 `applyTabSelection`；底栏与 `CliHost.selectTab` 共用）
- 未改 `ArticleScreen` / `MainActivity` 产品逻辑

## spec-reconcile（Phase 7 步骤 0）

写回 3 个 capability、5 条 drift；`openspec validate --strict` 通过。用户选把规格写进正式文档。
