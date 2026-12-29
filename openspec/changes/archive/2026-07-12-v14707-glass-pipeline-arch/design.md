---
surface: android-native
req-deliver-change: v14707-glass-pipeline-arch
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

1.4.7.06 液态玻璃（方案 C / Kyant Backdrop）与毛玻璃（方案 B / Haze）**绘制入口已统一**在 `LiquidGlassBackgroundLayer`，但 **采样注册、resolve 链、按压提拉、浮层 z 序**仍是多份 CompositionLocal + 十余 `resolve*` + 历史补丁并置。当前真机视觉采样正确，但架构未成可测试契约；界面变化时多消费者重复采/重组导致掉帧，让正确采样「看起来弱」。

**既有架构锚点**（须保留）：
- `LiquidGlassDispatch` B/C 分派（mem-003）
- `LiquidGlassBlurBackendPolicy` B↔Haze / C↔Backdrop / TintOnly（mem-092）
- `Local*Backdrop` 分离 + 自采铁律（mem-093）
- `UnifiedInteractiveChromePhysics` 按压物理（mem-070）
- `UiPerformanceCoordinator` 单向让路（玻璃不订阅推理）

**STOP_2 must-fix 约束**：A3 保护窗上限 / A4 Session 等价性 / S1 B↔C 切换 / S2 嵌套浮层 / S3 Panel+按压 / S4 NPU+浮层 / S5 画廊源 / S6 API31 钳制 / mem 集群全入 spec。

## Goals / Non-Goals

**Goals:**

1. **故事 A 架构稳定**：组件 z 层级 + B/C 采样矩阵固化为可测试 spec 契约
2. **故事 B 观感更明显**：修采样缺口（顶栏上缘/MenuSample/glass-on-glass）使 blur/lens 实际可见，不抬参数地板
3. **故事 C 更流畅**：采样会话复用 + UI 保护窗错峰减掉帧，不降视觉
4. **L1 Session 收敛**：散落 resolve → `GlassSampleRole` + `Session.resolve`，行为等价
5. **L4 Host 占位**：`UnifiedInteractiveChromeHost` 补齐后接线 task 就位（可分批实现）
6. **版本**：1.4.7.06 → 1.4.7.07

**Non-Goals:**

- 不改 SolutionC 风格参数表（`LiquidGlassSolutionCScrimTest` 地板为下限）
- 不改 chip 冻结边距（mem-004）
- 不恢复 Tag 默认 Popup（mem-079）
- 不订阅端侧推理状态（openspec `liquid-glass-rendering`）
- 不为 ANR 降 blur/形变/tint-only（mem-076/087）
- L4 Host 接线实现可推到本 change 后续 task 批次（占位含）

## Decisions

### D1: GlassSampleSession 四层正交（选定）

**选择**：L1 Session / L2 Policy / L3 Draw / L4 Chrome 正交，Session 包装现有 Local/shell。

**理由**：绘制已统一在 L3；采样注册散落是掉帧与补丁打架的根因。Session 收敛让「谁采谁」成类型化角色，可单测锁矩阵语义。

**替代方案（否决）**：
- 全盘重写 resolve → 风险高，破坏 1.4.7.06 正确视觉
- 不收敛，仅文档化 → 不解决掉帧与补丁互打

### D2: 薄委托 + 角色枚举（A4 等价性）

**选择**：`GlassSampleRole` 枚举（Page/TopBarList/MenuSample/Card/OverlayExport/Gallery）+ `Session.resolve(consumer, marks)`；内部仍读现有 CompositionLocal，**不改树位置语义**。

**A4 等价性验证**：单测断言「每个角色 × 每组 marks 的 resolve 结果 == 现有 `resolve*` 结果」；`Inside*` 标记仍由 CompositionLocal 读取，Session 不在更高层绕过。

**理由**：薄委托保证行为等价；角色枚举让矩阵可测；不在更高层解析避免丢树位置信息。

### D3: B↔C 切换帧句柄迁移（S1）

