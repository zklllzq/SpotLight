# STOP_3 全文 — v15012-article-body-fixes

## 阶段状态

phase=3 / change=`v15012-article-body-fixes` / state=`openspec/changes/v15012-article-body-fixes/.req-deliver-state.json`

## 查阅包

- Proposal：调试包十一项收成共用链路，升到 1.5.0.12，同一版全部验收。
- Specs：4 个既有能力、11 条新增需求（正文渲染 8、收藏摘要 1、首页冻结一帧 1、收回只改色 1）。无新建能力。
- Tasks：12 条（2 条版本文档核对、9 条行为、1 条设计登记）。
- 规格检查：通过。
- 会改对外表现，已写规格。
- 设备：安卓手机。
- 视觉预览：还没定，任务里没有出图任务。
- 版本：1.5.0.12 / 15012。README 与 UPGRADE 在实现任务里刷新。
- change 路径：`openspec/changes/v15012-article-body-fixes`

## 已写入方案的拍板

- 小图以解码像素区分内容图和图标，正文必须看得见。
- YouTube 失败改外部打开，不保证应用内能播。
- 5xx 立刻出恢复提示，不先自动跑浏览器。
- 换主题只重录一帧，只改这一条收回的颜色，不改落点。
- 没网的空壳也要有恢复提示。
- 旧收藏字数在展示或回写时去掉，不加迁移。
- 十一项同一版全部验收。

## 待决策项

1. 开发前要不要先出效果图、定好长什么样？建议：不要出图，只看文字方案
2. 过关：方案写好了，下一步做什么？建议：可以，去审方案

## 产出

- `proposal.md`
- `design.md`
- `tasks.md`
- `specs/article-content-rendering/spec.md`
- `specs/favorite-summary-quality/spec.md`
- `specs/unified-list-scroll/spec.md`
- `specs/rotated-return-to-entry/spec.md`
- `memory-candidates.md`
- `spec-drift-notes.md`
- `implementation-retrospective.md`
