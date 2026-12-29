# Spec Drift Notes

格式：`capability | 主 spec 现状 | 本 change delta | 是否冲突`

- `unified-dialog-scroll-fade` | 仍写背后遮罩仅暗色、Haze 背板 | 本 change 修的是生产方案 C overlay 糊进度，不把 dialog-scroll-fade 改回 Haze | 不改该主 spec 正文，实现不得加回 Haze
- `home-ai-feed-topic-clusters` | 杀进程不硬验收分流模式（架构旧句） | 本 change 硬验收杀掉前的列表模式 + AI 完整组 | 以用户本版口径为准，主 spec 用 ADDED 覆盖验收，不删旧组序需求
- `liquid-glass-rendering` | overlay 采源已有，未锁「从 0 收到 0」 | 本 change ADDED 糊进度 | 无冲突
- `cold-start-brand-shell` | delta 写第一屏必须 350ms 内 | 真机稳定约 366–377ms；2026-09-23 用户接受不达标 | 数字不再当过关门禁。1 秒只挡整表替换、关联任务不额外延后、不关玻璃仍然有效
