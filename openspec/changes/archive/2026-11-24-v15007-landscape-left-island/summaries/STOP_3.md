# STOP_3 全文 — v15007-landscape-left-island

## Proposal 要点

去掉横屏满高左栏板，改成竖直的底岛；播放器在上端，岛让位；父栏顶板铺到屏幕左边缘，并在岛和播放器的右缘之前把模糊收到 0。

## 规格与任务

- 规格 4 份：底岛、左滑穿过、液态玻璃、顶板。规格检查已通过。
- 任务 8 条：竖岛、播放器让位、摄像头、留白、卡片穿过、顶板延伸、版本号、README 与 UPGRADE。
- 会改对外表现，已写规格。不是只改内部。

## 设备与出图

- 形态仍是手机，还没分成安卓或苹果。
- 效果图 0 张。出不出图还没选。未选前任务里没有出图项。

## 版本

| 字段 | 现在 | 目标 |
|------|------|------|
| versionName | 1.5.0.06 | 1.5.0.07 |
| versionCode | 15006 | 15007 |

还没写入 `app/build.gradle.kts`。

## 已拍板（本关不再重复问）

- 上下留白用竖屏那套算法，宽屏可以大于 96。
- 播放器在竖岛上端；出现时岛让开。
- 顶板模糊在岛和播放器更靠右的边之前收到没有。
- 只有岛和播放器盖住卡片，盖住的部分要能被液态玻璃采样到；空白处卡片露出来。
- 岛、光晕、滑块连续并盖住摄像头空档；只有选项躲开摄像头。

## 待决策

1. 跑在安卓手机上，还是苹果手机上。
2. 开发前要不要先出效果图。
3. 过关后去审方案，或改方案、重写、停。

## 产出

- `openspec/changes/v15007-landscape-left-island/proposal.md`
- `openspec/changes/v15007-landscape-left-island/design.md`
- `openspec/changes/v15007-landscape-left-island/tasks.md`
- `openspec/changes/v15007-landscape-left-island/specs/`
- `openspec/changes/v15007-landscape-left-island/summaries/STOP_3.md`
