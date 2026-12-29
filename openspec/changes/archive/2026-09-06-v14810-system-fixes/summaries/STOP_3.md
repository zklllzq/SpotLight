# STOP_3 全文 — v14810-system-fixes

## Proposal 要点

19 项诉求 + 2 项架构治理合并为一个 change：五段子系统契约化修复（LiveUpdate 装配、缓存命中、系统圆角、菜单交互、热控口径）+ 设置治理 + 架构/持久层治理文档与热点修复 + 版本 1.4.8.10。

## 产物

- `proposal.md`：Why / What Changes（8 bug + 9 优化 + 2 架构 + 交付物）/ Capabilities（5 新 + 12 改）/ Impact / 项目记忆合规
- `design.md`：D1–D10 十项技术决策（含备选否决理由）、风险与缓解、迁移计划、量化验收标准（STOP_2 决策落地）
- `specs/`（18 份）：5 个新能力 + 13 个既有能力的行为契约（含 settings-viewmodel-boundary 清偿违规）
- `tasks.md`：11 组 30 条任务，每条含完成标准与 type 声明

## STOP_2 六项 must-fix 落地

1. LiveUpdate 根因：已读码验证——ColorOS 弹窗不授 promoted 权限，真实闸门是 OEM 流体云开关（`canPostPromotedNotifications`）；方案 D1 按能力导向判定 + 先直达后回落（用户 STOP_1 决策）。
2. 架构验收量化：design D10 四条（冷启动不劣于基线 / 滑动无肉眼掉帧 / 转场 340ms 无白屏 / 回归+契约单测全绿）。
3. 四功能隐藏范围：全部入口（设置 Tab/L2/overlay/主题页胶囊/文章菜单）统一 `FeatureFlags.showResearchTools`；老数据保留。
4. 圆角边界：公共组件配置变化重读 + API≤30 回落默认；窄面板底角直角（用户已决）。
5. 缓存契约：D5 同一张契约管读写两侧（展示禁网 + 自动缓存写入键 + 导入一致性）。
6. 不感兴趣边界：手动输入==RSS 源名保留（用户输入优先），精确匹配 RSS 订阅名列表才剔除。

## 规格检查

`openspec validate --strict`：passed（1/1）。

## surface / 视觉预览

surface 待 STOP_3 Ask 映射（mobile-native → android-native）；视觉预览待 Ask。
