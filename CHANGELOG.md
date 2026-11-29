# Changelog

## 1.7.0 — 2026-11-29

Material Design 3 layout, visual hierarchy and immersive interaction refinement across every screen.

### Changed

- **Material 3 tonal shell & motion.** Upgraded dark tonal surface hierarchy and luminous jade primary pills (removing heavy borders from cards, inputs and badges), added subtle top hairline and pill active state on bottom navigation, and switched immersive scroll and chrome transitions to Material 3 emphasized easing without the 400ms reveal lag.
- **Discover & magazine detail.** Compacted the Discover header (removed redundant subtitle), upgraded search to a docked full-pill search bar, switched cover cards to borderless edge-to-edge covers, elevated the primary PDF download CTA in magazine details, and turned related magazines into a horizontal cover carousel.
- **Library, Downloads & Settings.** Upgraded Library search to a docked pill bar and Library cards to borderless edge-to-edge covers; added semantic tonal status pills in Downloads; made Settings stats interactive and consolidated Settings rows into clean Material 3 grouped cards with right-aligned value pills.
- **Reader, About & Storage Cleanup.** Unified tonal surfaces, full-pill page jump indicator, jade progress bar and grouped cards.

## 1.6.0 — 2026-11-10

A visual and interaction pass that brings Magazine Library in line with the other native
readers in the family, without changing the catalog transport or the download pipeline.

### Changed

- **Dark reading shell.** Near-black neutral surfaces, warm paper text, hairline cards and a
  jade accent. The launcher icon, dialogs, switches, inputs, About and the unfinished-file
  cleanup screen all follow the same theme.
- **Discover.** Compact title/subtitle, a single search row, chip filters, portrait cover
  cards that scale with the column count, and a slim page bar with previous / page-jump / next.
- **Library and Downloads.** Card rows with strokes, accent section labels, and a storage-aware
  Settings header with book, reading and downloaded totals.
- **Reader.** Tap the page to hide the header, page controls and system bars; a two-pixel
  progress bar shows the position in the issue. Page backgrounds now match the dark shell.
- **Manual site verification.** A dedicated card explains the Cloudflare step, keeps the real
  browser session below it, watches the challenge in the background and continues the
  interrupted catalog request or download automatically. "I have finished" forces an
  immediate check; the card can be reopened from a waiting download.

### Added

- Immersive scrolling on Discover, Library, Downloads and Settings: scrolling down collapses
  the top chrome and bottom navigation, scrolling up restores them.
- Pull-to-refresh on the Discover list for the current search, category, month and sort.
- Verification strings in all five UI languages.

### Fixed

- The page bar no longer wraps in longer translations.
- Dialog and settings text stays readable on the dark surface.

All notable changes to Magazine Library are documented here. The app follows semantic
versioning: `MAJOR.MINOR.PATCH`, with the Android `versionCode` derived as
`major * 10000 + minor * 100 + patch` (so 1.4.0 is 10400).

## 1.4.2 — 2026-10-18

### Changed

- Author information now uses only the GitHub account **@kongdayan**. The About screen, the
  READMEs and the security policy no longer contain a personal name or email address.
- The About screenshot was recaptured from the account-only build.

## 1.4.1 — 2026-10-18

### Fixed

- **Update checker.** 1.4.0 parsed the GitHub release response with the wrong JSON API, so
  *Check for updates* always failed. It now reads the release object directly. Version
  comparison moved into a small helper with unit tests for patch, minor and pre-release tags.

### Changed

- CI uses current action versions and Gradle 8.14.6.

## 1.4.0 — 2026-10-18

The first public, open-source release.

### Added

- **Five app languages** — English (default), Simplified Chinese, Japanese, Korean and
  Russian. Android 13+ uses the system per-app language picker; older versions get the same
  choice inside Settings → Language. All UI strings, including download errors and
  accessibility labels, are translated.
- **About screen** with the author (@kongdayan), source, releases, issue tracker,
  MIT licence, privacy and disclaimer notes, and a manual update check against GitHub
  Releases.
- **Adaptive launcher icon** with a monochrome layer for Android 13 themed icons, plus a
  dedicated notification icon.
- **GitHub Actions**: CI runs unit tests, lint, translation validation and release builds;
  tag releases publish universal and per-ABI APKs with a SHA-256 manifest.
- **Reproducible sideload signing** with a documented community key, so every release
  upgrades the previous install.
- English documentation with localized READMEs, architecture, build, release and privacy
  notes, issue templates and Dependabot.

### Changed

- User-visible strings now live in `res/values*/strings.xml`; Java no longer embeds Chinese
  UI text. The PDF reader, download service and file helpers report localized errors.
- Release builds ship three ABI-named APKs plus a universal APK. The app contains no native
  libraries, so every variant runs on every supported device; the universal APK is the
  recommended download.
- `versionCode` is derived from the version name; CI injects the name from the release tag.
- The download list uses a wider status column for longer translated labels.

### Fixed

- The reader no longer allocates a `RectF` on every frame.
- The browser refresh button now has an accessibility label.

## 1.3.0 — 2026-10-13

- Native Discover page built with Java views: search, categories, publication month, cover
  cards, details, same-series lookup, per-page sorting and fixed pagination. The WebView is
  only the data channel for the page the user requested.
- Browser fallback for verification pages, with an explicit "back to native" action.
- Clear download history without deleting PDFs or unfinished tasks.

## 1.2.1 — 2026-10-13

- Clearing records is idempotent across restarts and keeps unfinished downloads.
- Device regression coverage for history, deduplication and library integrity.

## 1.2.0 — 2026-10-12

- Library cover grid and list layouts, grouping by magazine, rename and grouping edits.
- Task details, pause and resume, conditional range requests and retry.
- Reader modes: single page and continuous scroll, pinch zoom and page jump.

## 1.1.0 — 2026-10-12

- Native download pipeline, MediaStore/SAF publishing, PDF validation and covers.
- Session-aware downloads: per-domain cookies and site preparation requests.

## 1.0.0 — 2026-10-12

- Initial Android client: WebView browsing, background PDF downloads, offline reader.

Historical verification notes live in [`docs/verification/`](docs/verification/).
