# dark-page-background Specification

## Purpose
深色模式下，应用页面底从纯黑改为略深的灰，让子页打开时父页上的暗色遮罩能和页面底分开。全屏看图和视频页保持纯黑。

## Requirements

### Requirement: Dark page background is a step off pure black

暗色模式下，页面底 MUST 使用 `#1A1A1A`，卡片底 MUST 使用 `#2E2E2E`。两层都比纯黑更灰，卡片与页面底的亮度差 MUST 大于原先 `#1A1A1A` 对 `#121212` 的差距。亮色页面底 MUST 保持不变。

#### Scenario: Dark page is no longer pure black

- **WHEN** 用户在深色模式下看首页、设置或播客列表
- **THEN** 页面底 MUST 是 `#1A1A1A`
- **AND** 卡片 MUST 是 `#2E2E2E`

#### Scenario: Light mode unchanged

- **WHEN** 用户在亮色模式下看同一页面
- **THEN** 页面底 MUST 与改动前相同

### Requirement: Fullscreen images and video stay pure black

全屏查看图片的黑色背景 MUST 保持纯黑。视频播放器窗口底 MUST 保持纯黑。若页面底和视频页原先共用同一个颜色，视频页 MUST 单独保持纯黑，不得为了视频把页面底留在纯黑。

#### Scenario: Fullscreen image stays black

- **WHEN** 用户在深色模式下全屏查看图片
- **THEN** 看图的背景 MUST 仍是纯黑

#### Scenario: Video window stays black

- **WHEN** 用户打开视频播放
- **THEN** 播放器窗口底 MUST 仍是纯黑
