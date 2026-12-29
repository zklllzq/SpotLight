## ADDED Requirements

### Requirement: Cached article media shows without viewport spinner

资讯内容页图片与视频封面，若已按 `ImageCacheRepository` 判定为 Cached，MUST 在进入可视区之前或划入时立即显示，MUST NOT 等到划入可视区才转圈加载。Cached 路径 MUST 可在列表滑动中显示（绕过仅-idle 才 decode 的门控）。FirstLoad MUST 仍可 defer。相对本版本改动前基线，滑动掉帧 MUST NOT 更差。进入/退出文章动画流畅性 MUST NOT 变差。Cached 直出 MUST 无 static crossfade（mem-002）。实现 MUST 走 `ArticleImageBlockContent` 统一入口（mem-031）。系统 MUST NOT 为加速显示降 glass/形变（mem-076）。

#### Scenario: Cached image visible while scrolling

- **WHEN** 正文图片 URL 在 ImageCacheRepository 中已 Cached 且用户正在上下滑动
- **THEN** 该块 MUST 显示已缓存内容
- **AND** MUST NOT 仅因尚未停滑或尚未进入视口而展示转圈

#### Scenario: First load may still defer

- **WHEN** 图片尚未 Cached
- **THEN** 系统 MAY 推迟 decode 以护滚动
- **AND** 进入视口后的首次加载行为 MUST 仍可用 loading 指示
