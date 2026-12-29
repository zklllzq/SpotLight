# Manual QA: v14803-unified-glass-sampling-rss-hdr

STOP_5：用户声明已验收（`stop5-d-12=mark-12-done`）；STOP_6 跳过（`stop5-gate=skip-phase6-to-7`）。证据：user-verified 2026-08-29。

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| 资讯列表滑动 | 竖屏 Home 快速上下滑 10s | 较 1.4.8.02 流畅度主观不降；顶栏 glass 跟手 | user-verified 2026-08-29 | pass |
| 顶栏筛选 Menu | 点首页状态下拉 | Menu 正常；位于顶栏下；玻璃正常 | user-verified 2026-08-29 | pass |
| 横屏 split Menu | 横屏父级页打开 Menu | Menu 在左栏右侧 | user-verified 2026-08-29 | pass |
| 统一面板 | 打开标签选择面板 | 面板顶低于顶栏；横屏在右 pane | user-verified 2026-08-29 | pass |
| 统一弹窗 | 打开确认弹窗 | 弹窗低于顶栏 | user-verified 2026-08-29 | pass |
| 播客卡片按钮 | 方案 C 下看卡片钮 | 无 live blur 感但质感/token 正常；按压形变在 | user-verified 2026-08-29 | pass |
| 播客全页 | 打开全屏播客 | 传输钮不采样；播放正常 | user-verified 2026-08-29 | pass |
| 关注主题 Tag | 看未选中标签底色 | 可见底色；无 frosted blur | user-verified 2026-08-29 | pass |
| 标签面板 Tag | 选择主题面板 | 同上；长按菜单正常 | user-verified 2026-08-29 | pass |
| RSS 正文图 | 打开 IT之家/少数派文章 | 正文图加载；无大面积破图 | user-verified 2026-08-29 | pass |
| 冷启 | 冷启后进 Home 滑列表 | 无 crash；glass 正常 | user-verified 2026-08-29 | pass |
| ANR 回归 | 按压 Tag/按钮 | 无 tint-only 降级 | user-verified 2026-08-29 | pass |
