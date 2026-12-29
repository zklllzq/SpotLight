# STOP_2 — 需求挑战摘要

## 一句话

挑战点集中在：体感主因是否被 2B 顶栏全精度「封顶」、统一 API 是否与 Settings 补齐绑死 P0、非 Lazy 桥与 WIP 收编是否扩大验收盲区；记忆侧须锁死禁降玻璃/禁保护窗/勿动底栏 haze。

## 四维摘要

| 维 | lite |
|----|------|
| 核心假设 | 列表侧优化能否独立兑现「更顺」；非 Lazy 桥语义；toolbar dead 假设；WIP 同 diff 归因 |
| 缺失场景 | B/C 卡池、横屏 pane、fling/overlay、非 Lazy 子页清单、Release、冷启 |
| 优先级 | Settings FastScrolling 扎实；统一 API / 非 Lazy / 清 toolbar 的 P0 打包存疑 |
| 故事矛盾 | 「要顺」vs「玻璃全精度」；非 Lazy 已纳入 vs plan 原稿可 defer |

## 待解决清单（→ Ask `stop2-d-*`）

1. 成功标准是否承认 2B 玻璃地板  
2. 统一 API 是否必须与 Settings 同 PR P0  
3. toolbarVisible 删写前是否全仓证无订阅  
4. 非 Lazy 桥验收子页范围  
5. WIP 同 diff 守卫是否够  
6. 方案 B 卡池短路是否进 spec  
7. 交付话术是否降调「消除卡顿」

## 记忆回归（disposition 待 Ask）

mem-076 / mem-101 / mem-067 / mem-099·100 → 倾向 must-fix-before-propose；mem-007 / mem-080 → accept-risk；mem-078 → defer-to-prd

## 产出路径

- `openspec/changes/v14802-unified-list-scroll-arch/critic-report.md`
- `openspec/changes/v14802-unified-list-scroll-arch/summaries/STOP_2.md`
