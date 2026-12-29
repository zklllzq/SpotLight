# STOP_3 全文 — v14908-debug-only-podcast-edge-blur

> 总结轮 A。聊天只贴查阅包 lite。

## 阶段状态

phase `3` · change `v14908-debug-only-podcast-edge-blur` · state `openspec/changes/v14908-debug-only-podcast-edge-blur/.req-deliver-state.json`

## 产出文件

| 文件 | 路径 |
|------|------|
| 方案说明 | `openspec/changes/v14908-debug-only-podcast-edge-blur/proposal.md` |
| 做法 | `openspec/changes/v14908-debug-only-podcast-edge-blur/design.md` |
| 任务 | `openspec/changes/v14908-debug-only-podcast-edge-blur/tasks.md` |
| 规格 | `openspec/changes/v14908-debug-only-podcast-edge-blur/specs/` 下 5 份 |
| 本关全文 | `openspec/changes/v14908-debug-only-podcast-edge-blur/summaries/STOP_3.md` |

## 查阅包

一句话：正式包藏起未完成入口（整行含读后回顾）；播客全屏用封面或内置配色做流动背景，同一集不重抽，模糊用已有采样；边缘模糊在本栏内补足；全空收悬浮窗，等缓存或还有预向量化时留窗；没有任务不再显示「推理任务进行中」，只有预向量化时写明是预向量化。

| 项 | 内容 |
|----|------|
| 规格 | 5 份增量，检查已通过 |
| 任务 | 7 组 |
| 对外表现 | 会改，已写规格 |
| 设备 | 安卓手机 |
| 效果图 | 还没定要不要出 |
| 版本 | 名称 `1.4.9.08`，数字 `14908`（实现时才改构建文件） |
| 路径 | `openspec/changes/v14908-debug-only-podcast-edge-blur` |

## 待决策项

1. 开发前要不要先出效果图、定好长什么样？建议：不要出图，只看文字方案。
2. 过关：方案写好了，下一步做什么？建议：可以，去审方案。

## 已确认（当前生效）

- 边缘模糊：本栏内补足，不越过左右分栏线，不新增采样层
- 配色：同一集固定；没封面时走每日/话题那套内置配色
- 回顾与认知洞察：整行都藏，含读后回顾
- 缓存还没好：悬浮窗先留着
- 只有预向量化：可以有通知，文案必须是预向量化
