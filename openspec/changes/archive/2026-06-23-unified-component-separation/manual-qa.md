# manual-qa — unified-component-separation（1.4.6.16）

> Phase 8 冒烟矩阵。每项：通过 / 失败 / 跳过 + 备注。

## 环境

- [ ] Debug APK `1.4.6.16` / `14616` 已安装（`com.xmankevin.lightspot.debug`；`adb install -r app/build/outputs/apk/debug/app-debug.apk`）
- [ ] 设备：竖屏 + 横屏各测一轮

## GlobalPanel × 入口

| Panel | Home | Topic/Follow | Inference |
|-------|------|--------------|-----------|
| InfoSelection | [ ] | [ ] | [ ] |
| AiInsightScope | [ ] | [ ] | [ ] |
| HiddenTags | [ ] | [ ] | [ ] |
| TagSelection | [ ] | [ ] | [ ] |

检查点：面板 ≤75% 屏高、上下渐隐、遮罩点击关闭、横屏遮罩全屏。

## 横竖屏

- [ ] 竖屏：上述 Panel 各至少开一次
- [ ] 横屏：同上；分栏下 Panel 不裁切 chip 按压放大

## 业务 UI 回归

- [ ] **SummaryCard**：首页/主题摘要卡展示、展开/收起
- [ ] **播客**：UnifiedPodcastCard 封面、进度、播放控制
- [ ] **正文图**：文章内联图、全屏看图、GIF（UnifiedAnimatedImage）
- [ ] **推理任务列表**：状态 + 后端标签（InferenceTaskStatusAndBackendTags）换行正常
- [ ] **顶栏 Chip**：Home 筛选 / 主题 Tag 横滑按压放大完整可见

## 配置导出（可选）

- [ ] 设置 → 导出配置含图片缓存时文件可生成；导入不 crash

## 结论

- 通过项：___ / ___
- 阻塞问题：
- 测试人 / 日期：
