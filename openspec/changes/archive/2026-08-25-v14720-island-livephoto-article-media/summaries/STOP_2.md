# STOP_2 — 需求挑战摘要

- change: `v14720-island-livephoto-article-media`
- phase: 2 → HARD_STOP STOP_2

## 四维（精炼）

- 假设：四项同版可验、全厂商 Live 有样本、catalog 岛=目标、表内小图能同等 hero——均缺证据。
- 缺失：Live 与点进画廊手势、岛/编辑栏/Rail 三模型、表格空/宽/解析丢图、双角标拥挤、缓存旧文。
- 优先级：现网表格缺陷 vs 从零 Live vs 体验岛，同 P0 理由不足。
- 故事：R1/R2 原文与 STOP_1 收窄不一致；Live+HDR 与主窗 SDR 未定义冲突。

## 记忆回归

mem-045/053/067/003/076/086/117/115/118/002/125 均可能再犯（见 critic-report 末表）。

## 待解决 → Ask `stop2-d-*`

| ID | 遗留 |
|----|------|
| stop2-d-1 | 四项捆绑发版 |
| stop2-d-2 | 全厂商无验收矩阵能否立项 |
| stop2-d-3 | 单击画廊 vs 长按 Live |
| stop2-d-4 | 表内 hero 失败是否 P0 |
| stop2-d-5 | QA 合同以原文还是 STOP_1 |
| stop2-d-6 | 岛不像 iOS 是否算过关 |
| stop2-d-7 | Live+HDR 与单 overlay 冲突能否降级 |
| stop2-d-8 | mem-045/053 gallery+hero 再犯 |
| stop2-d-9 | mem-067/118 岛采样树 |
| stop2-d-10 | mem-003/076 降视觉过关 |
| stop2-d-11 | mem-117 整窗 HDR |
| stop2-d-12 | mem-086 角标 Tag 回归 |
| stop2-d-13 | mem-115 样本不全靠资讯流 |
| stop2-d-14 | mem-002 Live 末帧/封面 crossfade |

选项均为：`accept-risk` / `must-fix-before-propose` / `defer-to-prd`

## 产出路径

| 文件 | 路径 |
|------|------|
| critic-report | `openspec/changes/v14720-island-livephoto-article-media/critic-report.md` |
| 本摘要 | `openspec/changes/v14720-island-livephoto-article-media/summaries/STOP_2.md` |
