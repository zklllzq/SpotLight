---
type: Explore Notes
title: v14706 backdrop liquid glass C session regressions
timestamp: 2026-07-11T00:00:00Z
tags: [req-to-deliver, explore, liquid-glass, interactive-chrome, feed]
---

# Explore Notes — 会话反复回归 / 做错 / 乱改（完整总结）

> 来源：agent transcript `bdb8c43b-…`（2026-07-09～11）+ 未提交 diff。供 Phase 7 memory 合并。

## 历史记忆核对

| 条目 | 状态 |
|------|------|
| mem-003 / mem-040（方案 C 搁置 haze-liquidglass） | **冲突** → 本会话已用 Kyant Backdrop 正式落地 C，须 supersede |
| mem-004 chip 边距铁律 | 已核对；会话中多次试图用边距/行高修裁切 → 禁止 |
| mem-050 Tag Popup | **冲突** → 须接 UnifiedInteractiveChrome，禁 Popup |
| mem-066/064 overlay dim | 已核对；跟手继续有效 |
| mem-070 interactive chrome | 已核对；Tag 曾旁路 → 反复回归 |

## 反复回归问题（按主题）

### A. 液态玻璃方案 C / 采样 / blur

1. **菜单/面板/顶栏/按钮/标签/输入栏未接线或采错源**（多轮真机打回）
2. **面板背板全白/全黑**（本地 LayerBackdrop 只采实色）
3. **顶栏状态栏上缘整条 blur 丢失**（Clamp / 无 blur padding；曾误用上扩采样源导致内容顶距被吃）
4. **贴侧栏/分割线 blur 渐隐**；曾用「顶栏画过分割线」偷修 → 用户否决
5. **方案 C 中心横向细线**：错误关 lens 去掉折射色散 → 用户怒斥后改其它修法并补回
6. **Dialog 自采样环** → RenderThread 栈溢出闪退
7. **面板拖拽期降级关玻璃** → 用户要求全程保留
8. **弹窗/面板上下渐隐与背板不融合**；曾禁 Haze / 纯色 canvas 顶 ANR → 铁律禁止
9. **方案 C 用 Haze 冒充 blur** → 禁止；B 有 Haze 时禁止 TintOnly 冒充修复
10. **菜单「透明度减弱」被理解成更透** → 语义=更不透

### B. 弹窗

1. **宽度拉满全宽** — 多次回归
2. **内容超长不可滑 / 滑出内容区框** — 多次回归
3. **FormField 按压被内容区裁切** — 多次回归
4. **背板采样错误**（竖屏/父子级）— 多次回归
5. **暗色遮罩出现/消失突兀**（丢渐变）
6. **默认撑满最大高度**

### C. Tag / 按压 chrome

1. **不接 UnifiedInteractiveChrome，另起 Popup / pressOverflow** — 上百轮仍回归
2. **按压裁切**（顶栏底边、横滑上下边、分页边界、邻接 Tag 文字）
3. **松手无回弹 / 拖 2–3 秒被强行打断**
4. **为 ANR 拆掉全部 Tag 形变位移回弹** — 严重违规
5. **按压期 tint-only 降级** — 禁止
6. **选中主题色过淡** — 多次回归
7. **横滑被 pressOverflow 改坏**
8. **侧栏禁垂直位移时误删光晕**

### D. Feed / 冷启动

1. **已拉取新资讯本轮列表不更新，第二次冷启动才出现**（bootstrap 永久优先 + defer 早标 lastLoaded）
2. **修 Feed 后冷启动分流卡半张→跳高**（restore 前空态矮高）

### E. 流程 / 文档乱改模式

1. **为 ANR/编译偷降视觉**（去 Haze、关 lens、tint-only、拆形变）
2. **改 chip 边距/行高腾裁切空间**
3. **对齐 HEAD / 整文件回退**（铁律禁止）
4. **UPGRADE 只写薄摘要，漏液态玻璃正式引入与会话大块**
5. **顶栏渐变 blur 乱调十几轮**（后定稿均匀 blur+页底色 scrim）

## 乱改代码模式（禁止再犯）

| 模式 | 正确做法 |
|------|----------|
| 关 lens 修细线 | 保留折射/色散，换修法 |
| 去 Haze / C 走 Haze 顶 ANR | `LiquidGlassBlurBackendPolicy` + 死断言 |
| Tag 用 Popup | 统一 `UnifiedInteractiveChrome` |
| 弹窗拉满宽 / 改高宽躲裁切 | 宽度铁律 + 滚动/按压解耦 |
| 顶栏越界画过分割线修 blur | 采样源铺底 / padding，不越界 |
| frostedDrawExtend 加在采样源 | 勿推内容；修 blur 核另法 |
| bootstrap 永久优先旧快照 | 优先 `warmedSnapshot` |
| defer 前写 lastLoaded | 仅真正上屏后更新 |

## 架构锚点（本会话落地）

- 方案 C = Kyant `backdrop` 2.0.0；B = Haze；分发 `LiquidGlassDispatch`
- `LiquidGlassBlurBackendPolicy`：独立 VRI B→Haze / C→Backdrop / 无源→TintOnly
- CompositionLocal：Page/TopBar/MenuSample/Overlay/Card Backdrop 分离防自采样
- Feed：`ensureFeedCacheWarmedForUi` 优先 warmed；`scheduleFeedUiDiskReconcile`
