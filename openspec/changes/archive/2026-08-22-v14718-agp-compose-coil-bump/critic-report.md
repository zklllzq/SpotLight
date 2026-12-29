---
type: Review Report
title: Critic — v14718-agp-compose-coil-bump
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-08-22T02:25:00+08:00
change: v14718-agp-compose-coil-bump
---

# 需求挑战报告：v14718-agp-compose-coil-bump

## 核心假设（需验证）

- **「升 BOM/AGP 后玻璃栈行为不变」**：Compose 1.10→1.12 跨度下，Haze/Backdrop/按压形变/跨 VRI 采样是否仍等价？缺「升前升后」对照证据时，P0 回归清单是否够？
- **「KGP 2.4.10 + AGP 9.3.1 可交付」**：已选 `keep-2410-accept-out-of-matrix`。假设是「超出完整支持表仍能稳定发版」。若不成立（硬编译失败 / 诡异运行时），本 change 的价值主张是否只剩「半套工具链」？
- **「align-force-to-bom 一定消解 R 冲突」**：假设强制对齐 activity-compose 后不再出现 duplicate R。若 BOM 内多条 activity 传递线仍分叉，问题是否被低估？
- **「用户要的是可安装的 1.4.7.18，不是体验跃迁」**：工具链升级本身无用户可见收益；若回归导致玻璃/图片回退，净价值是否为负？
- **「macrobenchmark 挂了不影响主交付」**：`try-keep-alpha07` 假设主 APK 绿即可。若 CI/发布脚本默认跑 profile 任务，是否会在无人注意时卡住整条流水线？

## 缺失场景

- **编译失败回滚边界**：AGP/Gradle 升了一半、BOM 未升——分支是否允许「半成品」状态？谁判定 abort？
- **Coil 3.5 缓存/解码差异**：正文图、GIF、SVG exclude、视频帧封面在磁盘缓存命中率变化时，用户侧「已缓存」语义（mem-005）是否被 silently 破坏？
- **方案 B vs C 双路径**：仅测一种玻璃后端是否漏掉另一路径的 Snapshot/重组回归？
- **Release minify / R8**：当前探索偏 debug；AGP 9.3 + 新 Compose 在 release shrink 下是否另有崩溃面？
- **文档读者场景**：UPGRADE 只写版本号、不写「KGP 超出完整支持表」风险——后续维护者是否踩坑？
- **无网/弱网首次装包后**：依赖解析/Gradle 下载失败时的开发者场景未写。

## 优先级疑问

- **整包一次升（AGP+Gradle+BOM+Coil+版本）标 P0** 是否把「归因难度」低估了？拆成两批是否更可验证？
- **Haze/Backdrop 明确不升** 是否反而制造「半新 Compose + 旧玻璃库」组合风险——该组合是否该升为显式 P0 风险，而不是范围外一句带过？
- **versionCode 14718** 与工具链绑定是否必要？能否「先绿构建再 bump 版本」以免失败构建污染版本号叙事？

## 用户故事矛盾

- **「独立分支不影响 main」** vs **「要尽快用上 Compose 1.12 / 官方最新 BOM」**：若矩阵不兼容导致长期开岔，与「可合并的小工具链 change」故事是否冲突？
- **「不改液态玻璃语义」** vs **「Compose 大跨度升级」**：行为不变是目标，但实现层必然触达重组/绘制；故事写「无 UI」是否让验收误以为零视觉风险？
- **「保持 KGP 2.4.10」** vs **「追求 AGP 9.3.1 官方配套」**：同时成立时，对外文档如何自洽？

## 待解决清单（可写入 PRD 遗留）

- [ ] STOP2：超出 KGP 完整支持表发版，可接受的失败形态是什么（仅编译红 / 含运行时红）？
- [ ] STOP2：玻璃回归范围是否强制 B+C 双后端 + 四件套单测 + 真机，缺一不可？
- [ ] STOP2：activity-compose 对齐 BOM 后若仍 duplicate R，范围是「继续修 force」还是「扩大排查 lifecycle」？
- [ ] STOP2：Release/R8 是否纳入本 change 必验，还是可 defer？
- [ ] STOP2：UPGRADE 是否必须写明「KGP 2.4.10 × AGP 9.3.1 超出完整支持表」？
- [ ] STOP2：一次升 vs 拆批——是否在立项前锁定？

## 记忆回归检查

| id | 是否可能再犯 | 建议处置（待 Ask） |
|----|--------------|-------------------|
| mem-076 / mem-087 | Compose 卡顿时用关 Haze/tint-only/拆形变「修」 | must-fix-before-propose 或 accept-risk（若门禁写死禁降级） |
| mem-003 / mem-092 | 升 Compose 后误用 Haze 冒充 C / 后端策略漂移 | must-fix-before-propose |
| mem-005 | Coil bump 破坏「Repository 权威已缓存」 | defer-to-prd 或 must-fix |
| mem-083 | UPGRADE 薄摘要、不写 KGP 矩阵风险 | must-fix-before-propose |
| mem-056 | 只改 toml 不跑/不更新相关单测 | must-fix-before-propose |
| mem-004 / mem-077 | 借「Compose 裁切」改 chip/弹窗尺寸 | accept-risk（范围已声明不改 layout）需门禁确认 |
| mem-042 | 构建失败后整文件 restore | must-fix-before-propose（分支策略） |
