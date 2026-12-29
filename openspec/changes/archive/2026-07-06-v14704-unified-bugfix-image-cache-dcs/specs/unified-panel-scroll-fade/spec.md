## MODIFIED Requirements

### Requirement: 统一面板内容高度未撑满不拉到 max

`UnifiedPanel` 内容未撑满高度上限时 SHALL 紧贴内容高度，不得拉到 `maxHeightFraction`（0.75）上限。系统 SHALL 设 `UnifiedPanelMinContentHeight`（200dp）防止短内容面板过矮。实现 MUST 在 `skipPartiallyExpanded=true` 的 Material3 sheet 上使 `wrapContentHeight` 生效。

#### Scenario: 短内容面板紧贴内容高度

- **WHEN** 面板内容仅 1 项（如 1 个隐藏标签）
- **THEN** 面板高度紧贴内容 + 把手 + 标题，不拉到 75% 屏幕高，且不低于 `UnifiedPanelMinContentHeight`

#### Scenario: 长内容不超过 max fraction

- **WHEN** 面板内容超过 0.75 屏可显示高度
- **THEN** 面板高度 MUST 不超过 `maxHeightFraction` 且内部可滚动

## ADDED Requirements

### Requirement: Panel sheet bottom corner follows system rounded corner

`UnifiedPanelSheetShape` MUST use 28dp top corners and bottom corners matching system display rounded corner on API 31+ (`RoundedCorner` / window metrics). API below 31 MUST use 0dp bottom radius.

#### Scenario: API 31 panel on rounded display

- **WHEN** unified panel sheet is shown on API 31+ device with system corner radius
- **THEN** bottom sheet corners MUST align with system bottom corner curvature

#### Scenario: API 30 fallback

- **WHEN** device API is below 31
- **THEN** bottom corners MUST be 0dp flush with screen bottom
