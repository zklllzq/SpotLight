# STOP_1 — 探索摘要

- change: `v14720-island-livephoto-article-media`
- phase: 1 → HARD_STOP STOP_1
- 路径: explore-then-analyst
- investigator: used（四域定位）
- graphify_bootstrap: exists（三轮 query，未 rebuild）

## explore-notes 可读摘要

同一 1.4.7.20 change 捆四项：底栏外条+滑动岛（桌面方案已锁采样/非 TAB 语义）；资讯 HDR 左上角标；全图片 Live Photo（多厂商+HDR+长按/全屏播放钮+Live 角标+debug 页）；雷峰网类表格嵌图修复并接入全屏看图。

代码：岛不存在，chrome 在整板 PanelHost；HDR 渲染有、角标无；Live 源码无；表格用 UnifiedImage 但不能点、不进 gallery。

## graphify

- 底栏簇：`UnifiedBottomCapsuleBar` ↔ PanelHost ↔ `HdrGlowOverlayCoordinator`
- 图片簇：`UnifiedImage` / `ArticleBodyImage` / `FullscreenImageOverlay` / `HdrVerificationScreen`（图宽）
- 表格簇：`ArticleTableBlockView` → `DisplayRichText`；gallery 收集函数与 Table 未同簇

## investigator

used。入口：底栏 `UnifiedBottomToolbar`+`UnifiedAdaptiveTabBar`；HDR `ArticleBodyImage`+`ArticleScreen`；Live 无模块；表格 `ArticleContentParser`+`ArticleTableBlock`+`ArticleMediaGalleryItem`。

## 核心问题 / 约束 / 风险

- 问题：底栏非岛；HDR/Live 不可识别；实况图缺失；表内图死图。
- 约束：单 HDR overlay、B/C 分派、mem-067/069/076/117、DCS 角标、debug 样本对齐 mem-115。
- 风险：体量、自采样、OEM 格式不全、Live+HDR 负载、表内 hero。

## 建议 change / surface

- change 已定：`v14720-island-livephoto-article-media`
- surface 建议：`mobile-native`（待 Ask）

## 未决问题（Ask 轮 `stop1-d-*`）

1. 图片范围：仅正文/全屏/表格 vs 全站 UnifiedImage
2. Live debug 样本来源
3. 视频封面非 HDR 是否打 HDR 角标
4. 表内图是否必须 hero morph
5. 岛拖动 vs 整板 HitZone 预选
6. Live 厂商范围是否允许分阶段（用户已写全厂商，缩小须明示）

## 产出路径

| 文件 | 路径 |
|------|------|
| explore-notes | `openspec/changes/v14720-island-livephoto-article-media/explore-notes.md` |
| state | `openspec/changes/v14720-island-livephoto-article-media/.req-deliver-state.json` |
| INIT 全文 | `openspec/changes/.init-summary.md` |
| 本摘要 | `openspec/changes/v14720-island-livephoto-article-media/summaries/STOP_1.md` |
| memory 候选草稿 | `openspec/changes/.memory-candidates-draft.md` |
