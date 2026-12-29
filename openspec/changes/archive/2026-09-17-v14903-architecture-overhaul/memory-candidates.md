# Memory Candidates

- [流程偏好] 用户已书面指定「按已有 plan/canvas 落地、不要再问范围」时，explore-path 记为先看现有方案；禁止把同一句话当成未选题反复问 | source: Phase1 v14903 用户纠正 | confidence: high
- [流程偏好] 用户明示目标版本时，「不动清单不 bump」让位于「七阶段完成后再写版本字段」；禁止把旧 plan 句当成禁 bump | source: Phase4 v14903 对照 | confidence: high
- [流程偏好] 已过关进入 Phase 5 / start-apply 后，会话摘要或用户回「决策」不得重问 STOP_1–4、不得把实现退回 Ask；本关无待决策则继续当前 task | source: Phase5 v14903 用户怒斥 | confidence: high
- [实现陷阱] CLI 给列表卡让开顶底栏时，只裁落在列表视口内的滚动内容；竖屏文章 overlay 的关闭/菜单钮禁止一并裁 | scene: cli-chrome-clip-viewport-only | source: Phase5 v14903 | confidence: high
- [测试与验证] 平板横屏开文套餐须先锁竖屏（或只点可点卡）；hits 有 `article.card` 不等于 tappable | scene: tablet-landscape-cli-open-pin | source: Phase5 v14903 | confidence: high
- [流程偏好] change 真机基线只留 recipe.json / record.py；会话、截图、完整 log、对照快照不入库、可删 | scene: baselines-recipes-only | source: Phase7 v14903 | confidence: high
