## ADDED Requirements

### Requirement: Product surface mirrors model Zip import wording

The product surface catalog MUST stay bidirectional with the CLI catalog for the model Zip import settings action after the label change.

#### Scenario: Bidirectional sync after label change

- **WHEN** the model Zip import settings label is updated
- **THEN** product surface and CLI catalog MUST both reflect the new label for that action
- **AND** guards that lock catalog sync MUST remain green
