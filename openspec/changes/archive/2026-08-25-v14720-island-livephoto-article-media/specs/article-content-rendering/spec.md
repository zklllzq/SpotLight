## ADDED Requirements

### Requirement: Table nested images use unified image and gallery hero

The parser MUST retain cell `<img>` URLs for tables such as the LeiPhone SenseNova U1.5 Lite article. `orderedMediaGalleryItems` MUST include table/inline images. Tap MUST open the existing fullscreen gallery. Enter/exit MUST use container-corner hero interpolation (`computeHeroDisplayRect`). Empty cells from dropped images, missing hero, or no-click thumbs MUST fail this version.

#### Scenario: Table image opens gallery with hero

- **WHEN** the user taps a table cell image in a parsed article
- **THEN** fullscreen gallery MUST open with mem-053 container morph and the image MUST be in the gallery item list

#### Scenario: LeiPhone table images not empty

- **WHEN** the LeiPhone industrynews fixture HTML is parsed
- **THEN** table cells that contain images in HTML MUST yield image URLs in TableBlock, not empty cells
