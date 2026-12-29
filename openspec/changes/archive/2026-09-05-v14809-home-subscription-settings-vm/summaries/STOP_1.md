# STOP_1 — 探索（全文）

- change：v14809-home-subscription-settings-vm
- 时间：2026-09-05

## explore-notes 可读摘要

把首页「整页重算」改成「谁变谁重绘」，把设置子页从「页面直接翻仓库」改成「页面只问本页管家」，删一个没人进的旧设置页，版本升到 1.4.8.09。

已核对代码事实：
- 首页 VM 已切好 feed/search/summary/articleMeta/toast/displayCopy/inboxTriage 等片；Screen 仍重复订主题分类、画像、速览整库、稍后读整库、分流完成集合。
- 速览卡只用三字段却订整库 Map；`observe(link)` 已有但需 `distinctUntilChanged`。
- 分流候选在 Screen 又算一遍；VM 已有全部输入与同函数。
- 设置子页：RSS/更多/云端/导入导出无 VM；清理/能力/画像有 VM 但 Screen 仍直读；`DeepSeekSettingsScreen` 无路由（死页）。
- 版本：当前 14808；新增 14809 noStorageChanges；14808 钉点历史化；新建 14809 钉点。

## graphify

- `graphify_bootstrap: exists`（graph.json 已在，未重建）；query 命中 AppContainer / HomeScreen / HomeViewModel / 各设置 Screen，与 grep 一致。

## investigator

- `investigator: skipped` — 用户已指明文件/模块（≤5 组路径），主线程 Read/grep 即可。

## 历史记忆核对

见 explore-notes「历史记忆核对」表：mem-035/094/007/013/101/138/216/217/189/058/020/023/182/151/176/056/038/057/042/181 已核对；glass/anr/chip/dialog 域包不适用。

## 风险

1. 换订阅口首帧初值不一致 → 闪空/闪旧。
2. 分流候选并入 VM 后占位高度/restoreFinished/usingFallback/defer 回归。
3. 速览 per-link 漏 `distinctUntilChanged` 等于没修。
4. 删死页后 SettingsCardRowConventionTest 误红。
5. 版本钉点/迁移测试连带红。

## 未决问题

无（版本、删死页、设置范围均已拍板）。
