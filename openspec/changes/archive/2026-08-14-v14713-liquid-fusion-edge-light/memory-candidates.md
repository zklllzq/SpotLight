# memory-candidates（v14713-liquid-fusion-edge-light）

> Phase 3–7 期间新发现的跨 change 教训单行追加于此；Phase 7 并入 `openspec/project-memory.md`。
> 单行格式：`- [章节] 结论 | scene: xxx | source: PhaseN | confidence: high|medium`

- [用户强调] 融球触发窗口经实测量化：Large Tag 8dp 间距下现有 maxTranslation 不足以相切，须「场吸引 + 上调位移上限」双手段，禁止改边距腾空间（mem-004） | scene: fusion-trigger-window | source: Phase2-3 | confidence: high
- [边界与禁区] UnifiedMenu 四象限对齐须全站单一管线决策函数，call site 不得传 alignment 覆盖（用户 Phase 3 明确选 single-pipeline-no-override，不 override mem-049） | scene: unified-menu-anchor-single-pipeline | source: Phase3 | confidence: high
- [架构锚点] 新增交互视觉量一律以「组件短边 / 光晕峰值」的相对比例表达并由单测锁区间，禁止写死绝对 dp 或绝对 alpha——参与同一效果的组件短边跨度 36→48dp，绝对值必在一端失调，且相对值天然不触碰既有下限常量 | scene: interactive-visual-quantities | source: Phase4 | confidence: high
- [架构锚点] 「扫过」语义的交互态（isPreviewed 底栏 TAB / Rail 滑动预选中，单态仅持续百余毫秒）只适合接强度类效果（边缘光、渐变），不适合接形态类效果（融球颈部）——形态需停留才可辨识，快速扫过会退化为闪烁噪音 | scene: previewed-state-effect-eligibility | source: Phase4 | confidence: high
- [架构锚点] Compose 里「让别人的坐标不过期」的正解是登记 `LayoutCoordinates` **引用**、查询时才调 `boundsInWindow()`，而非每次布局算好矩形存字段——后者在滚动期每帧每节点都白算（无人按压时无人读），前者把开销降为一次引用赋值且查询拿到当刻真值；代价仅是查询前须查 `isAttached` | scene: cross-node-coordinate-freshness | source: Phase4-CEO | confidence: high
- [边界与禁区] 声称「两段解耦、可独立回滚」前须核对产物依赖：菜单融球桥消费四象限对齐推导的 `TransformOrigin`，实为单向依赖；写"解耦"会让实现期按错顺序做、被迫造临时实现 | scene: phase-order-dependency-audit | source: Phase4-CEO | confidence: high
- [架构锚点] 只给「主观不可靠 + 后果不可逆」同时成立的关卡加量化硬门（如场注册表滚动性能、光晕柔化后峰值亮度），形态/位置类验收保持肉眼判断，避免加无判别力的仪式 | scene: qa-gate-quantification-criteria | source: Phase4-CEO | confidence: high
- [架构锚点] 多邻居效果的邻居选择须以「是否被本次位移推近」（approachDelta > 0）排序而非纯距离排序：纯距离在左右近似等距时会反复跳选造成闪烁，且会让未被推近的邻居产生违和的融合 | scene: multi-neighbor-selection | source: Phase4 | confidence: high
- [边界与禁区] 圆边 AA 须背板与光晕同一条 SDF 覆盖率；Kyant clip 用 AABB Outline；禁止 arcW/额外弧线/keepout/每帧 SDR RuntimeShader DstIn/16px 宽带覆盖率 | scene: shape-aa-no-arc | source: Phase7-followup | confidence: high
- [用户强调] 按住无论是否移动都要呼吸；核边靠次级 halo，禁止摊宽核或加大 SmoothUnionK | scene: glow-breath-hold | source: Phase7-followup | confidence: high
- [实现陷阱] 已存在 id 的 HDR 光晕点更新禁止写 Snapshot，须直推 SurfaceView | scene: hdr-glow-follow-no-snapshot | source: Phase7-followup | confidence: high
