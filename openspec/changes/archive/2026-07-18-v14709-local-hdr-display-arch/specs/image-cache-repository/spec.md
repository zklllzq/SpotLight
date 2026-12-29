## ADDED Requirements

### Requirement: HDR 图片原字节保留 Gainmap 元数据

`ImageCacheRepository` 持久化 SHALL 继续按原字节流保存（不转码），确保 Ultra HDR JPEG / HEIC / AVIF 等 HDR 源的 gainmap 元数据在缓存字节中保留。展示层再解码时 SHALL 走 HDR 感知路径（保留 `Bitmap.hasGainmap()`），不因 `toBitmap().copy()` 丢 gainmap。缓存层行为不改（仍原字节），仅展示层 HDR 感知。

#### Scenario: Ultra HDR JPEG 缓存保留 gainmap 字节

- **WHEN** Ultra HDR JPEG 经 `ImageCacheWriter.persistFromCoilDisk` 持久化
- **THEN** 缓存文件 SHALL 保留原字节（含 gainmap MPF 条目），不二次压缩

#### Scenario: 缓存再解码保留 gainmap

- **WHEN** 从 Repository 缓存读取 Ultra HDR JPEG 并经 Coil 再解码
- **THEN** 解码后 `Bitmap.hasGainmap()` SHALL 为 true（HDR 感知路径，不丢 gainmap）
