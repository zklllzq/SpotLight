---
type: Implementation Retrospective
title: Implementation — v15011-bugfix-batch
description: Phase artifact (implementation-retrospective.md) for change v15011-bugfix-batch.
tags: [req-to-deliver, implementation, phase-5, v15011-bugfix-batch]
timestamp: 2026-12-01T12:58:07Z
change: v15011-bugfix-batch
---
# Implementation Retrospective

> 定稿：用户 2026-12-01 选「按现在这份定稿」。

## Bug 修复链

- **组件/路径**：`ArticlePdfViewerHost` / `ArticlePdfScrollGeometry` / `MainActivity.syncArticlePdfScrollSessions` / `proguard-rules.pro`
- **现象**：PDF 横竖屏回顶、页码错位、先闪标题页再跳、空白要摸一下才出；正式包可能丢回顶/恢复（反射名被 R8 改掉）。
- **根因**：文章窗横竖屏拆树重挂阅读器；滚动不触发重组导致位置未记；拆掉瞬间的「第 1 页」采样冲掉旧锚点；按页顶而非阅读线记位置；文档随宿主关闭导致重开闪标题；`getPdfView$pdf_compose` / `scroller` 无 keep。
- **最终解法**：进程内按 link 会话存锚点+文档；`snapshotFlow` 记阅读线比例；`articlePdfNextAnchor` 抗拆树噪声；关篇等宿主拆完再关文档；ProGuard keep 反射成员 + 守卫。
- **勿再犯**：PDF 库私有 API 一律 keep 并守卫；旋转记忆勿靠 SideEffect；勿用透明度藏阅读器「等恢复」。

## 组件回归风险

- 改 PDF 会话表 / MainActivity 同步时，勿在 composition 里直接写全局状态（须 `SideEffect`）。
- 刷新 baseline 后冷启动数字变慢：先排热限频与尖刺（mem-322 / mem-305），勿立刻改产品代码。

## 反复修改与试错

- 横竖屏位置：锚点单位从像素页偏移改到页内比例；去掉 alpha 隐藏；去掉拆树覆盖；文档 hold/release 与 attach 计数多轮才定。
- 页码胶囊：颜色透明被库 `setAlpha` 冲掉 → 字号 dimen 归零；动画只留 fade。

## 最终行为

- PDF：顶栏沉浸采样、统一回顶/页码滑块、横竖屏记阅读线、关篇清会话、正式包反射可用。
- 八项 bugfix 批次原范围保持；baseline 已刷新并 `install-dm`。
