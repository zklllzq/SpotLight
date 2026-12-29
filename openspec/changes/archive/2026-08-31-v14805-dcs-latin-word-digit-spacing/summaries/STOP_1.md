# STOP_1 全文 · v14805-dcs-latin-word-digit-spacing（miss 分窗口已填）

## 一句话

DCS 规则 + Feed sidecar + 固定文案写死 + 清理两档 + 升级窗全量。Feed miss **分窗口**：先出卡与内存规范串，按列表从上到下加速；不画 raw；升级窗仍先写完再进列表。

## 已记录决策

| id | 值 |
|----|-----|
| stop1-surface | `mobile-native` |
| stop1-d-upgrade-sidecar | `accept-assumption`（窗内全量重写） |
| stop1-d-literal-scope | `accept-assumption` |
| stop1-d-feed-miss | `need-user-input` → 分窗口如下 |
| stop1-d-feed-miss-windows | fresh-save, cold-start, title-translation, corrupt（upgrade 保持假设） |
| stop1-d-feed-miss-fresh-save | 现算即落盘一次，禁止二次落盘再刷 |
| stop1-d-feed-miss-cold-start | 从上到下只加速加载已落盘 sidecar；刚刷到/损坏走各自逻辑 |
| stop1-d-feed-miss-title-translation | 毫秒级现算且落盘；原文未变则已有 sidecar 不改；切显示只换读字段 |
| stop1-d-feed-miss-corrupt | 现算即覆盖落盘一次，禁止二次落盘再刷 |
| stop1-gate | 上次 `revise-explore`；**须再选过关** |

## 查阅包 lite

冷启动「从上到下」= 只读已落盘 sidecar。刚刷到/损坏 = 算一次+落盘一次。命中后展示是读规范串（进程内查表，通常 ≪1ms；用户「几毫秒」为宽松说法），不再每次 FeedCard 现算。未测真机数字，不写死 <1ms 门槛。

## 产出路径

`explore-notes.md`、本文件、`.req-deliver-state.json`
