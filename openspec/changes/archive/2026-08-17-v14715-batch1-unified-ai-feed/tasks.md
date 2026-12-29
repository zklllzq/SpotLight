# Tasks — v14715-batch1-unified-ai-feed

每个实现 task：`RED → GREEN → BUILD`；UI 另 `QA`。自检：mem-056 同步改单测；mem-038 测试数据符合业务；mem-043/048 安装用 debug 包名；mem-098/103 回归测路径含 `../app/`。

本 change 跳过视觉 mockup 审阅（`visual-review-no`）。

## 1. 统一菜单与底栏前景

- [x] 1.1 **RED** 单测：选中 icon tint/样式常量；Menu/BottomBar glass 参数未被改小（mem-076/098）
- [x] 1.2 **GREEN** `UnifiedMenuItem` 加强单选/多选选中前景；不改 Menu scrim/blur
- [x] 1.3 **RED** SettingRow 锚点：值区 bounds 而非整卡左缘；无 `popupAlignment`（mem-049）
- [x] 1.4 **GREEN** `UnifiedMenuSettingRow` 将 Menu 挂到右侧值区 Box
- [x] 1.5 **RED** `rememberAdaptiveTabItemColors` / Rail 共用选中色
- [x] 1.6 **GREEN** 竖屏底栏 + 横屏 Rail 加强选中色；未选中保持黑/白；不改 haze 树（mem-067/069）
- [x] 1.7 **BUILD** 本分组完成

## 2. AI 收藏队列

- [x] 2.1 **RED** 多 link 入队后全局旗标不得摘掉 A；离开文章不 `taskCancelled`
- [x] 2.2 **GREEN** 按 link 的生成/入队状态；入队后协调器可见；禁 taskType 旁路（mem-018/017/035）
- [x] 2.3 **BUILD** 本分组完成（mem-019 真机可对 lease log）

## 3. 收藏标签与一句话

- [x] 3.1 **RED** Guard 与 salvage 均拒 `/`；`<100` 字仍合法；prompt 含 100–200；正文截断不缩短（mem-010）
- [x] 3.2 **GREEN** 对齐黑名单、prompt 底线、旧标签去非法字符回写存储与展示
- [x] 3.3 **BUILD** 本分组完成

## 4. Debug 能力一次全关

- [x] 4.1 **RED** Debug 升 14715 写一次 DISABLED；有迁移标记后不再刷；Release 不跑（mem-026/029/028）
- [x] 4.2 **GREEN** 迁移门 + lifecycle disable；不设 userStop
- [x] 4.3 **BUILD** 本分组完成

## 5. 清理资讯缓存

- [x] 5.1 **RED** 范围：列表/正文/收藏/已读/不感兴趣/速览/向量/Coil+Repository；RSS 源仍在（mem-005/009）
- [x] 5.2 **GREEN** DataCleanup 组内新项 + 短文案 UnifiedDeleteConfirmDialog（mem-058/068/077/001）
- [x] 5.3 **GREEN** 先取消在途再清（mem-062 预向量化须清 encode 锁）
- [x] 5.4 **GREEN** UnifiedDialog 3s 倒计时+进度，不可关，到点重启（不用 toast）
- [x] 5.5 **RED** 重启后首次刷新跳过 60s；可见列表 flush，无二次冷启动（mem-090/013/094）
- [x] 5.6 **GREEN** 清零 `last_refresh_completed_at` 并 flush pending
- [x] 5.7 **BUILD** 本分组完成

## 6. 资讯列表收起窗

- [x] 6.1 **RED** pager 切页收起后竖滑不再多一次 feed placement；`animateItem` 仍在；边距冻结值不变（mem-004/033/091）
- [x] 6.2 **GREEN** 收起窗抑制 feed placementSpec
- [x] 6.3 **BUILD** 本分组完成

## 7. 版本号更新

- [x] 7.1 核对当前 `1.4.7.14` / `14714`
- [x] 7.2 写入 `1.4.7.15` / `14715`（仅授权字段）
- [x] 7.3 **BUILD** 产物版本与目标一致
- [x] 7.4 本 task 完成

## 8. README 与 UPGRADE 刷新

- [x] 8.1 UPGRADE 新开 1.4.7.15 块，覆盖本 change 全部大主题（mem-083）
- [x] 8.2 README 同步 1.4.7.15
- [x] 8.3 自检无重复、与实现一致
- [x] 8.4 本 task 完成
