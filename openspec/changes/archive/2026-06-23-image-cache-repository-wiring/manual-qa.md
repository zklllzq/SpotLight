# manual-qa — image-cache-repository-wiring

**基线**：1.4.6.16+ 补丁 | **包名**：debug `com.xmankevin.lightspot.debug` / release `com.xmankevin.lightspot`

> 本 change **无 UI 变化**；验证持久化行为与导出 parity。

## 1. Feed 列表封面

- [ ] WiFi 下打开首页，等待资讯封面加载
- [ ] 开飞行模式，回到首页同一批资讯 — 封面仍显示（已缓存 URL）
- [ ] 横竖屏切换 — 封面无异常闪烁/全灰

## 2. 文章正文远程图

- [ ] WiFi 打开含大图的文章，等待图片加载完成
- [ ] 飞行模式下重新进入同一文章 — 正文图仍可见（若基线支持离线正文图）

## 3. 配置导出

- [ ] 设置 → 导出配置（含图片缓存选项若存在）
- [ ] 确认导出成功；可选：对比导出 JSON 中 `image_cache_data` 键仍存在且非空（有缓存时）

## 4. 视频块封面（若测）

- [ ] 含视频块的文章 — 封面加载后离线再进 — 封面仍可见

## 回归

- [ ] 首页摘要/分流/列表滑动 — 无新增卡顿（本 change 不应动 Home 动画）
