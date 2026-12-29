# STOP_3 全文 — v14903-architecture-overhaul

**写入时间**：2026-09-15  
**phase**：3  
**HARD_STOP**：STOP_3  
**G1**：本文件为总结轮 A 落盘全文；聊天仅 lite。Ask 轮由用户回「决策」触发。

## 阶段状态

phase 3 / change `v14903-architecture-overhaul` / 分支 `req/v14903-architecture-overhaul`  
state：`openspec/changes/v14903-architecture-overhaul/.req-deliver-state.json`

## 查阅包 lite

- **Proposal 要点**：按已审 plan/canvas 做七个施工阶段的架构收口；七阶段都做完才把版本写成 1.4.9.03；搬家锁人能感觉到的路径；旋转对照切分支前主线安装；杀掉恢复硬清单不含面板/搜索框/播客播放中/AI 分流模式。
- **Specs**：12 个能力（新建 1：导航单所有者；修订 11）。
- **Tasks**：38 条 `- [ ]`（组 1–12；版本号只在第 11 组；3b 渲染合并为第 6 组可选）。
- **规格检查**：`openspec validate --strict --json "v14903-architecture-overhaul"` **通过**（曾补回旋转规格里「文章重内容门等价」场景后绿）。
- **是否只改内部**：方案会改对外规格（旋转验收措辞、杀掉恢复清单、组件分层允许面板壳留下）。用户看得见的旋转/记忆表现仍要求不变。步骤 2.5 未单独问过规格范围，本关须问。
- **形态 / 设备**：探索关选过「手机 App」。本关须再问苹果还是安卓（方案草稿按安卓写）。
- **视觉预览**：有界面，须问要不要先出效果图。草稿 `visual-preview-enabled: pending`。
- **版本变更表**：`1.4.9.02`（14902）→ `1.4.9.03`（14903）；授权已有；**七阶段 + 真机套餐之后才写 gradle**。
- **change 路径**：`openspec/changes/v14903-architecture-overhaul/`

## 产出文件

| 文件 | 路径 |
|------|------|
| proposal | `openspec/changes/v14903-architecture-overhaul/proposal.md` |
| design | `openspec/changes/v14903-architecture-overhaul/design.md` |
| tasks | `openspec/changes/v14903-architecture-overhaul/tasks.md` |
| specs | `openspec/changes/v14903-architecture-overhaul/specs/` |
| memory-candidates | `openspec/changes/v14903-architecture-overhaul/memory-candidates.md` |
| spec-drift | `openspec/changes/v14903-architecture-overhaul/spec-drift-notes.md` |
| retrospective | `openspec/changes/v14903-architecture-overhaul/implementation-retrospective.md` |
| manual-qa | `openspec/changes/v14903-architecture-overhaul/manual-qa.md` |
| `.openspec.yaml` | `openspec/changes/v14903-architecture-overhaul/.openspec.yaml` |

`openspec status --change "v14903-architecture-overhaul"`：proposal / specs / design / tasks 均 complete。

## 已锁定（本关不再问范围）

- 不上 Hilt/Koin；HOLD SCOPE 七阶段不扩不砍。
- 横竖屏用户表现不变；合设置树并改规格措辞，不砍合树。
- Nav 只读文章会话与面板；`*Dependencies` ≤15；七后缀，不引入 UseCase。
- 阶段 0 先修 6 红测 + fakes + macrobenchmark + 旋转包。
- 视觉/动效/边距不降（mem-076/003/105/112/107）。
- STOP_2 填空：版本 = 七阶段都做完才算 1.4.9.03；旋转基线 = 切分支前主线安装；characterization 锁人能感觉到的路径；杀掉硬清单接受 plan 五项。
- 明确不做：Hilt/Koin、Room、Compose Navigation、降视觉、rust-lightspot / tts_deps+qnn_htp_bridge、执行 TopicWatchlistAnalysisRunner。阶段 3b 可选，不挡 1.4.9.03。

## 项目记忆核对（Phase 3）

proposal/design 已含「项目记忆合规」。本关 Ask 不推翻 mem-076/003/105/112/107/034/042/231/249/151。mem-109 字面「禁止合并组合树」以用户已选「改 spec + 表现不变」为准。

## 待决策（Ask 轮 B）

1. ~~这次会改产品对外表现吗？~~ → **会改对外表现，要写规格**
2. ~~这次主要做什么形态？~~ → **安卓手机**
3. ~~开发前要不要先出效果图？~~ → **不要出图，只看文字方案**
4. 过关：方案写好了，下一步做什么？**未过关**。用户手写「不用审方案了，按照 plan 和 canvas 的来执行即可」，对不上四个选项，须重问。规格检查已通过，可以给「去审方案」。

无额外方案歧义题。
