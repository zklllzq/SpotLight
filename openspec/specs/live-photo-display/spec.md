# live-photo-display

## Purpose

Live Photo detection, playback, HDR coexistence, RSS byte preservation, and fullscreen controls for in-scope article and gallery images.

## Requirements

### Requirement: Detect and play vendor Live Photo families

The system SHALL detect and play Apple Live Photo, Google Motion Photo, Huawei, Xiaomi, OPPO/vivo, and HarmonyOS live/motion stills for in-scope images. Debug APK MUST embed at least one redistributable fixture per family. Detection failure for a claimed family MUST fail that family's QA. Unknown containers MUST show a static cover and MUST NOT count as pass.

#### Scenario: Google Motion Photo long-press plays

- **WHEN** an in-scope image is a valid Google Motion Photo and the user long-presses
- **THEN** the motion video MUST play, end on the last frame, and return to the cover frame on release

#### Scenario: Playback error fails vendor row

- **WHEN** a claimed vendor sample is detected but motion decode/playback fails
- **THEN** the UI MUST return to the cover without crashing, and that vendor's QA row MUST fail

#### Scenario: Debug page does not use feed

- **WHEN** QA verifies Live Photo
- **THEN** verification MUST use the debug settings Live page embedded samples and MUST NOT require an in-feed article

### Requirement: RSS and article fetch keep Live and HDR bytes

RSS/article ingestion SHALL keep original image bytes so Live Photo and HDR stills remain detectable. Parse of in-scope article images SHALL NOT be size-capped for this version (CEO `s3-unbounded`). Detection or playback failure still follows the vendor matrix rules.

#### Scenario: RSS Live still plays

- **WHEN** an in-scope article image arrived via RSS/feed fetch and is a valid Live container
- **THEN** long-press MUST play motion the same as debug fixtures

### Requirement: Live follows HDR switch without whole-window HDR

When HDR display is enabled and the device is capable, Live cover and playback MUST use the existing per-layer / fullscreen gallery HDR path. MainActivity MUST remain SDR. The system MUST NOT disable Live to keep HDR, or disable HDR to keep Live, while the HDR switch is on. When the HDR switch is off, HDR MUST fall back to SDR and Live MUST still play.

#### Scenario: Switch off plays Live in SDR

- **WHEN** HDR display is off and the user long-presses a Live image
- **THEN** motion MUST play in SDR and MUST NOT open MainActivity in window colorMode hdr

### Requirement: Fullscreen Live play button

Fullscreen image overlay MUST show a `UnifiedCircleButton` Live play control to the left of the save button with spacing. Tap MUST play motion and return to the cover frame when finished.

#### Scenario: Play button left of save

- **WHEN** the fullscreen overlay is shown for a Live image and hero progress is complete
- **THEN** a UnifiedCircleButton MUST appear left of save with gap, and save MUST remain a UnifiedCircleButton
