## ADDED Requirements

### Requirement: Article body preserves editorial related-reading links

The system SHALL parse in-body sections labeled related reading (相关阅读 / 延伸阅读) as normal paragraph or list content with clickable links, while continuing to exclude sidebar recommendation widgets from the article body.

#### Scenario: IT Home related reading link visible

- **WHEN** the user opens an IT Home article whose HTML contains a related-reading heading followed by a linked article title
- **THEN** the article content page SHALL display the link text as a clickable hyperlink in the body

#### Scenario: Sidebar recommendations excluded

- **WHEN** the HTML places recommendation cards in aside/sidebar containers outside the main article body
- **THEN** those recommendation blocks SHALL NOT appear in ArticleBlock output

### Requirement: Article body renders section headings and hero images faithfully

The system SHALL map semantic heading tags and eligible standalone bold lines to HeadingBlock, and SHALL promote hero images with captions to full-width ImageBlock rather than inline thumbnails.

#### Scenario: ifanr morning summary single-line items

- **WHEN** the parser encounters consecutive small icon or emoji raster blocks followed by short headline paragraphs in an ifanr morning report summary
- **THEN** the rendered body SHALL show emoji/icon and headline on the same logical line

#### Scenario: tmtpost hero image full width

- **WHEN** the parser encounters a paragraph containing a hero image and a caption such as "图片来自 AI 生成"
- **THEN** the content page SHALL render an ImageBlock at full content width with the caption

### Requirement: Full-text merge replaces preview blocks smoothly

The system SHALL NOT abruptly swap RSS preview blocks to full-text blocks without a smooth transition when full-text fetch completes during an active article view.

#### Scenario: No flash on full-text arrival

- **WHEN** the user is reading an article and full-text blocks become available with higher quality than the current preview
- **THEN** the UI SHALL either keep showing preview blocks until crossfade completes OR animate the content change without a visible one-frame layout jump

#### Scenario: Cached full-text reopen

- **WHEN** the user reopens an article whose full-text blocks are already cached at block version 5 or later
- **THEN** the content page SHALL load full-text blocks directly without a second merge flash

### Requirement: In-article video opens platform app when installed

The system SHALL attempt to open the native video platform application for recognized video sources before falling back to the system browser.

#### Scenario: Bilibili app installed

- **WHEN** the user taps the external-open control on a Bilibili video block and the Bilibili app is installed
- **THEN** the system SHALL launch the Bilibili app targeting the same video

#### Scenario: Platform app not installed

- **WHEN** the user taps the external-open control and no handler exists for the platform deep link
- **THEN** the system SHALL open the HTTPS original URL in the browser

### Requirement: Youku and iQiyi video blocks are first-class

The system SHALL recognize Youku and iQiyi page and iframe URLs as VideoBlock sources, resolve covers through VideoProviderCoverFetcher, attempt in-app WebView embed playback, and expose the same external-open control as other embed providers.

#### Scenario: iQiyi iframe in article HTML

- **WHEN** article HTML contains an iframe whose src matches iQiyi embed patterns
- **THEN** the parser SHALL emit a VideoBlock with provider iqiyi

#### Scenario: Youku cover cached

- **WHEN** a Youku video block is displayed and cover fetch succeeds
- **THEN** the cover image SHALL be shown and persisted via the existing article video cover sidecar cache

#### Scenario: WebView embed blocked

- **WHEN** in-app WebView playback fails due to provider embed restrictions
- **THEN** the user SHALL still see the cover thumbnail and MAY open the video via the external-open control
