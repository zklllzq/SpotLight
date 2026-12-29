# Memory Candidates

## 2026-12-01 PDF / baseline（Phase 5）

- id: pdf-r8-reflected-members
  confidence: high
  note: androidx.pdf 反射 getPdfView$pdf_compose 与 PdfView.scroller 必须在 proguard keep，并用守卫锁住；否则仅 release 丢横竖屏恢复与回顶停惯性。
- id: pdf-session-anchor-reading-line
  confidence: high
  note: 横竖屏拆树时用阅读线页内比例会话记忆；拆掉瞬间的第 1 页采样不得覆盖；关篇等宿主 detach 再关文档。
