## ADDED Requirements

### Requirement: Podcast encoding prefers xHE-AAC at fixed 128 kbps

Podcast TTS audio encoding MUST attempt `c2.android.xheaac.encoder` first at **128000 bps**. The encoder selection MUST log the chosen codec name for diagnostics. Bitrate MUST NOT be reduced below 128 kbps in this change.

#### Scenario: xHE-AAC selected when available

- **WHEN** `AudioEncoder` runs on a device where `c2.android.xheaac.encoder` is listed and creatable
- **THEN** encoding MUST use that codec
- **AND** `KEY_BIT_RATE` MUST be `128000`

#### Scenario: Fallback when xHE-AAC unavailable

- **WHEN** xHE-AAC encoder creation fails
- **THEN** the encoder MUST fall back to the existing QTI hardware AAC path when available
- **AND** if hardware AAC fails, MUST fall back to `c2.android.aac.encoder` software AAC at 128 kbps

#### Scenario: Unit test locks encoder order

- **WHEN** `AudioEncoderTest` runs without a device encoder
- **THEN** tests MUST assert the documented preference order and fixed bitrate constant
- **AND** MUST NOT require connected Android tests
