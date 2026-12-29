## MODIFIED Requirements

### Requirement: Sidecar upgrade recompute strategy

On an upgrade that changes `FORMATTER_VERSION` or sidecar schema, a covering install MUST register a display-copy migration in the version-aware upgrade plan. The data probe MUST select only sidecars whose formatter/schema version or raw fingerprint requires rewrite. All selected article and Feed sidecars MUST be rewritten before the home feed becomes reachable. Progress MUST be shown in the cold-start brand shell, not a centered upgrade dialog. A new install MUST NOT run this rewrite. An app-version change without formatter/schema change MUST NOT trigger a corpus rewrite. Per-link fingerprint mismatch on article open MAY still recompute that article only.

#### Scenario: Covering upgrade finishes rewrite before home
- **WHEN** the user upgrades from a build with formatter version 1 to a build with formatter version 2
- **THEN** the version-aware upgrade plan MUST include stale article and Feed sidecars that still have raw
- **AND** the home feed MUST NOT become reachable until selected rewrites finish
- **AND** the cold-start brand shell MUST show this work in overall progress

#### Scenario: Covering upgrade does not change display-copy format
- **WHEN** app version changes but formatter and sidecar schema remain current
- **THEN** the upgrade plan MUST NOT run a full display-copy rewrite
- **AND** unchanged sidecar files MUST NOT be rewritten

#### Scenario: New install does not scan
- **WHEN** the user opens a fresh install
- **THEN** the system MUST NOT run a covering-install sidecar rewrite

#### Scenario: First open after fingerprint mismatch
- **WHEN** user opens an article whose sidecar lacks or mismatches fingerprint
- **THEN** Gateway MUST recompute blocks for that link only
- **AND** MUST persist updated sidecar before rendering completes

### Requirement: New install skips corpus rewrite

A fresh install MUST NOT show database-upgrade progress and MUST NOT scan or compute a display-copy corpus. The first refreshed items MUST use the fresh-save window. The normal LightSpot cold-start brand shell MAY still appear as part of every cold start.

#### Scenario: Fresh install first launch
- **WHEN** the app is a new install with no prior version
- **THEN** database-upgrade progress MUST NOT appear
- **AND** the app MUST NOT compute display copy for an empty or not-yet-saved corpus
