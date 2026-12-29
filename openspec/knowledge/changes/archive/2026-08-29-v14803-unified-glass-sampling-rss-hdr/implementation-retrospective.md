---
type: Implementation Retrospective
title: Implementation — v14803-unified-glass-sampling-rss-hdr
description: Phase artifact (implementation-retrospective.md) for change v14803-unified-glass-sampling-rss-hdr.
tags: [req-to-deliver, implementation, phase-5, v14803-unified-glass-sampling-rss-hdr]
timestamp: 2026-08-29T06:09:53Z
change: v14803-unified-glass-sampling-rss-hdr
---
# Implementation Retrospective

## Bug 修复链

- **HDR 静图角标采空**：`UnifiedCard` SkipNested 连 HDR 挖洞槽一起掐掉；实况宿主另清 SkipNested 故验证页实况正常。最终：skipNested 仍 `withHdrGlassSampleBackdrops`；`MediaCapabilityBadgeRow` 内统一清 SkipNested。勿再为角标做 portal。
- **角标 portal 两笔**：跟手延迟 / OnPreDraw 把采样与行为一起搞坏。用户要求回退。勿再把 HDR/LIVE 角标画到页源外 Host。
- **前台 Host 常驻预热**：`active=false` 仍 `rememberLayerBackdrop` 增加离屏全屏录制。用户以功耗为由回退；`active` 仍拆源。勿把「看不见关摄像机」当进页无延迟方案，也勿首页空 overlay 对外报名。

## 组件回归风险

- SkipNested 材质底（卡片按钮主题色过实）与微白渐变卡：与 HDR 槽合并正交，勿回滚 frostedChromeBarColor / GradientCardFrostedMaterialFillAlpha。
- 脚手架 Page 与 listBackdrop 不可合并（顶栏自采样）。

## 反复修改与试错

- 角标 portal → 回退 → 系统修 SkipNested+HDR 槽。
- PortraitForeground 摄像机常驻 → 用户回退。

## 最终行为

- 全局仅方案 C；无 Haze、无液态玻璃总开关。
- 卡/弹窗/面板不建嵌套 LayerBackdrop；HDR 槽仍合并进现有源。
- 菜单采当前全页源；顶栏内联 overlay，不 portal。
- 设置 L2 / 全屏播客 Host：`active` 时才挂 LayerBackdrop 并登记前台。
