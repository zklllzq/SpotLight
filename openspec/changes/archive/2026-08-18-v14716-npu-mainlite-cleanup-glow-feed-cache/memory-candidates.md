# Memory candidates — v14716-npu-mainlite-cleanup-glow-feed-cache

- [架构锚点] 端侧推理同一时刻只能有一个**正在运行**；排队中、已暂停可以有其他端侧任务 | scene: on-device-single-running | source: Phase3 STOP_2 T10 用户澄清 | confidence: high
- [用户强调] 拆 NPU 不得影响 CPU/OpenCL/Main 任何逻辑 | scene: npu-removal-orthogonal | source: Phase1 需求原文 | confidence: high
- [用户强调] 普通点击光晕消散须保持改前 640ms + 2.2 淡入；禁止为修切 TAB 全局改短/改硬 | scene: glow-release-keep-feel | source: Phase5 真机否决全局 240ms | confidence: high
- [边界与禁区] 禁止首次手势走 SDR、禁止按满光晕等 HDR、禁止竖屏空闲预热满屏 glow GL | scene: glow-no-sdr-hold-warmup | source: Phase5 用户反复否决 | confidence: high
- [实现陷阱] Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；消散须 withFrameNanos 且单帧最多吃 16ms | scene: glow-release-frame-cap | source: Phase5 闪退+切 TAB hitch | confidence: high
- [用户强调] 首次切 TAB 快散是横竖屏/父子级同一问题，禁止当成仅竖屏 | scene: glow-first-tab-all-orient | source: Phase5 用户纠正 | confidence: high
