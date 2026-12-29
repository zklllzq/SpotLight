---
type: Session Memory Digest
title: Session — v15011-bugfix-batch
description: Phase artifact (session-memory-digest.md) for change v15011-bugfix-batch.
tags: [req-to-deliver, memory, phase-7, v15011-bugfix-batch]
timestamp: 2026-12-01T12:58:07Z
change: v15011-bugfix-batch
---
# Session Memory Digest

## 整段会话做了什么

- 立项落地 `v15011-bugfix-batch`（八项：分流 claim、普通列表跟随、WAF 可见窗/非 HTML、client-render 壳、解析 forceUnload、能力可用性、模型 Zip 文案、摘要 waiting）。
- Phase 5 真机环大量落在 **应用内 PDF**：页码重复字、渐隐、横竖屏位置、回顶动效/停惯性、空白闪、标题页闪；会话按 link 记阅读线；关篇延迟关文档；正式包 ProGuard keep 反射。
- 审计修复后 debug/release 构建与全量单测清零；装包；`refresh-baseline-prof.sh --walk` 刷新 baseline 并重装正式包；冷启动三轮后确认不挡收尾。
- STOP_5：手测表用户确认 10 项全过；实现回顾定稿；`user-verified-ok` → Phase 7；规格对齐补 PDF 阅读条款后 `openspec archive` 同步主 spec。

## 踩坑与回退

- PDF 横竖屏：SideEffect 记不住滚动；拆树瞬间第 1 页采样冲掉锚点；页顶 vs 阅读线；文档重开闪标题；alpha 隐藏导致空白要摸一下——均已否决/回退。
- 页码胶囊：透明颜色被库 `setAlpha` 冲掉 → dimen 字号归零；动画只留 fade。
- R8：调试包正常、正式包反射失效 → keep `getPdfView$pdf_compose` / `scroller` + 守卫。
- 冷启动：热机/尖刺被误判为「一直不闲」；`thermal headroom` 在 ColorOS 常为 0 不可靠；`dumpsys cpuinfo` 窗口可能过期。用户确认不当本 change 未关缺陷。

## 真机与单测债务

- 单测：审计后 4988 绿；新增 PDF 几何/会话/R8 keep 守卫。
- 真机：PDF 多轮；baseline walk 双方向；冷启动中位约 205ms（相对历史最好偏高约 15ms，热机因素）。
- manual-qa：用户书面确认 10 项全部通过（证据为用户确认 + 安装 version）。
- 历史归档 validate 仍有其它 change 未勾 task 债，不挡本单。

## 建议写入 memory 的候选

1. **测试与验证** · PDF 库反射成员须 ProGuard keep 并守卫，否则仅 release 丢横竖屏恢复/回顶停惯性 · scene: pdf-r8-reflected-members · confidence: high  
2. **实现陷阱** · PDF 横竖屏用阅读线页内比例会话记忆；拆树第 1 页采样不得覆盖；关篇等宿主 detach 再关文档；禁 alpha 藏阅读器 · scene: pdf-session-anchor-reading-line · confidence: high  
3. **测试与验证** · ColorOS `thermal headroom`/`dumpsys cpuinfo` 旧窗口不可单独当「不闲」依据；冷启动先排热与尖刺 · scene: coldstart-thermal-sample-freshness · confidence: medium  
