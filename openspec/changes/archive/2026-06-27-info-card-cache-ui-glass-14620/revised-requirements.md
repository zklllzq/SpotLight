---
type: Revised Requirements
title: Revised Requirements — info-card-cache-ui-glass-14620
description: STOP_2 revise-req 合并用户澄清与 critic 决策。
tags: [req-to-deliver, revised-requirements, phase-2]
timestamp: 2026-06-27T14:00:00+08:00
change: info-card-cache-ui-glass-14620
version: 1.4.6.20
---

# 修订需求 — v1.4.6.20

## 范围

**四条需求全部为 P0**，同版本 1.4.6.20 交付。req3（图片 alpha）、req4（TopBar 毛玻璃）在 **API 31+** 生效；API&lt;31 维持现有行为（TopBar 纯色；图片过渡按可实现降级）。

---

## Req1 — 资讯卡片统一数据源 + 全局缓存

### 必须

- 所有资讯卡片入口共用 **同一 `FeedCard` + `FeedItem` 模型**（标题、封面 URL、元数据）。
- 封面/图片持久化走 **单一 `ImageCacheRepository` / DataStore**；一处联网写入后，其它入口直接复用。
- 配置 **导入/导出** 后行为与未迁移一致（import 后须刷新 Coordinator + Coil 状态，见 Req1-C3）。
- **封面超时 → logo 兜底** 后：同位置或其它位置再次展示时 **后台可重试**（可见 + 指数退避）；logo 展示期间 **不矛盾**「一处缓存」— 允许后台拉取，成功则全局 `notifyCoverAvailable`。
- **连续重试仍失败 → 永久 logo**（直至用户手动下拉刷新资讯列表或该 URL 在 feed 刷新时被 bump）。

### Coil vs DataStore（权威定义）

应用里图片存 **两层**：

| 层 | 是什么 | 会被谁清掉 |
|----|--------|------------|
| **Coil 缓存** | 给界面快速显示的「展示缓存」 | 系统省内存、用户清缓存、App 内清理工具 |
| **DataStore / 磁盘文件** | 你导出配置里带的「持久图库」 | 仅数据清理 / 导入覆盖 / 过期策略 |

**「算不算已缓存」**：以 **DataStore（ImageCacheRepository）为准**。  
若 DataStore 里仍有该 URL 的图，即使用户或系统清掉了 Coil，也 **不得再联网重下** — 应从 DataStore 灌回 Coil 再显示。  
（仅「封面超时重试」场景允许在 logo 期间再次走网络。）

---

## Req2 — UnifiedDialog 内容区渐隐

- 仅当内容 **超出可视高度、需要上下滑动** 时，上下边缘显示渐隐（对齐 `VerticalScrollWithFadeEdge` 溢出逻辑）。
- 短内容不滚动 → **无渐隐**。
- 键盘弹起导致 scroll 变化 → fade 随 scroll 状态自然更新（accept-risk）。

---

## Req3 — 图片 thumb→full / 无闪变 alpha 过渡

### 范围（propose 前必须写清验收）

| 场景 | 验收 |
|------|------|
| **文章正文静态图** | preview → HD：alpha 叠化，无硬闪 |
| **资讯卡片封面** | 无独立 HD 档时：**网络加载 → 本地/DataStore 命中** 须 alpha 过渡，非 thumb→HD |
| **视频块 / 播放器封面** | `UnifiedImage` 加载成功态 crossfade |
| **GIF / UnifiedAnimatedImage** | **排除** crossfade（保持动画，不做静图叠化） |

API 31+ 完整实现；低版本在 propose/design 定义可行降级（不得 crash）。

---

## Req4 — UnifiedTopBar 毛玻璃

- **API 31+**：TopBar 背景板为 **半透明 + 组件自身高斯模糊材质**（非 backdrop 模糊背后页面）。
- **API &lt;31**：**维持当前纯色** `primaryContainer`，不做半透明。
- 同版本 ship；接受 API 间视觉差异（accept-risk）。

---

## Req1 延伸 — 标题等元数据（C10 · must-fix-before-propose）

- 探索结论：各入口均传 **`FeedItem`** 进 `FeedCard`；标题/摘要来自同一模型字段。
- 本 change **验收**：任意两入口展示同一 `FeedItem.id` 时，标题/封面 URL/已缓存封面像素一致；不得各 Screen 自行 duplicate 拉取或 alternate 字段源。

---

## 遗留进 Phase 3 design（defer-to-prd）

- **C1** 退避参数：首间隔、倍率、上限、「永久 logo」前最大重试轮次
- **C4** Coil 键统一 / migration 策略
- **C5** TopBar scrim 色值、`backgroundColor` override 与 glass 叠加规则
