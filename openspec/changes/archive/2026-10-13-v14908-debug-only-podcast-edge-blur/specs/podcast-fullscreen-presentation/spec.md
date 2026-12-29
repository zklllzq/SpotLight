## ADDED Requirements

### Requirement: Full-screen background is a moving color field under a blur

The podcast full screen MUST show a moving color field behind the title, transcript, and controls. Article podcasts with a cover MUST derive that field from the article cover. Daily and topic podcasts, and article podcasts without a usable cover, MUST use one of several built-in multi-color sets. A given episode MUST keep the same set across later opens in this install. The color field MUST be inside the existing page sample, and a gaussian blur using that existing sample MUST sit above the colors and below the text so the text stays readable. Title, transcript, and controls MUST sit outside that sample. The transcript's top and bottom fades MUST reveal the blurred background the same way the unified panel fades reveal its plate, and MUST NOT paint a solid page-color band. The system MUST NOT add another sample-recording layer. The system MUST NOT use Haze, MUST NOT turn the glass into a flat tint, and MUST NOT remove press transforms to pay for this background.

#### Scenario: Article with a cover

- **WHEN** the user opens an article podcast that has a cover image
- **THEN** the full-screen background colors move and come from that cover
- **AND** a blur sits above those colors so the text can be read

#### Scenario: No cover uses a built-in set

- **WHEN** the user opens a daily podcast, a topic podcast, or an article podcast whose cover cannot be used
- **THEN** the background uses one built-in multi-color set
- **AND** opening that same episode again shows the same set

#### Scenario: No new sample layer

- **WHEN** the full-screen background and its blur are shown
- **THEN** they reuse the sample layer the page already records
- **AND** the screen does not start a second sample recording for this background

#### Scenario: Background edges keep moving and stay inside the page

- **WHEN** the full-screen background is shown, including in the landscape parent-child layout
- **THEN** the blur at the page edges shows the same moving colors as the middle, not a fixed rim color or a dark ring
- **AND** no background color is drawn past the page into the other pane or the side rail

### Requirement: Previous and next follow the episode on screen

Previous and next on the podcast full screen MUST move relative to the episode currently shown. When the player holds that episode, the player MUST switch tracks as before. When the player holds a different episode or nothing, the full screen MUST switch to the adjacent episode without changing the player, and pressing play MUST play the episode now shown. The switched episode MUST be written to the single shell-owned expanded-podcast state, so it survives switching between portrait and landscape.

#### Scenario: Skip while another episode is loaded

- **WHEN** the player holds episode A (paused or idle) and the full screen shows episode B
- **AND** the user taps next
- **THEN** the full screen shows the episode after B and the player still holds A
- **AND** pressing play plays the episode now shown

#### Scenario: Rotation after skipping

- **WHEN** the user skipped to another episode without playing and then rotates the device
- **THEN** the full screen still shows the episode the user skipped to

### Requirement: Covered tabs stop drawing while the portrait full screen is up

After the portrait podcast full screen has finished sliding in, the tab layers it completely covers MUST skip drawing. The system MUST keep those layers composed and MUST NOT unload them. Drawing MUST resume in the same frame the full screen starts to close. While an article, a panel, or a dialog is recording a frozen snapshot of the home, the covered tabs MUST keep drawing so that snapshot is not empty.

#### Scenario: Press on the full screen

- **WHEN** the portrait podcast full screen is fully open and the user presses a control
- **THEN** the covered podcast list is not drawn on that frame
- **AND** closing the full screen shows the list again without remounting it

#### Scenario: Snapshot still records the home

- **WHEN** an article, a panel, or a dialog opens while the portrait podcast full screen is up
- **THEN** the home snapshot records the tabs, not an empty page