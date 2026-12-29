## ADDED Requirements

### Requirement: Structured parse failure forces unload on retry

When on-device structured generation fails because the model output has no JSON object, has JSON syntax errors, or has exhausted empty-shell recovery, the next retry for that slot MUST force unload according to `ResidencyRetryUnloadPolicy` even if residency skip-idle-unload is on. This MUST NOT change the existing empty-shell single cheap regenerate rule that keeps the model loaded for one regenerate.

#### Scenario: no_json_object retry unloads

- **WHEN** on-device structured parse fails with no JSON object or JSON syntax error
- **AND** the user or runner retries the same capability
- **THEN** retry preparation MUST force unload before reload
- **AND** MUST NOT rely on session reset alone under residency

### Requirement: Undeployed model slot copy points to MNN Zip import

When Main or Embedding is undeployed, the settings slot card MUST show the undeployed explanation that the user must import an MNN-architecture model Zip package, and the import action label MUST be the Zip import wording. Failure toasts for invalid packages MUST keep using existing validation messages.

#### Scenario: Undeployed slot wording

- **WHEN** the user opens the Main or Embedding slot card while undeployed
- **THEN** the secondary copy MUST tell the user to import an MNN-architecture model Zip package
- **AND** the import control label MUST name importing a model Zip package
