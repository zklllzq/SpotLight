# Spec 漂移记录 — v14713 液态融球与邻域边缘光

> Phase 5 增量维护。当**实际实现**与 delta spec / design 不一致时 append。
> 触发：bug 修复改变 Requirement/Scenario、实现中发现 plan 不可行而调整行为、新增或删除验收标准。

| # | 日期 | 涉及 spec / design | 原文约定 | 实际实现 | 原因 | 处置 |
|---|---|---|---|---|---|---|
| 1 | 2026-08-13 | `interactive-fusion-field` 需求门条目 / D20 | 注册表「记录每个参与节点的 `LayoutCoordinates` 引用」 | 节点持 `InteractiveFieldGeometry` 接口；生产实现 `LayoutCoordinatesFieldGeometry` 包住该引用，查询时 `boundsInWindow()` | `LayoutCoordinates` 是成员众多的框架接口，直接持有会让注册表无法在纯 JVM 单测里验证「零几何求值 / 现算取真值」这两条核心断言 | 记漂移（语义一致：引用仍只被持有、矩形仍查询时现算）；无需改 spec |
| 2 | 2026-08-13 | `interactive-fusion-field` 索引条目 / 2.4 | uniform grid 分桶 + 仅活跃节点查询 | 索引在**需求门由关变开那一刻**按当刻布局重建一次；此后每帧只对索引命中的候选**现算**矩形 | 分桶需要矩形，而 D20 禁止在 layout 阶段算矩形，二者直接冲突。用户本轮决策 `index-at-gate-fresh-rects`：候选筛选用门开快照，绘制坐标仍现算 | 已由用户决策；spec 文字未细化到该边界，此处记录已知偏差：**按下之后才滚进邻域的组件在本次按压内不会被认成候选**（按压手势消费移动事件，按压期不滚动，故取不到） |
| 3 | 2026-08-14 | `hdr-display` 光晕包络 / D14 halo α | 次级 halo alpha `0.25×` | 真机收尾改为 `0.28×`，并加按住呼吸与 SDF `shapeMask` | 用户要更大呼吸/绒感、核边不那么硬；摊核与加大 k 被单测否决 | 已同步主 spec |
| 4 | 2026-08-14 | `liquid-glass-rendering` 圆边 | 未写 Kyant clip / 覆盖率 | `SdfVisibleRoundedShape` AABB clip + 背板/光晕同一条 SDF | 圆角 Outline tessellate 切真圆弧；arcW/keepout/宽带 AA 被真机否决 | 已同步主 spec |
