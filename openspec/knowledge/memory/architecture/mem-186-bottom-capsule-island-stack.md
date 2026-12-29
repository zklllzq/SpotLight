---
type: Architecture Anchor
title: 底栏方案 C：外条采页 → 隐藏染色 layerBackdrop → 岛 CombinedBackdrop；岛与外条/染色层须兄弟叠放（岛禁止做 layerBa
description: 底栏方案 C：外条采页 → 隐藏染色 layerBackdrop → 岛 CombinedBackdrop；岛与外条/染色层须兄弟叠放（岛禁止做 layerBackdrop 子节点，否则 SIGSEGV）。竖屏底栏不得被页级采样源整树包裹，
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-08-29T00:00:00Z
mem_id: mem-186
confidence: high
scene: bottom-capsule-island-stack
sources: v14720-island-livephoto-article-media; memory-okf-dedup; supersedes:mem-161; supersedes:mem-162; supersedes:mem-163; supersedes:mem-067
supersedes: [mem-161, mem-162, mem-163, mem-067]
---

底栏方案 C：外条采页 → 隐藏染色 layerBackdrop → 岛 CombinedBackdrop；岛与外条/染色层须兄弟叠放（岛禁止做 layerBackdrop 子节点，否则 SIGSEGV）。竖屏底栏不得被页级采样源整树包裹，AdaptiveScaffold 仅内容区挂源。外条禁止整板 PanelHost/OuterTransform；禁止 Haze 冒充 C。速度形变在岛 layerBlock，禁混进手指 reach

# Related

- 汇总：[Project Memory](/memory/index.md)
