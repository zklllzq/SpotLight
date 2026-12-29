## memory-candidates（Phase 7 已合并）

- [用户强调] 禁止通过缩短收藏/标签 LLM 输入正文换 NPU 性能；须从 OP_ENCODER 缓存、调度让步、JSON 修复、会话 reset 等路径优化 | scene: llm-prompt-quality | confidence: high
- [实现陷阱] 首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；切回「全部来源」会复用污染缓存导致列表不刷新 | scene: home-feed-sections-cache | confidence: high
- [历史反复] 文章页视频外跳浏览器/播放器返回后，首页来源筛选切回「全部来源」列表仍显示旧筛选结果 | scene: home-filter-after-external-nav | confidence: high
- [测试与验证] 来源筛选回归：爱范儿→打开视频→返回→切全部来源须恢复全量；腾讯视频 v.qq.com 封面须显示 | scene: manual-qa-home-filter-video | confidence: high
- [架构锚点] Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush，不可仅依赖后续 flow 发射 | scene: feed-pending-flush | confidence: high
