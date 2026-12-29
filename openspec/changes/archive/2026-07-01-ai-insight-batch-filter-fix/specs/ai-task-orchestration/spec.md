## ADDED Requirements

### Requirement: AI insight 24h window uses ingestion time

AI insight batch candidate filtering MUST evaluate the 24h time window against the article ingestion timestamp (`firstSeenAt`, the time LightSpot first observed the item) rather than the article publish timestamp (`pubDate`). When `firstSeenAt` is absent (legacy cache), the system MUST fall back to `pubDate` to preserve compatibility. This roots out RSSHub/aggregator sources that set `pubDate` to the fetch moment (≈now), which previously let entire source feeds pass the 24h window.

#### Scenario: RSSHub source with pubDate=now passes first refresh but not second
- **WHEN** an RSSHub source sets `pubDate` to the fetch moment and the user refreshes twice within 24h
- **THEN** the first refresh MUST pass items because `firstSeenAt` is just written to now
- **AND** the second refresh MUST exclude those items because `firstSeenAt` is now >0h old but within 24h only if truly fresh; items whose `firstSeenAt` exceeds 24h MUST be excluded even though `pubDate` is still ≈now

#### Scenario: Legacy cache without firstSeenAt falls back to pubDate
- **WHEN** an item has `firstSeenAt == 0` (legacy cache not yet re-saved)
- **THEN** the system MUST evaluate the 24h window using `pubDate`
- **AND** MUST NOT exclude all legacy items (which would empty the insight batch after upgrade)

### Requirement: AI insight batch excludes already-read articles

`listPendingInsightGenerationItems` MUST exclude articles whose link is in the read links set. The read links set MUST be loaded once at the start of the filtering call as a Set for O(1) lookup, not queried per item.

#### Scenario: Read article is not a pending candidate
- **WHEN** an article link is in `ReadLinksDataStore.getReadLinks()` and the article otherwise passes the 24h window and word count threshold
- **THEN** the article MUST NOT appear in `listPendingInsightGenerationItems` output
- **AND** the filtering log MUST count it under `readCount`

#### Scenario: Batch preload avoids per-item IO
- **WHEN** `listPendingInsightGenerationItems` runs over 60+ items
- **THEN** the read links set MUST be loaded exactly once before the loop
- **AND** the loop MUST NOT issue a separate `ReadLinksDataStore` query per item

### Requirement: AI insight failed generation fuse

`shouldReuseExistingInsight` MUST apply a fuse for articles whose cached insight has `stalenessHint == "生成失败"` (generation failed). When `recentFailureCount >= 2` and the time since `lastFailureAt` is less than 6 hours, the system MUST treat the existing insight as reusable (skip re-generation). After 6 hours the article MUST re-enter the candidate pool for one retry attempt. On success, `recentFailureCount` and `lastFailureAt` MUST be reset to 0.

#### Scenario: Twice-failed article within 6h is not re-scheduled
- **WHEN** an article's cached insight has `stalenessHint == "生成失败"`, `recentFailureCount == 2`, and `now - lastFailureAt < 6h`
- **THEN** `shouldReuseExistingInsight` MUST return true
- **AND** the article MUST NOT appear in `listPendingInsightGenerationItems` output

#### Scenario: Fuse expires after 6h
- **WHEN** an article's cached insight has `stalenessHint == "生成失败"`, `recentFailureCount == 2`, and `now - lastFailureAt >= 6h`
- **THEN** `shouldReuseExistingInsight` MUST return false
- **AND** the article MUST re-enter the candidate pool for one retry

#### Scenario: Single failure does not trigger fuse
- **WHEN** an article's cached insight has `stalenessHint == "生成失败"` and `recentFailureCount == 1`
- **THEN** `shouldReuseExistingInsight` MUST return false
- **AND** the article MUST remain a candidate for retry

### Requirement: AI insight word count excludes bare URL text

AI insight word count threshold calculation MUST exclude bare URL text (text nodes matching `https?://...`) from the effective length, because URLs are not user-visible meaningful prose. This applies to both the RSS fallback path (`rssPlainTextForInsightThreshold`) and the full-body blocks path (`shouldRunInsightLlmForArticlePagePlainBody`). The language detection path (`plainTextForInsightLanguageDetection` → `rssPlainTextForInsightThreshold`) MUST use the same URL-stripped text to keep threshold and language detection criteria aligned.

