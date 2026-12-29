# Memory Candidates — v14709-local-hdr-display-arch

> Phase 1–6 增量采集；Phase 7 合并。单行格式见 reference/project-memory.md。

- [实现陷阱] 掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 FastEffects；须可见期周期覆写 + hide 前再覆写对称 motion | scene: unified-panel-symmetric-motion | source: Phase5 遮罩收起回归 | confidence: high
- [实现陷阱] 本机 ImageReader 不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 SurfaceView.setDesiredHdrHeadroom + GLES/AGSL 输出 peak>1，禁依赖 lockHardwareCanvas 的 8bit Paint | scene: per-layer-hdr-gles | source: Phase5 POC | confidence: high
- [测试与验证] HDR POC 须用 debug 设置页 HdrVerificationActivity 内嵌样本，勿依赖资讯流偶发 HDR 资源 | scene: hdr-verification-debug | source: Phase5 POC | confidence: high
