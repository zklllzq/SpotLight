## ADDED Requirements

### Requirement: DisplayCopyGateway single formatting entry

All user-visible copy formatting for Feed, article blocks, dialogs, and unified components MUST go through `DisplayCopyGateway` in `util/display/`. Callers MUST NOT invoke `DisplayCopyFormatter` directly except inside Gateway implementation.

#### Scenario: Screen formats article title

- **WHEN** `ArticleScreen` displays an article title
- **THEN** it MUST use `DisplayText` / Gateway with an appropriate `DisplayTextKind`
- **AND** MUST NOT call `DisplayCopyFormatter.formatForDisplay` directly

### Requirement: Display star components sole render path

Screens, business, and article layers MUST render user-visible text through `DisplayText`, `DisplayAnnotatedText`, `DisplayRichText`, or `StreamingDisplayText` under `ui/unified/display/` and `ui/business/display/`. Material3 `Text` is forbidden outside the display package wrappers.

#### Scenario: Article paragraph rendering

- **WHEN** `NativeArticleRenderer` renders a paragraph block
- **THEN** it MUST use `DisplayRichText` or `DisplayText` with Gateway-formatted content
- **AND** MUST NOT use raw Material3 `Text` for body copy

### Requirement: Span coalescing before CJK and emoji rules

Rich text spans that split words across HTML boundaries MUST be merged via `DisplayCopySpanCoalescer` (scheme A) before CJK spacing and emoji gap rules run. Rules MUST execute in a single Gateway layer.

#### Scenario: Split brand name across spans

- **WHEN** HTML produces adjacent spans `Light` and `Spot阅读`
- **THEN** Gateway MUST coalesce for formatting and split back by character offset for rendering
- **AND** output MUST show correct CJK spacing for the full phrase

### Requirement: Article sidecar raw fingerprint validation

`ArticleDisplayCopySidecarStore` entries MUST include a fingerprint of raw article blocks. When raw blocks change, sidecar MUST be invalidated and recomputed through Gateway.

#### Scenario: Sidecar stale after content update

- **WHEN** article raw blocks fingerprint differs from sidecar stored fingerprint
- **THEN** system MUST recompute display blocks via Gateway on next display
- **AND** MUST NOT serve stale formatted sidecar

### Requirement: Sidecar upgrade recompute strategy

On app upgrade introducing fingerprint validation, the system MUST recompute sidecar entries lazily on first article open per link (not blocking cold start with full corpus recompute).

#### Scenario: First open after upgrade

- **WHEN** user opens an article whose sidecar lacks or mismatches fingerprint
- **THEN** Gateway MUST recompute blocks for that link only
- **AND** MUST persist updated sidecar before rendering completes
