---
type: Review Report
title: Critic — v14704-unified-bugfix-image-cache-dcs
description: Phase 2 需求挑战报告（req-to-deliver）；三 plan 合并 1.4.7.04。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-06T12:30:00+08:00
change: v14704-unified-bugfix-image-cache-dcs
---

# 需求挑战报告：v14704 统一组件 BUG + 图片缓存 + DCS

> 输入：explore-notes.md · 桌面 3 plan · STOP_1 决策（all-three-in · order-bug-image-dcs · bug1 still-repro · bug2 accept-with-fallback-qa）

## 核心假设（需验证）

- **假设 A：BUG#1 根因是「缺 OverlayProvider」** — explore 已证 MainActivity 根级 Provider+Layer 存在；用户仍复现说明 plan 诊断可能错误。若 Phase 5 仍按 plan 补 Provider，可能无效且违反 mem-049（禁止 Screen 分叉 overlay）。
- **假设 B：BUG#2 改 PageContent 优先即可修复播客「+」菜单 Haze** — 未验证 Subcompose/分屏/设置子页是否回归 mem-055「PageContent 在 SubcomposeLayout 内不 blur」；accept-with-fallback-qa 把风险推到 Phase 6，但 propose 须写清验收矩阵。
- **假设 C：6 个 Compose 单测能覆盖 frosted/menu/panel 真机行为** — Haze/ModalBottomSheet/系统圆角大量依赖 Window/VRI；单测可能只锁回退链顺序，**不能**替代全 TAB manual-qa，却可能给「已绿测=已修复」错觉。
- **假设 D：Referer 双键改单键后旧缓存仍可用** — plan 删 `FeedCoverImageCacheKeys` Referer 变体；未说明已落盘 Repository 文件与 Coil 键的迁移/一次性 miss 用户感知（封面闪一下/重下）。
- **假设 E：7 天 prune「真删 Repository 单文件」不会误删仍可见内容** — 依赖 pubDate/收藏状态与 FeedCachePrunePolicy 一致；边界：收藏后取消收藏、时钟回拨、侧载导入旧数据。
- **假设 F：DCS Gateway 收编后 sidecar 指纹失效策略正确** — `ArticleBlockFingerprint` + raw 校验未定义：升级后首屏是否全量重算？大文章卡顿谁承担？
- **假设 G：三 plan 同版本不互相拖垮** — 1 change ~30+ task；假设 Phase 5 可线性落地且 Phase 6 一次验收通过，缺 rollback 粒度（单 plan 回退需整 change revert）。

## 缺失场景

- **BUG#1**：多页标签（HorizontalPager page≥2）长按；LazyColumn 快滑中长按；settings 子页 enter 动画未完成时长按；横屏双 pane 关注主题页。
- **BUG#2/#4**：Dialog/Panel 独立 VRI 内渐隐（mem-001）；overlay host 回落 frosted 时 **禁止**跨 VRI 采页内 Haze（mem-055）— plan #4 与铁律边界需 propose 写死。
- **BUG#5**：`skipPartiallyExpanded=true` 下 Material3 sheet 高度策略 — plan 承认「可能需 constraints 调整」，缺失败降级与用户可见症状定义。
- **BUG#6**：API 31+ 系统圆角读取失败/0dp 回退；折叠屏内外屏切换后面板底角是否重算。
- **图片缓存**：断网冷启动仅 Repository 有图；GIF 大图 OOM；全屏 hero 与 Repository-first 并发写；Coil disk 有、Repository 无的灌回时序；config 导出/import 后 image_cache 目录一致性。
- **DCS**：`DisplayTextKind.Raw` 误标导致时间/URL 被 CJK 规则改形；流式摘要 `StreamingDisplayText` 与 Gateway 缓存；Feed 高亮与 article span 合并方案 A 边界（code span 跨块）；删除 `ArticleInlineTypography` 后旧 sidecar 富文本 emoji 间距回退。
- **交叉**：图片 cache 改 `NativeArticleRenderer` 后 DCS 改同一文件的排版渲染 — 中间态 install 是否可测？谁 owns 回归？
- **非功能**：低内存/后台 kill 后 ImageCacheWriter 串行队列；DEBUG log 包 BuildConfig 后 Release 无 UniMenuFix 日志时的 Phase 6 证据链。

## 优先级疑问

