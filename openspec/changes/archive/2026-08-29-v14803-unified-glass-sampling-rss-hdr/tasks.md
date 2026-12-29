# Tasks: v14803-unified-glass-sampling-rss-hdr

## 1. 版本号更新

- [x] 1.1 核对当前 versionName/versionCode（1.4.8.02 / 14802）
- [x] 1.2 写入 **1.4.8.03** / **14803**
- [x] 1.3 新增/更新 `V14803VersionPinGuardTest`
- [x] 1.4 **RED** → **GREEN** → **BUILD**
- [x] 1.5 本 task 完成

## 2. GlassSample 守卫 RED

- [x] 2.1 扩展 `GlassSampleBridgeContractTest` / Session 角色锁值
- [x] 2.2 新增 TopBarPortal / MenuSampleOrigin / DialogPanelDeadZone 回归守卫（`V14803GlassSampleArchGuardTest`）
- [x] 2.3 禁止生产路径旁路 Session（源码守卫）
- [x] 2.4 **RED**（11/12 失败，符合预期）→ 本 task 完成

## 3. 全页源 + TopBar Portal GREEN

- [x] 3.1 `AdaptiveScaffold` 唯一 Page 源；`KeyTopBar` portal 接入
- [x] 3.2 deprecate `TopBarFrostedBackdropHost` 双 Backdrop（列表仍 scroll 于 backgroundContent；HDR sibling 不变）
- [x] 3.3 移除 `PodcastFullScreen` 独立 TopBar host，改用 Scaffold/foreground 源
- [x] 3.4 生产 `GlassSampleBridge` 接入 B/C resolve
- [x] 3.5 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 4. MenuSampleOrigin + Overlay 捕获

- [x] 4.1 `MenuSampleOrigin` API + TopBar/Filter 传 FromTopBar
- [x] 4.2 Tag 长按 / 设置行 FromPage；二级继承
- [x] 4.3 Dialog/Panel 打开全页捕获；内 overlay OverlayExport 角色
- [x] 4.4 Panel/Dialog 低于顶栏 + 横屏 split dead intercept
- [x] 4.5 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 5. Tint-only profiles

- [x] 5.1 `UnifiedChromeProfile` PodcastTransport → 播客卡片/全页传输钮
- [x] 5.2 DenseTag → 关注主题 + 标签面板 Large Tag + 未选中底色
- [x] 5.3 自检：按压仍 full interactive chrome（非 tint-only 降级）
- [x] 5.4 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 6. RSS P0 ArticleMediaUrlPolicy

- [x] 6.1 新建 `ArticleMediaUrlPolicy` + 扩展 `ArticleImageUrls` 启发式
- [x] 6.2 接入 normalizer / Coil / parser 入口
- [x] 6.3 fixture 单测（ithome/sspai/leiphone/ifanr/WordPress）
- [x] 6.4 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 7. RSS P1 Sidecar + 解析补全

- [x] 7.1 `ArticleMediaSidecarStore` + parser 写入 pairedVideoUrl/hints
- [x] 7.2 `<picture>` / lazy 原图 / HEIC 父链补全
- [x] 7.3 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 8. RSS P2 抓取 + LivePhoto 联调

- [x] 8.1 `LivePhotoOriginalBytes` fetchUrl 直拉
- [x] 8.2 `LivePhotoPairedAssetResolver` + sidecar 读取
- [x] 8.3 HDR 解码 ORIGINAL + allowHardware(false) 对齐
- [x] 8.4 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 9. RSS P3 探测脚本

- [x] 9.1 `scripts/audit-rss-media-urls.sh`（或 Kotlin CLI）per-host 报告
- [x] 9.2 对预置 9 源跑一遍 baseline 对照
- [x] 9.3 本 task 完成

## 10. 记忆与 ANR 门禁

- [x] 10.1 自检 mem-076/118/095/004/080/170
- [x] 10.2 ANR 四件套 + DialogWidth + GlassSample/Menu 回归绿
- [x] 10.3 **RED** → **GREEN** → 本 task 完成

## 11. README 与 UPGRADE 刷新

- [x] 11.1 UPGRADE 新增 **1.4.8.03** 块（采样收敛 + RSS P0–P3 + tint profiles）
- [x] 11.2 README 对齐
- [x] 11.3 本 task 完成

## 12. Debug 安装与 manual-qa

- [x] 12.1 `assembleDebug` / `installDebug` → `com.xmankevin.lightspot.debug`
- [x] 12.2 按 `manual-qa.md` 勾验
- [x] 12.3 报告 lastUpdateTime / versionName
- [x] 12.4 本 task 完成

## 视觉定稿

本 change **已确认跳过**视觉 mockup 审阅（STOP_3 `visual-review-no`）。
