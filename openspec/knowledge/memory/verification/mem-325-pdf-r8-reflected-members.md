---
type: Verification Rule
title: androidx.pdf 反射 `getPdfView$pdf_compose` 与 `PdfView.scroller` 须 ProGuard keep 并守
description: androidx.pdf 反射 `getPdfView$pdf_compose` 与 `PdfView.scroller` 须 ProGuard keep 并守卫锁住；否则仅正式包丢横竖屏恢复与回顶停惯性
tags: [req-to-deliver, memory, verification]
timestamp: 2026-12-01T00:00:00Z
mem_id: mem-325
confidence: high
scene: pdf-r8-reflected-members
sources: v15011-bugfix-batch
---

androidx.pdf 反射 `getPdfView$pdf_compose` 与 `PdfView.scroller` 须 ProGuard keep 并守卫锁住；否则仅正式包丢横竖屏恢复与回顶停惯性

# Related

- 汇总：[Project Memory](/memory/index.md)
