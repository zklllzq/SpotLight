## ADDED Requirements

### Requirement: HDR badge on in-scope still images only

The system SHALL draw an HDR label at the top-start of in-scope still images (article body, fullscreen, table cells) when HDR will actually render. Video blocks and video covers MUST NOT show an HDR badge. Badge copy MUST go through DisplayCopyGateway / Display text components.

#### Scenario: HDR still shows badge

- **WHEN** an article body image is Ultra HDR and HDR display is on and capable
- **THEN** an HDR badge MUST appear at the top-start of the image

#### Scenario: Video cover has no HDR badge

- **WHEN** an in-article video cover is shown
- **THEN** no HDR badge MUST be drawn on the video component
