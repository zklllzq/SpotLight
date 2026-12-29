# STOP_1 全文 — v15012-article-body-fixes

## 阶段状态

phase=1 / change=`v15012-article-body-fixes` / state=`openspec/changes/v15012-article-body-fixes/.req-deliver-state.json`

## 探索摘要

调试包 11 项收成共用链路（图布局与 SVG 解码、视频全屏交接与外开圆钮、YouTube 嵌入基址、重复标题、主题冻结一帧重录、PDF 空态与滑块对比、JS 空壳与 5xx 恢复 tip、收藏摘要去字数尾巴），版本升到 1.5.0.12。续跑既有 Cursor plan，本轮核对关键符号与路径仍在仓库中；graphify 已有图并完成相关 query。不按域名打补丁；不新增玻璃/HDR 层；不改冻结窗「灌一帧后只 blit」主架构。

## graphify

- bootstrap：`exists`（未再 update）
- query：命中 `ArticleBlockList` / `NativeArticleRenderer` / `FavoriteSummaryRunner` / `ArticleScreenAnimatedBody` 等正文与摘要入口

## investigator

`skipped` — 无 cavecrew-investigator；plan + graphify + 锚点核对足够。

## 核心问题 / 约束 / 风险（lite）

- 问题：共用布局与交接状态机，不是单篇文章坏数据。
- 约束：mem-031/076/003/173/269/273/324；aec0bc55 与快照 blit 架构；版本仅 1.5.0.12。
- 风险：主题重录挂错触发器；外开钮自建采样；tip/门控分叉；摘要 strip 误伤速览复用。

## 建议

- change 名：`v15012-article-body-fixes`（可读名：1.5.0.12 资讯正文和视频修复）
- surface：手机 App
- 下一步：去挑需求漏洞（建议）

## 未决问题（当前生效）

1. 产品形态确认（建议手机 App）
2. 本关是否把想法写进方案草稿（建议先不写，只留探索笔记）

## 拟写入的文件路径

不写方案文件。

## 产出路径

| 文件 | 路径 |
|---|---|
| explore-notes | `openspec/changes/v15012-article-body-fixes/explore-notes.md` |
| STOP_1 | `openspec/changes/v15012-article-body-fixes/summaries/STOP_1.md` |
| state | `openspec/changes/v15012-article-body-fixes/.req-deliver-state.json` |
| Cursor plan（输入） | `~/.cursor/plans/plan_20005d88.plan.md` |

## 待决策项

1. 这次主要做什么形态的产品？建议：手机 App
2. 要把刚才想到的写进方案草稿吗？建议：先不写，只留在探索笔记里
3. 过关：探索够了，下一步做什么？建议：去挑需求漏洞