- **6 BUG 是否全 P0？** — #1 根因未证实仍排首修；#3 可能与 v14703 二级菜单已修重叠，重复改引入 regression 理由不足。
- **图片缓存五能力 vs DCS Phase 0–1 同版本** — 用户价值：离线图 > 排版统一；DCS 动 rules + 6 条管道， propose 若不分 wave，Phase 6 失败时无法判断 blame 哪条 plan。
- **openspec display-copy-system 新建 vs 扩 image-cache spec** — DCS Phase 0 改 code-standards/unified-components 铁律，与 6 BUG 的 unified 边距铁律同文件，propose 合并编辑冲突风险高。
- **BUG#6 底角跟随系统** — 纯视觉 polish，相对 #4 渐隐纯色（功能可见）是否应同优先级？
- **Referer 单键** — 减少复杂度 vs 部分 CDN 仍要 Referer 的站点封面失败，plan 单键重试策略是否覆盖全部 feed 源？

## 用户故事矛盾

- **故事 A（可靠性）**：「已缓存封面/正文离线可看」— 图片 cache 大改 + prune 真删。
- **故事 B（存储）**：「7 天未收藏自动清理省空间」— 与 A 冲突：用户以为「看过即缓存」但 pubDate 超龄删除；UI「已缓存」文案是否仍准确（mem-005）？
- **故事 C（视觉一致）**：「Menu/Panel 毛玻璃与顶栏一致」— BUG#2/#4 改 FrostedChrome。
- **故事 D（排版正确）**：「LightSpot阅读 等 CJK 不断字」— DCS 方案 A 合并 span。
- **冲突 C vs D**：同一 NativeArticleRenderer 上既改图片加载又改 RichText 排版 — 用户验收时分不清是「图错了」还是「字错了」；Phase 6 应用例须拆分。
- **故事 E（开发纪律）**：「单测与开发同步 mem-056」— 三 plan 单测量大，与「1.4.7.04 一次交付」时间压力矛盾；为绿测改 frosted 链的历史教训（mem-055 #43）在本 change 高复现。

## 待解决清单（可写入 PRD / propose 遗留）

- [ ] BUG#1 Phase 5 前须 logcat/复现步骤锁定根因，禁止默认「补 Provider」
- [ ] BUG#2 验收矩阵：播客「+」、首页顶栏、设置分屏、文章浮层 四场景 Haze 截图/log
- [ ] BUG#4 overlay 回落链文档化：同 VRI only（mem-055）
- [ ] BUG#5 ModalBottomSheet 高度：真机失败时的 accept 标准（仍 0.75 是否算 fail）
- [ ] Referer 单键迁移：旧 Coil/Repository 键兼容或一次性 miss 说明
- [ ] 图片 prune 与「已缓存」UI 语义对齐（mem-005）
- [ ] DCS sidecar 指纹升级：首启重算策略与性能预算
- [ ] propose tasks 分 wave（P0 BUG → P1 image → P2 DCS）是否在 tasks.md 显式标注
- [ ] Phase 6 manual-qa 清单：全 TAB + 断网 + 7 天 prune 模拟（或 defer 说明）
- [ ] DCS 改 rules 须同 PR 更新 `.cursor/rules/`（mem-047）

## 记忆回归检查

| mem | 本需求再犯风险 | 建议门禁 |
|-----|----------------|----------|
| mem-001 | BUG#4 Panel/Dialog 渐隐 | must-fix-before-propose（propose 写 VRI 边界） |
| mem-004 | 6 BUG 修裁切时改 chip 边距 | must-fix-before-propose |
| mem-005 | 图片 cache +「已缓存」语义 | must-fix-before-propose |
| mem-031 | 正文 ImageBlock 分叉 | must-fix-before-propose（cache 须走统一入口） |
| mem-049 | BUG#1 补 Screen Provider | must-fix-before-propose |
| mem-051 | frosted 单管线 | accept-risk（plan 已对齐单点） |
| mem-055 | BUG#2 PageContent / #4 overlay | must-fix-before-propose（验收矩阵） |
| mem-056/057 | 大量单测 + 禁止为绿测改生产 | must-fix-before-propose |
| mem-047 | DCS 铁律写 rules | must-fix-before-propose |
| mem-045/053 | 全屏图 + cache 改 ArticleScreen | defer-to-prd（本 change 非主目标但 touch 同一 Screen） |
| mem-012/AI 系列 | 非主路径 | accept-risk |
