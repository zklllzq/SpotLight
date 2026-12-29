# STOP_3 全文 — v15011-bugfix-batch

## Proposal 要点

八项系统性修复升 1.5.0.11：分流 unclaim+普通跟随、WAF/非 HTML、client-render 质量门、解析 forceUnload、能力自关矩阵、Zip 文案、摘要 waiting；不降玻璃。

## Specs / Tasks

- Specs：2 新建 + 7 修改 delta（含 cli×2）
- Tasks：版本/文档 verify-build + 行为 TDD 项 + 双构建/真机
- 规格检查：`openspec validate --strict` **通过**
- 对外行为：会改（写了规格）
- surface：android-native（待 STOP_3 Ask 确认映射）
- 视觉预览：建议不要出图
- 版本：1.5.0.11 / 15011 已授权
- must-fix 已写入 design：取消 unclaim 边界；能力 DISABLED 矩阵

## 路径

`openspec/changes/v15011-bugfix-batch/`
