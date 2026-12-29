## ADDED Requirements

### Requirement: 正文内联 HDR 图片局部 HDR 渲染

正文 `ArticleImageBlockContent` SHALL 对 HDR 源（`hasGainmap()` / HDR colorSpace / heic/avif/jpeg_r 格式）走 `HdrImageSurfaceView` 局部 HDR 渲染路径，SDR 源走原 Compose Image。HDR 分支 SHALL 在 `ArticleImageBlockContent` 统一入口内（mem-031），不分叉 `ImageBlockView`。HDR 渲染受 HDR 显示总开关与 `HdrCapabilitiesRepository` 双层门控，关闭或不 capable 则降级 SDR Compose Image。

#### Scenario: 正文内联 Ultra HDR 图片按 HDR 显示

- **WHEN** 文章正文 `ArticleImageBlockContent` 渲染 Ultra HDR 图片且 HDR 开关开且设备 HDR capable 且 API >= 34
- **THEN** SHALL 渲染 `HdrImageSurfaceView`，图片按 HDR 显示 gainmap

#### Scenario: HDR 开关关时正文内联 HDR 图片降级 SDR

- **WHEN** HDR 开关关且正文出现 Ultra HDR 图片
- **THEN** `ArticleImageBlockContent` SHALL 走原 Compose Image SDR 路径，gainmap 不应用

### Requirement: 正文内联 HDR 视频 SurfaceView + per-layer HDR

`VideoBlockView` 内联视频 SHALL 改用 SurfaceView 载体，通过 `HdrLayerController` 调 per-layer HDR API（主窗口保持 SDR）。ExoPlayer 通过 `Format.colorInfo` 检测 HDR 决定是否启用 per-layer HDR。叠层（封面 crossfade/缓冲/error 蒙层）SHALL 重构以适配 SurfaceView 打洞。受 HDR 显示总开关门控。

#### Scenario: 内联 HDR 视频走 per-layer HDR

- **WHEN** `VideoBlockView` 内联播放 HDR 视频且 HDR 开关开且设备 capable
- **THEN** SHALL 用 SurfaceView + per-layer HDR，主窗口 SDR

#### Scenario: 内联 SDR 视频不调 per-layer HDR

- **WHEN** 内联播放 SDR 视频
- **THEN** SHALL 不调 per-layer HDR API，按 SDR 显示
