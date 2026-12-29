# app-architecture-snapshot (delta)

## MODIFIED Requirements

### Requirement: Architecture snapshot documented

This change MUST include an architecture snapshot in the change design artifact describing UI component layering (unified / business / screen / panel shell), AppContainer as an assembly graph only, the three Activity-scoped owners, constructor injection via `*Dependencies` + Factory (no Hilt/Koin), file-size budgets (new files ≤ 500 lines), and the seven-stage overhaul. Full migration off AppContainer reads is **in scope**. Design MUST NOT list “full AppContainer migration” as an explicit non-goal.

#### Scenario: Developer reads design artifact

- **WHEN** a developer opens the change design document
- **THEN** they MUST find the layering, owner table, injection pattern, size budgets, and stage order
- **AND** they MUST NOT find a non-goal that forbids migrating AppContainer reads out of data/UI

### Requirement: Rotation remount state preservation architecture

The adaptive UI layer SHALL preserve in-page state across portrait/landscape remount. User-visible rotation and memory behavior MUST match the rotation pack recorded on the pre-branch mainline install. Sharing one settings L2 content composition between portrait and landscape is allowed. Changing BackHandler or substack push-pop **user-visible** routes is forbidden unless the rotation pack is updated with an explicit user decision.

#### Scenario: Remount does not reset hoisted list scroll

- **WHEN** a settings L2 page with hoisted list scroll rotates
- **THEN** main list scroll position SHALL remain as before rotation
- **AND** the rotation pack vs the pre-branch mainline install SHALL still pass
