## ADDED Requirements

### Requirement: UI performance protection window for overlay and scroll fling

`UiPerformanceCoordinator.uiPerformanceProtected` SHALL be set to `true` during UnifiedDialog/UnifiedPanel open transitions, UnifiedMenu show, and horizontal chip scroll fling. The protection window SHALL be bounded: overlay visible + fling active + 280ms tail after dismiss/fling-end. PreVec SHALL yield (shrink batch size and increase encode gap) during the window but the main on-device LLM inference SHALL NOT be paused. After the window closes, PreVec SHALL resume full batch within one scheduler tick.

#### Scenario: Dialog open sets protection window

- **WHEN** a UnifiedDialog open transition begins
- **THEN** `uiPerformanceProtected` SHALL be set to true
- **AND** PreVec SHALL shrink batch/increase gap
- **AND** main LLM inference SHALL continue

#### Scenario: Protection window closes after dialog dismiss

- **WHEN** a UnifiedDialog dismiss transition completes plus 280ms tail elapses
- **THEN** `uiPerformanceProtected` SHALL be set to false
- **AND** PreVec SHALL resume full batch

#### Scenario: Horizontal fling sets protection window

- **WHEN** a horizontal chip row fling is active
- **THEN** `uiPerformanceProtected` SHALL be true
- **AND** SHALL end fling-end + 280ms

#### Scenario: NPU inference not paused by protection window

- **WHEN** a protection window is active and on-device LLM inference is running on NPU
- **THEN** the main LLM inference SHALL NOT be paused or preempted
- **AND** only PreVec batch/gap SHALL yield
