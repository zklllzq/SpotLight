# Spec Drift Notes

一行一条：规格路径 | 漂移说明 | 处理（对齐规格 / 改规格 / 记下）

openspec/specs/bottom-capsule-island/spec.md | 横屏左栏被要求保持原玻璃，且没有形变时不准新造播放器位移 | 改规格
openspec/specs/liquid-glass-rendering/spec.md | 满高侧栏蓝底板；贴边模糊不得画过侧栏 | 改规格（满高底板删除；父栏顶板延伸段按本次例外收到 0）
openspec/specs/landscape-summary-pager-under-rail/spec.md | 卡片从满高底板下穿过 | 改规格（改到竖岛和播放器下，空白处露出）
openspec/specs/unified-topbar-frosted-glass/spec.md | 父栏顶板停在左栏右缘 | 改规格
openspec/changes/v15007-landscape-left-island/specs/unified-topbar-frosted-glass/spec.md | 实现中改为硬镂空跟随形变、换栏不裁剪；原「渐隐到 0」作废 | 改规格（本 change 增量已更新）
openspec/changes/v15007-landscape-left-island/specs/bottom-capsule-island/spec.md | 实现中改为岛贴底 32dp 不让位、选项本格内避让且矮横屏不避让 | 改规格（本 change 增量已更新）
openspec/changes/v15007-landscape-left-island/specs/liquid-glass-rendering/spec.md | 顶板延伸段由渐隐改为硬镂空，遮罩着色器经缓存 | 改规格（本 change 增量已更新）
