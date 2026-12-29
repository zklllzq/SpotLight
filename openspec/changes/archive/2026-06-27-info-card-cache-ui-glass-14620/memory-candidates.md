# memory-candidates — info-card-cache-ui-glass-14620

> Phase 7 合并进 `openspec/project-memory.md` 的候选条目。

- Feed 封面与 UnifiedImage 双轨加载 → 收敛 Coordinator + 优先 DataStore 灌 Coil
- 「已缓存」以 ImageCacheRepository/DataStore 为准，非仅 Coil 命中
- UnifiedDialog 渐隐须用 VerticalScrollWithFadeEdge overlay，禁止 DstIn 裁内容
- TopBar 毛玻璃 API 31+ only；API<31 保持 primaryContainer 纯色（用户铁律）
- GIF/UnifiedAnimatedImage 排除 crossfade
