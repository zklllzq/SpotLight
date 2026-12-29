## ADDED Requirements

### Requirement: Article scroll-to-top reaches true top without extra motion

Article content scroll-to-top MUST snap to **true top** defined as `firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0` in one operation. MUST NOT leave visible offset drift after scroll-to-top, including when AI insight, favorite summary, or podcast blocks are present.

#### Scenario: Long scroll then back to top

- **WHEN** the user scrolls far down an article with AI insight, favorite summary, and podcast blocks
- **AND** taps back-to-top
- **THEN** list MUST reach index 0 offset 0 without stopping at intermediate header offset
- **AND** MUST NOT play an extra slide-down animation on body images or text blocks after arrival

#### Scenario: Programmatic scroll suppresses list item motion

- **WHEN** back-to-top scroll is in progress
- **THEN** body block `animateItem` placement animation MUST be suppressed
- **AND** suppression MUST extend through layout settle cooldown (≥320ms) after scroll completes
