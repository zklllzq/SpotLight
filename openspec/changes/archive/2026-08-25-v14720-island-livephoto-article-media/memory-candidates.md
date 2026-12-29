# Memory Candidates — v14720（全量）

> Phase 7 补全。正式条目见 `openspec/project-memory.md` **mem-156–mem-187** 与 `SESSION_MEMORY_FULL.md`。

## 边界与禁区

- [边界] 岛与外条/隐藏层须兄弟层；禁岛做 layerBackdrop 子节点 | scene: bottom-island-sibling-layers
- [边界] 外条禁 PanelHost/OuterTransform | scene: bottom-outer-bar-no-panel-host
- [边界] 方案 C 岛禁 Haze 冒充 | scene: bottom-island-no-haze-as-c
- [边界] Live+HDR 同时可开；禁静默降级 | scene: live-hdr-coexist-no-degrade
- [边界] 视频永不 HDR 角标 | scene: video-never-hdr-badge

## 用户强调 / 流程

- [用户强调] Phase 7 须整段会话详细写入 memory+OKF；禁只搬 candidates | scene: req-deliver-phase7-full-session-memory
- [用户强调] memory 与既有 mem 矛盾须 Ask 用户 | scene: memory-conflict-ask-user
- [用户强调] QA 合同以 STOP_1 收窄范围为准 | scene: scope-qa-contract-stop1
- [流程] 四项缺一不得 bump 版本 | scene: four-pillar-version-gate
- [流程] 回归单测锁须有对应 memory | scene: regression-guard-needs-memory

## 架构锚点

- [架构] Kyant backdrop 不含导航岛组件 | scene: kyant-backdrop-not-island-widget
- [架构] 底栏岛 CombinedBackdrop 三层栈 | scene: bottom-capsule-island-stack

## 实现陷阱

- [实现陷阱] 表 gallery walk TableBlock | scene: article-table-gallery-walk
- [实现陷阱] Live/HDR 原始字节 | scene: article-media-original-bytes
- [实现陷阱] 光晕 defer releaseAnimProgress=0 | scene: glow-release-defer-progress
- [实现陷阱] 滑条轨道禁自采样 | scene: catalog-slider-no-self-backdrop
- [实现陷阱] HDR 角标/解码分文件 | scene: hdr-badge-decode-split
- [实现陷阱] 岛 Catalog 拖动跟手 | scene: bottom-island-catalog-drag
- [实现陷阱] 按钮禁 InteractiveHighlight | scene: catalog-no-interactive-highlight
- [实现陷阱] Catalog 禁 iOS 绿/滑条蓝 | scene: catalog-theme-primary-not-ios
- [实现陷阱] HDR glass 禁冻 slots | scene: hdr-glass-no-freeze-slots
- [实现陷阱] HDR Surface 仅 host 滚动 | scene: hdr-surface-host-scroll-not-global
- [实现陷阱] ListScrollSession 引用计数 | scene: list-scroll-refcount
- [实现陷阱] Live cover 与 HDR Surface 分离 | scene: live-cover-hdr-surface-split
- [实现陷阱] 单击 gallery 长按 Live | scene: article-tap-gallery-long-press-live
- [实现陷阱] 角标 8dp 图内裁切 | scene: media-badge-8dp-clip-in-image
- [实现陷阱] 预览恒 URL | scene: article-preview-always-url
- [实现陷阱] showPress 仅 fingerDown | scene: show-press-finger-down-only
- [实现陷阱] 岛光晕禁缩小露邻项 | scene: island-glow-no-shrink-for-neighbors
- [实现陷阱] Live crossfade mem-002 | scene: live-crossfade-mem002

## 测试与验证

- [验证] Live debug 内嵌样本 | scene: live-debug-embedded-samples
- [验证] partial QA 合同 | scene: stop6-partial-qa-contract
