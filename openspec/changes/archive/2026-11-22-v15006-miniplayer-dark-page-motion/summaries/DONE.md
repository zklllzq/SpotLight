# DONE — v15006-miniplayer-dark-page-motion

## 查阅包

| 项 | 值 |
|---|---|
| spec-reconcile | 四份规格按真机最终行为改过：进度环不进高动态层；返回光晕保持 640 毫秒；播放器只跟底板左缘；收起与展开同为 900 毫秒且不倒放曲线 |
| archive | `openspec/changes/archive/2026-11-22-v15006-miniplayer-dark-page-motion` |
| 规格检查（本 change） | 通过。归档写入主规格：新增 12，修改 3 |
| 归档后 | 本单 valid。历史债 8，不挡本单 |
| memory | +8 / ~0 / -0。条目 268。新增 mem-295 至 mem-302 |
| RAG | stale=false，chunks 469 |
| graphify | update 与聚合 HTML 退出码 0。`graphify-out/graph.html` 存在。update 对超大图跳过内置 HTML，由导出脚本写成社区聚合页 |
| git | 本关四类提交 |
| 冷启动 | 首页就绪中位数 195 毫秒，记录 `~/Desktop/adb-logs/release-coldstart-20261122-0048.txt` |

全页收到迷你播放器的衔接，用户选择这版先接受。
