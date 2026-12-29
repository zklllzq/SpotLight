# STOP_1 全文 · v14719-unplanned-dep-bumps（revise 后）

聊天仅 lite。explore-notes 为修订稿。

## 阶段状态

phase=1 / change=`v14719-unplanned-dep-bumps` / `revise-explore` 已落地 / 尚未 `next-critic`

## 产出文件

| 路径 | 说明 |
|------|------|
| `openspec/changes/v14719-unplanned-dep-bumps/explore-notes.md` | 修订后探索全文 |
| `openspec/changes/v14719-unplanned-dep-bumps/summaries/STOP_1.md` | 本 STOP 全文 |
| `openspec/changes/v14719-unplanned-dep-bumps/.req-deliver-state.json` | 决策已写入 |

## 阶段完整内容

**一句话**：清单数字升 A～G 到 1.4.7.19；同 change 任务级 A→G 出红停批；OkHttp 本体+logging 均 5.4.0 force；surface no-ui。

**已锁定**：use-list-pins；seq-a-to-g-stop-on-red；pin-5-4-0；pin-okhttp-core-too；bump-with-a4；add-v14719-and-fix-v14718-version；bump-plugin-with-g；no-ui。

**约束/风险**：玻璃坐标冻结；禁仪器化；D/E 分 commit；G 插件与 1.4.1 组合出红停 G。

**graphify / investigator**：同前；compress 仍不走 Cursor。

**仍 unanswered**：FeedApiService 删留、jsoup golden、test core/rules 硬编码 — 未代选，不阻塞进 critic（可 Phase 2/3 再问）。

## 查阅包 lite

一句话 | 已锁定钉点与拆批 | graphify 糊、检索补齐 | change 已定 / surface=no-ui | 过关待选是否进 critic | explore-notes.md

## 待决策项

| ID | 问题 | 当前假设 | 建议选项 |
|----|------|----------|----------|
| `stop1-gate` | **过关：**修订后的探索是否完成，选下一步 | unanswered（上一轮 `revise-explore` 已执行，本轮需重新过关） | `next-critic` / `revise-explore` / `rerun-explore` / `abort` |
