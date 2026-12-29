# Manual QA — v14702-unified-glass-feed-notifications

| # | 场景 | 步骤 | 期望 | 证据 | 状态 |
|---|------|------|------|------|------|
| 1 | 液态玻璃开关 | 更多设置开/关切换 | 顶栏/按钮 glass 视觉均为方案 B（开/关相同）；文案说明当前均为增强毛玻璃 | 截图 | pending |
| 2 | 顶栏背板显隐 | 首页列表顶/滚动后 | 未滚入顶栏区背板隐藏；滚入后渐显；chip 渐隐同步 | 录屏 | pending |
| 3 | 横屏 chrome | 横屏首页 | 独立顶栏+Rail frosted；无 L 形底板；内容采样正常 | 截图 | pending |
| 4 | 文章回顶 | 长文+AI 区块深滚后点回顶 | 一次到 index0 offset0；无多余下滑动画 | 录屏 | **fail**（overlay 版：用户报二次位移动画；内层 HEAD 版亦 fail；见 post-phase5-incidents §2.3） |
| 5 | Feed 刷新 | 多卡片时手动刷新 | 列表及时更新，无长时间等待稳定窗 | 录屏 | pending |
| 6 | Feed 筛选动效 | 切换未读/来源筛选 | 320/520ms 动效对齐推理任务列表 | 录屏 | pending |
| 7 | 推理通知 | 端侧推理运行 | 无 heads-up 横幅；通知中心/锁屏可见、无响铃 | 截图 | pending |
| 8 | 云端档位 | 能力管理选 Flash/Pro | 云端推理/task 标签反映所选档位 | 截图 | pending |
| 9 | 配置导入导出 | 导出再导入含 cloud_models | 档位保留；CONFIG version 仍为 1 | log/文件 | pending |
| 10 | 图片全屏 | 资讯正文点图进全屏 | 不卡死、可退出 | 录屏/logcat | **fail/open**（见 post-phase5-incidents §2.2） |
