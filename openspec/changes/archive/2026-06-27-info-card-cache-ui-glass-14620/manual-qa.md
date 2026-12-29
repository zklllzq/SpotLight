# manual-qa — info-card-cache-ui-glass-14620

设备：至少一台 API 31+、一台 API ≤30（或模拟器）。构建：`./gradlew :app:installDebug`

## 1. Feed 封面 DataStore 命中（无重复下载）

- [x] 打开首页，等待若干封面加载完成
- [x] 系统设置 → 应用 → LightSpot → 清除缓存（保留数据）
- [x] 回到首页：已缓存封面仍显示，弱网下无批量重新下载

## 2. 封面 logo 退避重试

- [x] 弱网 / 断网条件下刷新 feed，观察部分卡片显示来源 logo
- [x] 恢复网络并保持卡片在视口内：数分钟内 logo 可恢复为封面（非永久 stuck）

## 3. 永久 logo + feed 刷新恢复

- [x] 对同一 URL 连续失败至永久 logo（或模拟 MAX 失败）
- [x] 下拉刷新 feed：该 URL 重新尝试加载

## 4. 配置导入封面一致

- [x] 设备 A 导出个人配置（含已缓存封面）
- [x] 设备 B 导入：相同资讯封面与 A 一致，无需重新下载

## 5. 文章静态图 crossfade

- [x] 打开含大图的文章（非 GIF）
- [x] 预览图 → HD 层切换无硬切闪变（约 280ms 淡入）

## 6. Feed 封面 / 视频 poster crossfade

- [x] 首页封面首次加载：placeholder/logo → 封面有淡入
- [x] 文章内视频块 poster 加载有淡入

## 7. UnifiedDialog 长内容渐隐

- [x] 打开长文案 Dialog（如 RSS 编辑、多行设置）：上下可滚动时出现 16dp 渐隐
- [x] 短 Dialog（单行确认）：无渐隐遮罩

## 8. UnifiedTopBar 毛玻璃

- [x] API 31+：首页 / 文章顶栏为半透明毛玻璃
- [x] API ≤30：顶栏仍为纯色 primaryContainer，无半透明

**签署**：STOP_6 `user-verified-ok` · 2026-06-28