#### Scenario: RSS description with bare image URL is not counted as prose
- **WHEN** an RSS `description` contains a bare image URL like `<p>https://img.example.com/very/long/path/image.jpg</p>` and the rest of the text is short
- **THEN** the bare URL MUST be stripped before counting effective length
- **AND** the article MUST NOT pass the word count threshold solely because of the URL length

#### Scenario: Full-body blocks with anchor text as URL is not counted as prose
- **WHEN** a full-body article contains `<a href="url">https://example.com/long-url</a>` (anchor text is a URL) and the rest is short
- **THEN** the URL anchor text MUST be stripped before counting effective length in `shouldRunInsightLlmForArticlePagePlainBody`
- **AND** the article MUST NOT pass the threshold solely because of the URL anchor text

#### Scenario: Language detection uses URL-stripped text
- **WHEN** `isEnglishDominantForInsightThreshold` runs on content with bare URLs
- **THEN** the language detection MUST run on URL-stripped text (via `rssPlainTextForInsightThreshold`)
- **AND** the threshold and language detection criteria MUST stay aligned

### Requirement: AI insight batch inference order by ingestion time

`sortFeedItemsByNewestFirst` MUST order items by `firstSeenAt` descending (newest first), falling back to `pubDate` when `firstSeenAt == 0`. The batch worker MUST consume the pending queue in this order (via `workQueue.removeFirst()`), so inference runs from newest to earliest, matching the user's reading habit. This unifies the sort criterion with the 24h filter criterion (both use `firstSeenAt`).

#### Scenario: New batch items sorted before older pending
- **WHEN** a merge combines existing pending (older `firstSeenAt`) with new pending (newer `firstSeenAt`)
- **THEN** `mergeInsightPendingQueue` output MUST be sorted by `firstSeenAt` descending
- **AND** the worker MUST process newer items before older items

#### Scenario: Legacy items fall back to pubDate order
- **WHEN** some items have `firstSeenAt == 0` (legacy cache)
- **THEN** those items MUST be ordered by `pubDate` descending alongside items with `firstSeenAt > 0`
- **AND** the mixed ordering MUST remain deterministic

### Requirement: AI insight merge re-applies 24h window to carried-over pending

When `mergeInsightPendingQueue` merges `existingPending` (carried-over from a previous non-terminal worker exit, e.g. after AI inbox triage interrupted the batch) with `newPending`, the merge MUST re-apply the 24h time window filter to the entire eligible set (both existing and new). Items whose `effectiveTimeMs` (`firstSeenAt` preferred, `pubDate` fallback) falls outside the 24h window relative to the current merge time MUST be dropped from the merged queue. This prevents a carried-over item that aged past 24h between the previous batch start and the current merge from re-entering inference. The merge concatenation order (existingActionable + newActionable) MUST be preserved; only the 24h filter is added.

#### Scenario: Carried-over pending aged past 24h is dropped
- **WHEN** a previous batch was interrupted by inbox triage, leaving items in `pendingQueue` with `firstSeenAt` older than 24h relative to the current merge time
- **AND** a new batch merges `existingPending` (the aged items) with `newPending` (fresh items)
- **THEN** the aged items MUST be filtered out by the 24h window check
- **AND** only items within 24h MUST remain in the merged queue

#### Scenario: Fresh carried-over pending is preserved
- **WHEN** a previous batch was interrupted but the carried-over items still have `firstSeenAt` within 24h of the current merge time
- **THEN** those items MUST remain in the merged queue after the 24h filter
- **AND** they MUST be merged with `newPending` per the existing concatenation order

#### Scenario: Merge concatenation order preserved when 24h filter applied
- **WHEN** the 24h filter is applied during merge
- **THEN** the relative order of `existingActionable + newActionable` MUST be preserved (filter only drops items, does not reorder)
- **AND** the final sorted output MUST still use `sortFeedItemsByNewestFirst`
