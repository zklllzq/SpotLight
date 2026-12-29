## ADDED Requirements

### Requirement: Visible captcha WebView recreate does not blindly expire WAF cookies

When elevating a WAF human captcha to the visible dialog, the host MUST continue to create a new full-viewport WebView (MUST NOT move the 1dp silent WebView into the dialog). Whether to expire AWS WAF token cookies before load MUST be decided by `ArticleWafUnlockPolicy` with real branching; the WebView layer MUST NOT unconditionally expire on every visible create.

#### Scenario: Policy gates expire on visible recreate

- **WHEN** a visible captcha WebView is created
- **THEN** cookie expiry MUST follow Policy decision for that challenge state
- **AND** the host MUST NOT use movable content to relocate the silent 1dp WebView into the dialog

### Requirement: Non-HTML challenge resources exit empty DOM keep-visible loops

When the main challenge resource is non-HTML (for example `application/pdf`) or otherwise not a document that can complete via HTML DOM polling, Policy MUST end the visible keep-alive empty-poll loop and either complete via cookie-backed fetch or fail with a clear tip. The system MUST NOT keep polling empty DOM indefinitely for that class of resource.

#### Scenario: PDF stops empty DOM keep-visible

- **WHEN** the challenge main resource is classified as non-HTML such as PDF
- **THEN** the system MUST NOT keep visible captcha open solely on empty DOM poll rounds
- **AND** MUST complete or fail through the Policy-owned non-HTML path

### Requirement: Client-render failure shells are not persisted as article body

Browser-rendered HTML that is a client application error or diagnostic shell (boot/download failure, diagnostics stage without readable article structure) MUST NOT be treated as ready article HTML and MUST NOT be successfully persisted as full text. Such outcomes MUST go through the client-render failure path.

#### Scenario: BootError shell not saved

- **WHEN** browser rendering produces a diagnostic or boot-error shell without readable article structure
- **THEN** Policy MUST NOT mark the document article-ready
- **AND** the engine MUST NOT persist that HTML as successful full text

### Requirement: In-app PDF reader keeps reading position and unified chrome

When an article body is an in-app PDF, the reader MUST fill the article content area with content padding under the top bar and above the navigation bar so content can scroll under frosted chrome. Page indicator and scrubber MUST use the unified scroll indicator (fade only). Back-to-top MUST use the unified control with the same scroll duration as article lists, and MUST stop fling before scrolling to the top. Across portrait/landscape remounts of the same open article, reading-line page and in-page fraction MUST be restored without flashing a non-PDF title page or alpha-hiding the viewer. Closing the article from all surfaces MUST clear the session; release of the held document MUST wait until exit animation hosts detach. Release builds that use reflection into the PDF library MUST keep reflected member names under R8.

#### Scenario: Rotation restores reading line without title flash

- **WHEN** the user rotates while a PDF article remains open
- **THEN** the reader MUST reopen at the remembered reading-line page and in-page fraction
- **AND** MUST NOT briefly show a non-PDF title-only body before the PDF

#### Scenario: Back to top matches list motion and stops fling

- **WHEN** the user taps back-to-top during or after PDF scrolling
- **THEN** any fling MUST be stopped
- **AND** scroll-to-top MUST use the unified back-to-top duration and easing
