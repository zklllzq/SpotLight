---
type: Implementation Retrospective
title: Implementation — v15007-landscape-left-island
description: Phase artifact (implementation-retrospective.md) for change v15007-landscape-left-island.
tags: [req-to-deliver, implementation, phase-5, v15007-landscape-left-island]
timestamp: 2026-11-23T17:25:41Z
change: v15007-landscape-left-island
---
# Implementation Retrospective

## Bug 修复链

- 第一版竖岛不是竖屏底岛：自建了一列 TAB。改为 `UnifiedBottomCapsuleBar(trackVertical = true)`，复用竖屏底岛的玻璃、兄弟采样、滑块和光晕。
- 选中滑块里和格子里各有一份图标文字，避让摄像头时两份错开，出现两套字。改为只在本格内挪，滑块采样同一份；矮横屏不避让。
- 顶板渐隐终点落在岛的水平中线而不是右缘；8dp 渐隐不够柔和。按用户要求改为不留过渡带的硬镂空，镂空跟随岛和播放器的按压形变（遮挡在形变层之内上报，按窗口跨度算 X/Y 缩放）。
- 换 TAB 时伸进左栏的筛选行被裁掉、到位才出现。只放开裁切轮廓无效：半透明时渲染层按图层自身边界开离屏缓冲。改为让承载透明度的那一层本身向 start 伸出左栏宽，缩放留在内层。
- 命令行点设置行和查看更多，来回多轮仍点空。现象：行不在树上就放弃、方向每滑一截就改、横屏底部点击被系统吃掉、卡片中心埋在顶栏就被判成不能点。根因：点的是猜出来的位置，不是这一行露出来的那一块。勿再犯：先看命中框和真正挡住它的顶栏、侧栏、系统手势带，再决定点哪里、往哪甩。
- 刷新 baseline 后，封面预热和来源 logo 的启动规则比 11 月 22 日少了。现象：代码没改，启动段却没了。根因：一次冷启动没跑到的方法会被整段刷掉。勿再犯：方法还在这次正式包里就保留上一份启动规则；封面预热、来源 logo、着色器缓存这三类从启动段消失时，写回和安装都要停。

## 组件回归风险

- `fluxPadParentTravel` 新增 `underNavigationRail` 分支：只有横屏父栏伸进左栏时走三层写法，其它调用保持原单层。
- `UnifiedBottomCapsuleBar.content` 改为有默认空实现：竖向分支本就不调用它，横向调用方不受影响。
- 删掉 `LiquidGlassSolutionCStyle.NavigationRail` 后，`liquidGlassBackdropEffect` 的「侧栏 / 顶栏不开 lens」只剩顶栏一项。

## 反复修改与试错

- 用户否决过、不得再做：8dp 及更宽的渐隐、去掉筛选行伸进左栏、假底板、按槽位整体挪开躲摄像头、为裁切改边距或行高。

## 最终行为

- 横屏左栏是竖向底岛，贴底离底边 32dp，播放器在岛上方，岛不让位。
- 选项图标文字在本格内避让摄像头，竖向可用高度低于 480dp 不避让。
- 父栏顶板实心铺到屏幕左边缘，只在岛和播放器形状上 1 像素抗锯齿硬镂空，跟随按压形变。
- 换 TAB 时伸进左栏的筛选行、列表、顶板随换栏动画移动和淡入淡出，不被裁剪。
- 不新增采样层与高动态层；遮罩着色器在 `ui/unified/`、经 `UnifiedRuntimeShaderCache` 复用。
