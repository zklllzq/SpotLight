# STOP_2 全文 · v14719-unplanned-dep-bumps

聊天仅 lite。critic 全文只在 `critic-report.md`。

## 阶段状态

phase=2 / change=`v14719-unplanned-dep-bumps` / STOP_1=`passed`（`next-critic`）

## 产出文件

| 路径 | 说明 |
|------|------|
| `openspec/changes/v14719-unplanned-dep-bumps/critic-report.md` | 四维挑战全文 |
| `openspec/changes/v14719-unplanned-dep-bumps/summaries/STOP_2.md` | 本 STOP |

## 阶段完整内容（摘要）

核心假设：清单钉死未必仍是稳定线；一版本号任务级拆批未必可归因；OkHttp force 与 Coil 未验；no-ui 与 C/D 真机故事分裂。

缺失：中批红时版本号/能否发版；G 红是否挡 1.4.7.19；F 要不要 compile androidTest；三件 unanswered 范围。

优先级：F/G 对终端用户非 P0 却绑同一版本；A 被 D/E 绑架。

故事矛盾：清单一批一事 vs 整包 1.4.7.19；维护者 catalog vs 使用者播客/正文。

## 查阅包 lite

| 项 | 值 |
|----|-----|
| 遗留项 | stop2-d-1…d-8（见待决策项） |
| 门禁 | 每项须关闭（must-fix）或接受风险或 defer-to-prd |
| critic-report | `openspec/changes/v14719-unplanned-dep-bumps/critic-report.md` |

## 待决策项

每项选项均为：`accept-risk` / `must-fix-before-propose` / `defer-to-prd`。当前假设全部 unanswered。

| ID | 问题 |
|----|------|
| `stop2-d-1` | mem-145：一 change 整包是否仍难归因，须否在立项前写清失败出口 |
| `stop2-d-2` | mem-087/003：compile-red 禁关玻璃，须否写进本 change spec |
| `stop2-d-3` | mem-042：批红禁整文件回滚，须否写进 tasks |
| `stop2-d-4` | mem-083：UPGRADE 须覆盖 A～G+玻璃冻结，须否立项前承诺 |
| `stop2-d-5` | mem-056：先红守卫再改 toml 的 TDD 顺序，须否立项前写死 |
| `stop2-d-6` | mem-109/105：Window 升版禁碰旋转树，须否立项前写死 |
| `stop2-d-7` | jsoup/正文：无 UI 标签下仍须正文回归，须否立项前写进验收 |
| `stop2-d-8` | mem-047：上述铁律须进 spec/tasks 而非口头 |
| `stop2-gate` | **过关：**需求挑战完成 → `next-propose` / `revise-req` / `rerun-critic` / `abort` |
