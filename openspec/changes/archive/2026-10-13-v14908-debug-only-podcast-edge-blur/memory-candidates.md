# Memory Candidates

- [实现陷阱] 退后台无条件 force 挂 1 像素悬浮窗，且「已武装」单独就能让窗留着；全空必须收，等待缓存或仍有余量时必须留 | scene: keepalive-overlay-idle | source: Phase1 | confidence: high
- [实现陷阱] 推理前台服务在车道不可见时用「推理任务进行中」占位 startForeground，会被提升成没有任务的流体云 | scene: orphan-inference-live-update | source: Phase1 | confidence: high
- [实现陷阱] 贴边模糊变淡：Kyant 把外扩圈录进位图内部，TileMode.Mirror 填不到；屏上 offset 垫条会画过分栏线；页面底色垫在半透明材质下会染色。只在效果位图里、且只对 LayerBackdrop 垫本栏底色。流动色底要在同一次采样里外扩，不能垫一圈固定色 | scene: glass-edge-blur-bitmap-pad | source: Phase5 | confidence: high
- [实现陷阱] Compose 1.12 `localToWindow` / `positionInRoot()` 读到根偏移缓存，不含布局阶段负偏移（列表 / 分页伸进侧栏带的 `place(-侧栏宽)`）；窗口 HDR 光晕、HDR 玻璃采样槽等树外渲染层必须用 `localPositionOf` 逐层换算 | scene: out-of-tree-coords-chain | source: Phase5 | confidence: high
- [测试与验证] 调试包问题先拉设备上的会话落盘日志 `run-as com.xmankevin.lightspot.debug files/debug_session_logs`，不要只看 logcat；卡顿先抓 perfetto 分清主线程 / 渲染线程 / GPU | scene: debug-session-disk-log-first | source: Phase5 | confidence: high
- [实现陷阱] 竖屏全屏页背景常动时，被整屏盖住的已选 TAB 必须只停画（不卸树），否则每帧仍遍历绘制整页；文章 / 面板 / 弹窗录首页快照期间不得停画 | scene: fullscreen-overlay-skip-draw-under | source: Phase5 | confidence: high
- [实现陷阱] 全屏上一首/下一首在播放器没装着当前条目时，必须改壳层「展开中的播客」，不能只改播放器队列，也不能记在某一个横屏或竖屏宿主里 | scene: podcast-fullscreen-skip-shell-entry | source: Phase5 | confidence: high
