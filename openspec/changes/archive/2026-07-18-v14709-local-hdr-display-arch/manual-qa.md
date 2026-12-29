# Manual QA — v14709-local-hdr-display-arch

> 包名：`com.xmankevin.lightspot.debug` · 目标版本：`1.4.7.09-debug`（versionCode 14709）  
> 入口：设置 → 更多设置 →「HDR 验证（Debug）」；以及正文资讯路径。  
> memory 对照：mem-043/048（debug 包名）、mem-053（hero 形变）、mem-098（ANR 四册）、mem-015（面板手势）。

| # | 场景 | 步骤 | 期望 | 证据 | 状态 |
|---|------|------|------|------|------|
| 1 | 3.4 主窗回 SDR | 日常浏览首页/文章；系统截图一张 | 界面亮度正常、无明显整屏 dim；截图不过曝发白 | | pass |
| 2 | 4.6 全屏 HDR 视频 | HDR 验证页或正文 → 全屏播 HDR 视频 → 退出 | 全屏有 HDR 高光；退出回主窗 SDR 亮度正常 | | pass |
| 3 | 5.9 内联 HDR 视频 | 正文含直链视频块（HDR 源）滚动播放 | 内联有 HDR 或可感知高光；快速滚动无 ANR/卡死 | | pass |
| 4 | 6.5 全屏 Ultra HDR 图 + hero | 点 Ultra HDR 图进全屏 → 退出；画廊 HDR/SDR 混排翻页 | 全屏有 HDR 高光；hero 进出容器形变正常（mem-053）；无擅自黑遮罩淡出 | | pass |
| 5 | 7.9 正文内联 Ultra HDR 图 | 正文内联 HDR 图滚动 | 局部 HDR 高光；滚动流畅 | | pass |
| 6 | 8.6 按压光晕 HDR vs SDR | 开关开：按压按钮/标签；再关 HDR 显示对比 | 开：局部 HDR 光晕；关：回落 SDR；无 ANR | | pass |
| 7 | HDR 开关总门控 | 设置关「HDR 显示」后重复 2–6 | 全部回落 SDR | | pass |
| 8 | 非 capable 置灰（若设备不支持） | 设置页看 HDR 卡片 | 开关禁用 +「本设备不支持 HDR 显示」 | | pass / N/A |
| 9 | **面板纳入**：遮罩收起动画 | 打开任意统一面板 → 点背后遮罩收起 | 与拉起同向、约 380ms，非过快 FastEffects | | pass |
| 10 | **面板纳入**：掉帧/标题拖拽 | 面板展开后拖标题栏（非按钮）收起；观察滚动 | 跟手可接受、无明显掉帧；正文滚动不误收起（mem-015） | | pass |
| 11 | ANR 视觉铁律抽检 | 按压 Tag/按钮；开液态玻璃 | 形变/回弹/blur 仍在，无 tint-only（mem-098） | | pass |

> **安装证据**：`com.xmankevin.lightspot.debug` · `versionName=1.4.7.09-debug` · `versionCode=14709` · `lastUpdateTime=2026-07-18 18:04:06`（设备 PMA120）。  
> **回归单测**：HDR 套件（DataStore/Export/Gate/VideoFullscreen/ImageFullscreen/Layer/Detector）+ ANR 四册 + DialogWidth + UnifiedPanelSheetMotion → BUILD SUCCESSFUL（2026-07-18 Phase 6 入口）。
