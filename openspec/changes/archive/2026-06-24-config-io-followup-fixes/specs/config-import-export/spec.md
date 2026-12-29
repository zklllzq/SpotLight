## MODIFIED Requirements

### Requirement: Streaming personal configuration import and export

The app MUST import and export personal configuration using streaming JSON (and ZIP bundle for podcasts) so that large `image_cache_data` and media payloads do not require holding the full config in heap memory.

#### Scenario: Large export completes without OOM

- **WHEN** the user exports configuration with hundreds of favorite articles and cached images
- **THEN** export MUST complete without process death and MUST write valid JSON (parseable `config.json` in ZIP)

#### Scenario: Import progress is monotonic

- **WHEN** import runs through decompress, parse, and apply stages
- **THEN** displayed progress percent MUST not decrease between stage updates

#### Scenario: Import and export progress reaches completion

- **WHEN** import or export completes successfully
- **THEN** the progress UI MUST show **100%** with the finish-stage label before the dialog dismisses
- **AND** progress during work MUST not be capped below 100% by UI or reporter clamps

## ADDED Requirements

### Requirement: Volc TTS API key import must not pollute history

Export MUST include `volc_engine_api_key` only when the user has explicitly saved a custom key; import MUST skip redundant Volc key writes.

#### Scenario: Round-trip without changing Volc key

- **WHEN** the user exports and re-imports configuration without editing the Volc API key field
- **THEN** the Volc API key history list MUST not gain a new entry

### Requirement: Not-interested image cache survives import

When `image_cache_data` is imported, URLs for not-interested feed snapshot covers MUST remain after import cleanup.

#### Scenario: NI cover cache after import

- **WHEN** the export includes `not_interested_feed_snapshots` with cover URLs and matching `image_cache_data` entries
- **THEN** after import the not-interested list MUST display covers from cache or snapshot URLs
