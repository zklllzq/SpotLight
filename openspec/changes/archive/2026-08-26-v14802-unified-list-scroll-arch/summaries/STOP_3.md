# STOP_3 — 立项摘要

## 一句话

1.4.8.02：统一列表滚动会话 + 设置主/子页对齐（含非 Lazy 桥）+ 清 dead toolbar 写 + 收编 DirectDraw/播客池/离屏 Home；不动密度与顶栏全精度玻璃；话术不吹「消除卡顿」。

## Proposal 要点

新建 capability `unified-list-scroll`；改 `ui-component-layering` / `liquid-glass-rendering` / `android-build-toolchain` / `feed-cover-coordination`。

## Specs / Tasks

- Specs：5（1 new + 4 delta）
- Tasks：9 组（含版本、文档、ANR、installDebug）；跳过视觉 mockup（待 Ask）

## surface / 视觉

- STOP_1 `mobile-native` → 建议映射 `android-native`
- 视觉预览：建议 `visual-review-no`（架构性能，无新视觉稿）

## 版本变更

| 字段 | 从 | 到 |
|------|----|----|
| versionName | 1.4.8.01 | 1.4.8.02 |
| versionCode | 14801 | 14802 |

## 产出路径

- `proposal.md` / `design.md` / `tasks.md` / `manual-qa.md`
- `specs/unified-list-scroll/spec.md` 等 5 份
- `memory-candidates.md` / `spec-drift-notes.md` / `implementation-retrospective.md`