**选择**：Session 持有 `(HazeState?, LayerBackdrop?)` 双句柄；`LiquidGlassDispatch` 切换时 Session 句柄不变，L3 绘制层按 mode 选用；`hazeSource` 在 C 下仍注册（瞬切回 B 不需重建）。

**理由**：避免切换帧 double sample / 漏 blur；现有 `AdaptiveScaffold` 已双注册。

### D4: 嵌套浮层 OverlayCapture 二次捕获（S2）

**选择**：OverlayCapture 支持栈式捕获；内层浮层打开时捕获外层浮层背板作为「页 Backdrop」注入；`LocalOverlayChromeHost` 标记深度，最内层 chrome 采最内层背板。

**理由**：单层矩阵不够；栈式捕获让 glass-on-glass-on-glass 有定义。

### D5: Panel 拖拽 + Tag 按压叠加（S3）

**选择**：Panel 拖拽期 `uiPerformanceProtected=true`（减重组），Tag 按压仍走完整 chrome（不降形变/blur）；z 带不变（Chrome 95 > Panel 10）；Session 角色叠加时 Tag 采 OverlayExport（面板背板之上）。

**理由**：mem-081 拖拽保玻璃 + mem-078 按压可溢出，两者正交于不同层。

### D6: NPU 同档 + 浮层保护窗（S4）

**选择**：浮层打开/横滑快滑置 `uiPerformanceProtected=true`；PreVec 经 `PreVecWorkBlockers` 让路；保护窗上限 = 浮层可见期 + 横滑期 + 280ms 收尾；退让策略 = PreVec 缩批/gap，不暂停主 LLM 推理。

**理由**：不反向抢推理；保护窗有界防 PreVec 饥饿。

### D7: Article 画廊源纳入 Session（S5）

**选择**：新增 `GlassSampleRole.Gallery`；`galleryChromeHaze` / 画廊 Backdrop 经 Session 角色解析，与 TopBar 角色同优先级。

### D8: API 31 钳制（S6）

**选择**：`MainActivity` 注入 `LocalLiquidGlassEnabled` 时按 `Build.VERSION.SDK_INT >= 33` 钳制；API 31-32 强制 false（与设置 UI 一致）；DataStore 注释同步。

### D9: L4 Host 接线占位

**选择**：本 change tasks 含「L4 Host 补齐 + 接线」task 批次，可分批实现；补齐内容 = Tag ClipEscape + Button hit-visual 分层吸收进 Host；接线后删内联分叉；**禁回 Popup**。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| Session 薄委托仍改 resolve 调用路径 → 视觉回归 | 矩阵单测锁角色；铁律四件套先绿；真机逐场景对比 |
| A2 未验证（resolve 非性能瓶颈）→ 流畅度收益不明 | 本 change 故事 C 兑现靠保护窗 + 采样复用，不依赖 resolve 是唯一瓶颈 |
| L4 Host 接线大 diff → 按压回归 | Host 接线推后批；铁律四件套 + UnifiedTagPressTransform 先绿 |
| 扩保护窗 → PreVec 饥饿 | D6 上界 + 退让不暂停主 LLM |
| 嵌套浮层栈式捕获 → 复杂度 | spec 限定深度 ≤2；单测覆盖 |
| bump 1.4.7.07 仅架构 → 名实 | STOP_2 已确认架构版可 bump；UPGRADE 覆盖全主题 |

## Migration Plan

1. 先写 spec + 单测锁矩阵语义（RED）
2. Session 薄委托（GREEN，行为等价）
3. 场景补全（S1-S6）单测 + 实现
4. 保护窗 + PreVec 退让
5. L4 Host 补齐 + 接线（可分批）
6. 版本 bump + 文档刷新
7. 真机逐场景验收

**回滚**：Session 薄委托失败 → 保留旧 resolve，回退 Session；铁律四件套须先绿。

## Open Questions

无（STOP_2 must-fix 全部已落 D1-D9）。
