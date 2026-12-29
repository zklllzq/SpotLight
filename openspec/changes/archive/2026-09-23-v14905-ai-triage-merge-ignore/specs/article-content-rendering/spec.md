## ADDED Requirements

### Requirement: Article body PNG images do not leave bottom rectangles

Article-body PNG images, including transparent PNGs and already-cached images, MUST size their layout box to the decoded content. The page MUST NOT keep a taller HTML or 16:9 placeholder that shows large empty rectangles under the pixels. Opening the same article link later MUST still use this layout. The cache MUST NOT be wiped on upgrade. Cached stills MUST NOT gain a crossfade. Animated GIF MUST keep the existing animated path.

#### Scenario: Transparent PNG no longer shows bottom rectangles

- **WHEN** the user opens an article whose body contains a transparent PNG
- **THEN** the image block MUST not show large empty rectangles below the visible pixels

#### Scenario: Same link later still correct

- **WHEN** the user leaves and reopens the same article link after the new decode path exists
- **THEN** that PNG MUST still not show the bottom rectangles
- **AND** the image disk cache MUST NOT have been cleared as the upgrade step
