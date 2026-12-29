## 需求挑战报告：v1.4.6.15 统一面板常驻渐隐（范围：仅 UnifiedPanel 体系）

**已采纳用户决定**：播客式常驻 16dp；HiddenTags 纳入；**仅**统一面板接入，其他组件排除。

---

### 核心假设（需验证）

- **[假设] 常驻 16dp 在「内容未溢出」时仍好看**：短列表/少量标签时顶底永远有一条淡边 — 用户是否接受「假渐隐」？Tag 面板当前用**动态** `VerticalScrollWithFadeEdge`，改常驻是否与「对齐播客」一致但**改变已有 Tag 面板观感**？
- **[假设]「仅限统一面板」边界清晰**：`GlobalPanelHost` 四类 + `UnifiedPanel` 壳是否穷尽「统一面板」？文章内 `UnifiedDialog`、设置里非 Global 的 sheet — 用户说排除，但测试时如何证明「没漏改」又「没越界」？
- **[假设] 常驻遮罩与面板底色一致即可**：播客用 `surface`，面板用 `LocalCardPanelBackground` — 常驻条在双栏/主题切换下是否出现色差缝？
- **[假设] 架构梳理 II 仍属本 change**：原始需求含响应/动效/架构；若与面板渐隐同 change，是否稀释验收？用户未缩架构项，但也未强调 — **立项时须写 NOT in scope 或交付形态**。
- **[假设] 不改 `VerticalScrollWithFadeEdge` 全局语义**：若 Tag 改常驻，是否只改面板内新包装，避免影响其他潜在调用方？当前仅 Tag 一处调用 — 仍须在 spec 写死「面板专用」。

### 缺失场景

- **内容恰好填满、不可滚**：常驻底/顶渐隐仍显示 — 边缘内容是否**永远**略被压暗？与播客字幕区（始终有大滚动区）语境不同。
- **面板展开动画 fraction 0→1**：高度变化时常驻遮罩是否相对内容跳动？
- **HiddenTags + 长按菜单 `UnifiedMenu`**：渐隐层在菜单之上还是之下？长按弹出菜单时遮罩是否挡视觉？
- **Info 小列表分支（≤8 条）**：`verticalScroll` 与 Lazy 大列表两套路 — 是否都要求常驻渐隐？验收要测两条路径。
- **空态**：0 条资讯、0 隐藏标签 — 是否仍画 16dp 条（可能仅见渐变条）？
- **架构项无真机指标**：若只出文档，用户如何感知「1.4.6.15 架构提升」？

### 优先级疑问

- **[常驻渐隐 vs 动态实现]**：实现成本高于动态（Tag 需从 `VerticalScrollWithFadeEdge` 迁出或新组件）— P0 理由是否仅为视觉对齐播客？
- **[架构梳理]**：与面板 UI 不同域 — 同 change 是否伪 P0 捆绑？
- **[520.dp 清理]**：探索指出高度错位 — 用户未提，但影响滚动是否触发；是否被低估？

### 用户故事矛盾

- **「对齐播客字幕」** vs **「仅统一面板、其他组件不动」**：播客不是 UnifiedPanel — 参考的是**视觉机制**；验收标准不能照搬全屏字幕滚动逻辑（如 anchor、高亮）。
- **「常驻渐隐」** vs **「遵守 chip 铁律、不改边距」**：常驻条占 16dp **视觉**但不改 layout padding — 需确认实现是 overlay 而非 contentPadding，否则与铁律冲突。
- **「HiddenTags 纳入」** vs **「FlowRow 非 Lazy」**：标签极多时滚动+常驻+长按菜单 — 交互故事比资讯列表复杂，同优先级是否合理？

### 待解决清单（可写入 PRD / proposal）

- [ ] 立项写死：**渐隐 = 播客式常驻 16dp overlay**，非 `VerticalScrollWithFadeEdge` 动态逻辑；是否新建 `UnifiedPanelScrollFadeOverlay` 避免污染通用组件？
- [ ] **NOT in scope**：非 `UnifiedPanel`/`GlobalPanelHost`/`*PanelContent` 的一切（含播客全屏、顶栏、文章页）。
- [ ] Tag 面板从动态改为常驻 — **明确为本次预期行为变化**。
- [ ] 架构 II 交付物：文档 only / 文档+一项代码 / 移出本 change — **须 STOP_3 前或 proposal 中用户确认**。
- [ ] manual-qa：四类 Panel + 短/长列表 + HiddenTags 多标签 + 空态。
