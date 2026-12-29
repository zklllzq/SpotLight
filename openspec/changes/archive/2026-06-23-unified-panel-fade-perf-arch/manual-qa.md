# manual-qa — unified-panel-fade-perf-arch

## 范围确认

- [ ] 播客全屏字幕区、顶栏横滑 chip 等 **未改**（仅 `UnifiedPanel` / `GlobalPanelHost` / `*PanelContent`）

## 1. 选择资讯（InfoSelectionPanelContent）

- [ ] **长列表**（>8 条）：面板达高度上限后可上下滑；**仅溢出时**顶/底 16dp 渐隐；滑到顶/底对应渐隐消失
- [ ] **短列表**（≤8 条）：内容未溢出时 **无** 顶底渐隐
- [ ] 多选/单选、创建按钮行为正常

## 2. AI 速览范围（AiInsightScopePanelContent）

- [ ] 长列表溢出：渐隐与资讯面板一致
- [ ] 短列表或空列表：无常驻渐隐
- [ ] 点击卡片可打开文章；有缺失缓存提示时布局正常

## 3. 选择主题或标签（TagSelectionPanelContent）

- [ ] 主题+标签 **未溢出**：无渐隐
- [ ] **溢出**可滚：顶/底渐隐；chip 按压缩放不被 DstIn 裁切
- [ ] 渐隐底色为面板卡片色（非 surface）

## 4. 已隐藏标签（HiddenTagsPanelContent）

- [ ] 多标签溢出：渐隐 + 可滚动
- [ ] 少量标签：无渐隐
- [ ] 长按标签 →「取消隐藏」菜单可点；菜单不被渐隐层挡触摸

## 5. Feed 订阅（Task 5.1）

- [ ] 连续打开「选择资讯」与「速览范围」面板，列表数据正常、无异常卡顿
