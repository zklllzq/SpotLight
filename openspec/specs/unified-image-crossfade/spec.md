# unified-image-crossfade

## Purpose

Alpha crossfade for static remote images loaded via `UnifiedImage`; GIF/animated content excluded.

## Requirements

### Requirement: Static remote images crossfade on upgrade

Static remote images MUST transition with alpha crossfade when upgrading from placeholder, thumbnail, preview, or cache-miss state to the final decoded bitmap.

#### Scenario: Article body preview to HD

- **WHEN** an article static image block displays a preview then loads a higher-resolution decode
- **THEN** the transition MUST use alpha animation without a visible hard flash

#### Scenario: Feed cover network to cached bitmap

- **WHEN** a feed card cover transitions from logo/placeholder to downloaded or DataStore-backed bitmap
- **THEN** the transition MUST use alpha crossfade

#### Scenario: Video poster load

- **WHEN** `UnifiedImage` displays a remote video poster or player cover
- **THEN** successful decode MUST crossfade from loading/placeholder state when `crossfadeDurationMs > 0`

#### Scenario: GIF excluded

- **WHEN** content is rendered with `UnifiedAnimatedImage` or animated GIF
- **THEN** crossfade requirements MUST NOT apply and animation behavior MUST remain unchanged

### Requirement: HDR 图片全屏切窗口 colorMode + Gainmap 保留

全屏图片屏 SHALL 检测 `Bitmap.hasGainmap()`，有 gainmap 且 HDR 开关开且设备 capable 时切 `window.colorMode = COLOR_MODE_HDR`，退出切回 `COLOR_MODE_DEFAULT`。Coil 解码 SHALL 保留 Gainmap：HDR 源（heic/avif/jpeg_r/有 gainmap）禁用 `RGB_565` 降级，避免 `toBitmap().copy()` 丢 gainmap，保留原始 Bitmap。`ImageCacheMime` SHALL 扩展 heic/avif/jpeg_r MIME 嗅探。

#### Scenario: 全屏 Ultra HDR 图片切窗口 HDR

- **WHEN** 用户全屏打开带 gainmap 的图片且 HDR 开关开且设备 capable
- **THEN** 窗口 SHALL 切 `COLOR_MODE_HDR`，图片按 HDR 显示

#### Scenario: HDR 源禁用 RGB_565

- **WHEN** Coil 加载 HDR 源图片（heic/avif/jpeg_r/有 gainmap）
- **THEN** `isLikelyOpaqueImageFormat` SHALL 返回 false，禁用 `RGB_565` 降级

#### Scenario: 退出全屏切回 SDR

- **WHEN** 用户退出全屏图片屏
- **THEN** 窗口 SHALL 切回 `COLOR_MODE_DEFAULT`

#### Scenario: HDR 开关关时不切窗口

- **WHEN** HDR 开关关且全屏打开 Ultra HDR 图片
- **THEN** 窗口 SHALL 不切 `COLOR_MODE_HDR`，图片按 SDR 显示

### Requirement: Live frame changes follow still/GIF crossfade rules

Cover, playing, last-frame, and release-to-cover transitions for Live Photo MUST follow `unified-image-crossfade` rules for still vs animated content. The system MUST NOT flash an unrelated crossfade on Cached article stills or skip GIF exclusions.

#### Scenario: Release returns to cover without flash

- **WHEN** the user releases after Live playback
- **THEN** the cover frame MUST return without a full-image static crossfade flash on cached article stills
