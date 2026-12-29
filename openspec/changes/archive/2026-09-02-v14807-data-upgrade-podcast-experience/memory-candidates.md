# Memory Candidates

- **candidate** · 2026-09-02 · high · pitfalls
  - scene: `opencl-warmup-must-not-write-inference-history`
  - 预编译/warmup 完成禁止把 JNI 残留 MNN 指标写入 `InferenceTaskHistoryDataStore`；解析失败禁止写成空表覆盖。
  - 与 mem-207（wipe 计数器）相邻但不是同一 scene；Phase 7 晋升前若冲突须 Ask（mem-181）。

- **candidate** · 2026-09-02 · high · pitfalls
  - scene: `home-tab-offscreen-skip-draw-keep-alive`
  - 资讯 TAB 访问后须 keepAlive；完全离屏 skip-draw。禁止为少采玻璃卸树，也禁止关 Backdrop/形变（mem-076）。

- **candidate** · 2026-09-02 · high · pitfalls
  - scene: `feed-ui-ahead-of-stale-snapshot`
  - 首页内存列表已有、warmup/磁盘快照没有的 link 时，禁止 `loadFromCacheOnly` / 延后 flush 整表替换。启动自动刷新须与手动刷新共用 Job，点刷新能取消自动刷新。

- **candidate** · 2026-09-02 · high · pitfalls
  - scene: `podcast-bgm-full-remainder-loop-xfade`
  - 分类 BGM 从源曲 8 秒起到渐隐前整段循环回 8 秒；循环接点在文件末尾对开头做约 0.35 秒等功率交叉。禁止再短裁 4/8 小节 groove；禁止把开头和自己交叉冒充淡化。

- **candidate** · 2026-09-02 · high · pitfalls
  - scene: `podcast-auto-continue-pause-at-end`
  - 播客 `pauseAtEndOfMediaItems` 曲尾拦截后，自动续播须认 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，不得再要求 transport 仍显示正在播放。禁止关掉曲尾暂停来「顺便连播」。


