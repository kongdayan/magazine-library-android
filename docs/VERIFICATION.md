# Verification

This page records what has actually been checked and what remains unverified. The project
publishes APKs for sideloading; it does not claim store-level certification.

## 1.6.0 — local candidate

- Honor BKQ-AN00 (Android 17, API 37, 1256×2760, font scale 1.15, zh-CN) received the signed
  1.6.0 / 10600 release over the previous 1.5.22 install. Data was preserved.
- Checked on the device: dark discover list (27 live results), portrait cover cards and the
  48 dp previous / page-jump / next bar; detail summary, category badge and PDF row; empty
  Library and Downloads; Settings totals card, switches, chips and the dark language dialog;
  website mode and the return-to-native toolbar; hidden WebView no longer appears in the
  native accessibility tree.
- Immersive scrolling collapses the discover title/search/status, page bar and bottom
  navigation on a touch scroll and restores them after scrolling up. Pull-to-refresh is
  wired to the current list route.
- Unit tests 16/16, lint 0 errors, and `scripts/check-translations.py` reports all five
  locales matching 384 English strings.
- The manual verification card was exercised through its normal browser/return path but no
  live Cloudflare challenge occurred during this run, so a real challenge hand-off and a
  real PDF transfer remain to be re-checked on the website. The card keeps the WebView
  session, polls challenge markers at 1 s, flushes cookies and resumes the interrupted
  catalog request or download; "I have finished" forces a check.
- Artifact: `dist/MagazineLibrary-1.6.0-universal.apk`,
  SHA-256 `46739a415e40c0592c3f3087737245061020fcd6a5597767575a71858a579c04`.

## 1.5.21 — local candidate

- Frozen-artifact A/B on emulator-5554 uses the same 1200 owned records and distinct
  covers, five queries, three passes and three runs per artifact. Each has 45 input-to-draw
  observations (15 traced / 30 untraced): median 182.96 → 32.09 ms, p95 186.80 → 35.43 ms.
  This measures matching native OnDraw, not physical display presentation or phone speed.
- Perfetto places the baseline worker start 161–173 ms after input, while its query work
  averages 4.53 ms. Removing only the fixed input delay retains the existing background
  query and recycled-row architecture. Both traces include all 15 complete search spans
  with no nonzero error/data-loss/drop counters; there are no captured main-thread decodes.
- A delayed-worker probe reproduces an obsolete issue drawn as settled results in 1.5.20
  after typing a different issue. The same probe on frozen 1.5.21 rejects the old result and
  shows the new issue. Initial bound views remain six; correct covers, clear/no-results,
  final-book reachability and reader-return anchors pass in the 1200-record runs.
- Three library layouts pass actual soft-keyboard visibility/dismissal, stable focus and
  cursor, query/anchor recreation, recovery and accessibility targets. Rename/group/retry,
  retained PDF bytes/page, download filtering/history clearing and all 17 strict UX gates
  pass. Unit tests are 16/16, five locales match and lint reports 0 errors / 18 warnings.
- The delayed-query test wrapper's initially retained empty database is ownership checked,
  journaled and removed. A unique-name/finally cleanup fix passes a further candidate probe.
  Final cleanup removes 25 owned external paths and the sidecar/provider, restores original
  records/PDFs/preferences/grants/captured system settings, and preserves the four original
  external paths. SDK bytes equal delivery; both signers match 1.5.20. No phone is used.
- This does not repeat a real-site transfer or Cloudflare challenge. Current phone/OEM UI,
  normal reader loading/fallback, network replacement and remaining storage boundaries
  remain in the open audit.

See [round 21 evidence](ux-evidence/20261026-r21-verification.json),
[review](ux-evidence/20261026-r21-review.md),
[scoped source diff](ux-evidence/20261026-r21-implementation.diff) and the
[completion audit](UX-COMPLETION-AUDIT.md). The overall goal remains active.

## 1.5.20 — local candidate

- Frozen 1.5.19 loses a selected document after a foreground kill during replacement
  validation. Reopening the same book requires selection again, while a 192,512-byte
  validation partial and one unreferenced persisted read grant remain. The original book
  URI, title, collection and page are intact. The initial driver expected Reader rather
  than Library after launch; the same live workflow was continued without reseeding, and
  a system process-death event plus the reopened book provide the baseline evidence.
- Final 1.5.20 writes an app-private atomic pending choice before copying, restores it on
  the reader worker, guards relink by operation token/original URI and distinguishes selected
  PDF validation from ordinary opening. Active validation copies are protected; interrupted
  inactive copies are pruned. Pending choices participate in read-grant reference checks.
- Final frozen SDK bytes pass two ordinary main-process kills: foreground validation and
  HOME then kill. The real system document picker supplies the read grant; a separate test
  provider streams the PDF and survives both deaths. Reopening the same book resumes the
  selection without choosing again, retains personal identity and clamps page six to index
  two of the shorter three-page PDF. The selected file hash matches. No pending record or
  validation copy remains after success. Main instrumentation runs only for setup and
  inspection after the ordinary visible result.
- Back during validation keeps the original URI/page and clears the pending choice, cache
  and unused read grant. A separate four-gate policy check verifies pending-only grant
  retention, disk identity restoration, rejection of a changed book and finished-unused
  grant release. The source and release manifest add no permission/provider/dependency.
- Three file-recovery layouts pass real picker cancellation/invalid PDF/parent recreation,
  metadata/page retention, rename/reopen, confirmation restoration, instrumented download
  recovery, one-book identity, stale-file rejection and grant cleanup. Three reader layouts,
  reader position/reopen/rotation and 17 strict native UX gates also pass. A test-only picker
  fallback switches from the remembered non-searchable provider to Downloads; its earlier
  failure is retained. A generated noise image makes the test PDF large enough to interrupt;
  that block is document content, not a rendering defect.
- Unit tests are 16/16, all five locales match (361 English / 356 translatable localized
  strings), lint is 0 errors / 18 warnings and static triage remains unchanged across
  50 production files. Both signers match 1.5.19; installed SDK bytes equal delivery.
  Twenty owned external paths, private fixture/pending/validation state and the test
  sidecar/provider are removed. Original records/PDFs/preferences/grants and captured
  system settings match. No physical-phone operation occurs.
- This does not prove ordinary network-replacement process interruption, normal reader
  fallback/loading interruption, unresponsive providers, result/grant-before-journal or
  power-loss boundaries, other Android/OEM versions or current physical UI. No real
  Cloudflare challenge or MagazineLib/VK transfer is repeated or automated.

See [round 20 evidence](ux-evidence/20261026-r20-verification.json),
[review](ux-evidence/20261026-r20-review.md),
[URI-permission lifecycle](ux-evidence/20261026-r20-permissions.md),
[scoped source diff](ux-evidence/20261026-r20-implementation.diff) and the
[completion audit](UX-COMPLETION-AUDIT.md). The overall goal remains active.

## 1.5.19 — local candidate

- A frozen 1.5.18 ordinary public-HTTPS run retains 268,416 bytes after a main PID kill,
  resumes into a matching 32,453,129-byte / 1,310-page PDF, and exposes a navigation gap:
  its completed-task detail has only Copy and Close. Version 1.5.19 adds direct native
  Continue, Retry, Open page, Verify and Read actions using the current task state.
- Visual review rejects an intermediate candidate's partially clipped neutral Copy button
  in Russian 2x short landscape. The final UI puts wrapping Copy inside the scroll body
  and keeps Close as the single native footer. API 33+ also avoids a duplicate app toast
  beside the platform clipboard preview; the legacy feedback branch is source checked.
- Final delivered SDK bytes pass one ordinary public-HTTPS process kill: 262,144 partial
  bytes survive, the new PID shows Paused, detail Continue completes the exact source hash,
  detail Read opens the same 1,310-page PDF, and Back returns to the completed task. The
  host CONNECT tunnel slows encrypted traffic to Adobe's public sample without decrypting
  TLS, installing a CA or changing app policy. Main-app instrumentation is absent during
  the workflow; setup owns the task, and inspection occurs after the visible result.
  Two intermediate process runs are retained separately and excluded from final-run counts.
- Three detail layouts pass ten asserted gates each, including actual finger input and
  complete >=48dp targets. Continue/Retry use the same task; Read opens its book; Waiting
  remains Waiting and Auth opens a manual browser surface. A status changed after dialog
  loading updates the available action, and a removed task is not recreated. Copy matches
  the selected URL and keeps the dialog; the prior clipboard is restored in memory.
- Normal storage recovery repeats actual folder picker/regrant and instrumented background
  Range resume. Forms/file management and all 17 strict native UX gates pass. Unit tests
  are 16/16, five locales match and lint is 0 errors / 18 warnings. Production-only static
  triage remains P0=0/P1=2/P2=15/P3=0 across 50 files. Downloader, Store and HTTPS policy
  are unchanged; test classes/providers and the TLS asset are absent from the product APK.
- Both signers match 1.5.18; installed SDK bytes equal delivery. Twenty-one owned external
  paths, one verified-empty folder, private fixtures/checkpoint and the test sidecar/provider
  are removed. Original SDK records/PDFs/preferences/grants and captured system/proxy states
  match. The peer emulator remains running. The known phone is absent; no phone operation
  or current physical UI verification occurs.
- This proves a seeded public-sample task's network recovery, not MagazineLib/VK click-title,
  redirect/session expiry or a real Cloudflare challenge. The opaque tunnel does not log
  exact HTTP Range headers. Reader loading/replacement interruption, creation/power-loss
  boundaries, other providers/API versions and current OEM behavior remain open.

See [round 19 evidence](ux-evidence/20261026-r19-verification.json),
[before/after review](ux-evidence/20261026-r19-review.md),
[exact UI diff](ux-evidence/20261026-r19-implementation.diff) and the
[completion audit](UX-COMPLETION-AUDIT.md). The overall goal remains active.

## 1.5.18 — local candidate

- Frozen 1.5.17 reproduces an orphan partial after saving elsewhere with a revoked old
  folder grant and removing the owning book through native UI. The private ownership
  record remains, but Settings has no route to manage it. Final 1.5.18 adds a counted
  Settings entry and private native cleanup page, including an explicit keep-file option.
- Ordinary UI with the real system folder picker rejects a different folder without
  changing the record, partial file or persisted-grant count. With the original task already
  removed, `am kill` terminates the background main PID behind the picker. Returning its
  result starts a different PID, restores the pending action, cleans the tracked partial,
  refreshes Settings and returns persisted grants to zero. Main-app instrumentation runs
  only afterwards for inspection. The independent test provider is not in the shipped APK.
- Three cleanup layouts pass nine asserted gates each: normal Chinese and narrow/short
  Russian at 2x text. Actual touches have full visibility and >=48dp targets. Same-name
  untracked PDFs remain unchanged. A library reference added after the row was displayed
  protects that PDF's hash, two-page readability and complete metadata. Record-only removal
  keeps physical bytes; cancellation and a recreated confirmation retain the pending choice.
- The final SDK bytes also pass four ordinary save scenarios containing five process kills,
  actual folder selection/regrant, background HTTP Range resume, forms/file management and
  all 17 strict integration gates. Selected-response paging makes one chosen request and
  does not automatically request more pages. Network regressions use instrumented owned
  HTTPS fixtures; ordinary process tests isolate local saving and system-picker recovery.
- Unit tests are 16/16, five locales match, lint is 0 errors / 18 warnings. Both signers
  match 1.5.17. SDK-installed bytes equal the delivered community APK. Eighteen owned
  external paths, two verified-empty folders, private fixtures and the test sidecar/provider
  are removed. Original records, PDFs, preferences, grants and captured system settings
  match. The peer emulator remains running. The known phone is absent; no phone operations
  or current physical UI verification occurred.
- Ordinary network-transfer process recovery, other providers/API versions, the
  create-before-journal gap, power loss, external file modification identity and current
  OEM walkthrough remain open. No real-site download or Cloudflare challenge was repeated.
  The legacy receiver permission is source/manifest checked, with API 35 runtime coverage.
  Earlier harness failures and their test-only fixes are retained in the round review.

See [round 18 evidence](ux-evidence/20261026-r18-verification.json),
[UX review](ux-evidence/20261026-r18-review.md),
[scoped security diffs](ux-evidence/20261026-r18-security-alignment.md) and the
[completion audit](UX-COMPLETION-AUDIT.md). The overall goal remains active.

## 1.5.17 — local candidate

- Frozen 1.5.16 reproduces a save interruption: a 1,787,111-byte validated local PDF is
  copied into SAF, the ordinary app PID is killed, and a 323,584-byte partial output remains.
  Restart labels it Paused; retry creates a second document. The first partial is orphaned.
- Final frozen 1.5.17 passes four ordinary-app scenarios containing five actual process
  kills: repeated saving interruption, change to default Downloads, revoked old-folder
  permission followed by saving elsewhere, and removing the interrupted task. The separate
  test-APK storage provider remains alive. Retry reuses one destination and published SHA-256
  matches the source. No instrumentation is active in the main app during those flows.
- Interrupted complete local PDFs appear as Awaiting save. An unavailable old output does
  not block a new destination; its ownership record remains deferred. After reauthorization,
  cleanup verifies both the old partial and private reservation are removed. Removal also
  deletes the unfinished task, complete local part and its pending output. Terminal row/hash
  inspection is performed only after the ordinary workflow, not in place of it.
- Storage recovery passes normal Chinese and narrow/short Russian windows at 2x text.
  The normal profile additionally uses the real system folder picker, revokes/regrants that
  owned directory and verifies background HTTP range resume. These network regressions use
  the instrumented test TLS fixture; they are separate from the ordinary save-process proof.
  File/form management and all 17 strict integration gates pass. Unit tests are 16/16,
  lint 0 errors / 18 warnings, and all five locale resources remain consistent.
- Both APK signers match 1.5.16. SDK-installed bytes match the delivered community APK;
  test provider/control/driver classes are excluded. Fourteen owned external paths, an empty
  owned system directory, private fixture/reservation data and the test APK/provider are
  removed. Original records, PDFs, preferences and grant digests match. Captured system
  settings and the peer emulator are preserved. No physical-phone operation occurred.
- This round preloads a complete PDF to isolate saving; it does not prove ordinary process
  recovery during a real network transfer. Physical/OEM behavior, other providers/Android
  versions, the create-before-journal gap, power loss and general deferred-output management
  remain open. A real Cloudflare challenge and real-site downloads were not repeated.

See [round 17 evidence](ux-evidence/20261026-r17-verification.json) and the
[completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.16 — local candidate

- The frozen 1.5.15 baseline already preserves ordinary single/continuous reading position.
  Actual process death exposes a jump-editor defect: selection changes from 1–2 to 0–2,
  input focus is lost, and the visible keyboard does not return. The range error is visually
  retained but absent from the input accessibility node.
- The final 1.5.16 SDK bytes pass five ordinary process-death cases: zoomed single reading,
  continuous reading with a 2100x1260/2x-text window change while dead, invalid selected jump
  input, a collapsed cursor with deliberately hidden keyboard, and the reading-mode picker.
  Each old PID is confirmed gone after HOME + `am kill`; a separate sidecar drives the
  unchanged task after a different PID resumes. Single-page viewport pixels match exactly.
- Restored editing retains selection/focus/IME/error, clears accessible validation when
  edited, submits the corrected page, and hides the keyboard. Fresh/cancelled dialogs do
  not retain stale drafts. A hidden IME stays hidden; choosing the current restored reading
  mode closes its picker without changing the reading point.
- Three native reader journeys pass normal Chinese, 320dp-wide Russian at 2x text and
  800x430dp Russian landscape at 2x text. Keyboard/input/actions remain reachable. Position,
  close/reopen, mode changes and rotation pass. All 17 integration booleans are asserted by
  the host, including selected-response pagination. The journey's phase argument initially
  used the wrong name; raw evidence keeps its reported `baseline` phase. These 17 checks
  execute the same paths, and the completed workflow was not replayed just to rename it.
- Build, 16 JVM tests, five-locale checks and lint (0 errors / 18 warnings) pass. Both local
  APK signers match 1.5.15; the SDK-installed bytes match the delivered community APK.
  Fourteen owned external paths, the private PDF/row/checkpoint and test sidecar are removed.
  Original records, PDF digests, preferences and system settings are preserved. The peer
  emulator remains running; no shared ADB restart or physical-phone operation occurred.
- This round does not repeat the real-site search/download workflow or encounter a real
  Cloudflare challenge. Physical 1.5.16 UI, other Android/IME variants, individual soft-key
  typing, reader loading/replacement interruption and transfer/storage process interruption
  remain open. The complete UX goal remains active.

See [round 16 evidence](ux-evidence/20261026-r16-verification.json) and the
[completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.15 — local candidate

- Frozen 1.5.13 contains the native Art row but the composed screen exposes only 27 of its
  483 expected text-ink pixels. The final artifact passes nine aligned native/screen label
  comparisons at 100%, across Chinese normal and Russian narrow/short windows at 2x text.
  Each case sends stylus events and a native handwriting request, hides the IME with Back,
  then verifies finger focus, IME text commit and an actual finger tap on the category label.
  Handwriting remains enabled; no handwriting preference is disabled. This does not test
  recognition of handwriting or tapping individual software keys.
- A docked keyboard in short landscape originally leaves the list at zero height. Compact
  Close now sits beside the field, and the entire native footer wrapper is removed while
  space is scarce. The list retains a visible 48dp row; after keyboard hiding, ordinary
  spacing and wrap-content height return. The final compact Close receives a real finger
  tap, dismisses picker/IME and stays closed after recreation.
- Explicit stylus testing rejected the intermediate 1.5.14. Runtime warnings proved that
  the platform Back registrations were ignored without manifest opt-in. Version 1.5.15
  enables them, bridges MainActivity navigation and keeps dialog Back ownership stable.
  Three full editor journeys retain draft, selection, inline error and exact 640px offset.
  Actual System Back now covers detail-to-list, website-to-native and Settings-to-Discover.
- All 17 strict UX gates, real search/detail/page two and 12/12 native covers pass against
  the delivered SDK bytes. Unit tests are 16/16; lint is 0 errors / 18 warnings. The added
  GestureBackNavigation warning points to the guarded API <33 fallback; modern paths use
  platform callbacks. Five locale resource counts are unchanged.
- The owned emulator process exited during a screenshot pull. Only that already-exited AVD
  was started again, without wiping data or restarting shared ADB. Records/PDFs/preferences
  match the initial inventory; the peer emulator remained running. Final checks ran against
  the same signed artifact, and 60 owned paths plus the sidecar were removed. Four original
  external fixture directories remain. Display, font, animation and app locale are restored.
- The physical phone remains absent from ADB/mDNS. Current phone UI, older Android/other IMEs,
  actual soft-key typing, reader/transfer/storage process interruption and real manual
  Cloudflare remain open; the whole UX goal is not complete.

See [round 15 evidence](ux-evidence/20261026-r15-verification.json) and the
[completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.13 — local candidate

- The frozen 1.5.12 default-IME run reproduces a handwriting toolbar overlapping the manual
  month field. The date input type now preserves YYYY/MM entry, inline validation, selected
  text and restored draft without that month-field overlap. Digits and slash are entered
  through instrumentation key events; a visible soft date keypad was not touch-typed.
- The date-only candidate also reproduces a real Back defect: one Back closes the category
  dialog while a floating IME is visible. The final dialog handler first hides the IME and
  retains the editor/query/focus. When the IME is hidden, Back closes the dialog normally;
  recreation does not reopen it. The strict focus assertion was retained.
- Full editor journeys pass twice with unchanged default IME preferences, then in narrow
  and short Russian windows at 2x text/reduced motion. Draft, selection, error, exact 640px
  offset, sorting, browser handoff and ordinary WAITING state survive recreation. No
  handwriting setting is disabled; changed display/font/locale/animation values are restored.
- The final delivered bytes pass all 15 strict UX gates. Real Home Networking search returns
  12 cards with 12 loaded covers, the selected PDF anchor title and explicit page two.
  Search/paging keep the browser document; controlled requests do not traverse page three.
- Build and 16 unit tests pass; lint remains 0 errors / 17 warnings. Both signing certificates
  match 1.5.12. Installed SDK APK SHA-256 matches the packaged universal APK. Original
  records/PDFs/preferences are unchanged, 27 owned external paths are removed, four older
  fixture directories remain and the test sidecar is uninstalled.
- The physical phone is absent from ADB/mDNS; 1.5.13 is not installed or UI-verified there.
  The category text field can still be overlapped by the floating handwriting toolbar.
  Reader/transfer/storage process interruption and real manual Cloudflare remain open.

See [round 14 evidence](ux-evidence/20261026-r14-verification.json) and the
[current completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.12 — local candidate

- The frozen 1.5.11 baseline reproduces eight covers stuck on Retry after restoring saved
  cards with a delayed browser document. Once the document becomes ready, zero covers load.
  The candidate queues all eight without active requests or retry buttons, then loads eight
  actual bitmaps automatically, one request each. Card identity and the exact 400px list
  position are retained; no unselected catalog page is requested.
- Normal Chinese with animations enabled, narrow Russian at 2x text and short Russian with
  reduced motion each pass both lifecycle and cover-pipeline journeys. Active navigation
  aborts and resumes once without an error flash; genuine HTML/image failure still requires
  explicit retry. Four-job limits, shared-URL deduplication, cache reflow, stale-image rejection
  and image-error isolation from authentication remain verified.
- Three ordinary-app process kills on real returned home-list data preserve the same task,
  draft and magazine across original, wide and large-text narrow windows. Visible covers
  recover automatically: 6, 4 and 1 ready, respectively, with zero visible waiting/failed covers.
  This checks visible images; it does not claim that all page images have completed after
  every process kill. Real search/detail/page-two and the separate 12-cover probe pass.
- Strict 15-gate UX checks pass. Full editor restoration, including the exact 640px offset,
  passes with text keyboard mode. A separate default-IME run preserves page/draft/scroll but
  fails in the month editor: the floating handwriting toolbar overlaps the dialog's left
  edge. The raw failure and screenshot are retained. The temporary handwriting test setting
  is restored; default handwriting interaction remains an open UI issue.
- Build and 16 unit tests pass; lint reports 0 errors / 17 warnings. Signed universal/HONOR
  APKs retain their prior certificates. The final artifact is installed and hash-verified
  on the SDK device. The physical phone is absent from ADB and mDNS, so 1.5.12 installation
  and its current physical UI remain pending. Last physical retention evidence is the initial
  1.5.11 candidate's unchanged eight records/PDFs/settings.

See [round 13 evidence](ux-evidence/20261025-r13-verification.json). Reader/transfer/storage
process interruption, real manual Cloudflare verification and the remaining full journey
are still open in [the completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.11 — local candidate

- Controlled 48-card baseline/candidate comparison reproduces a lost issue across two to
  four columns, then verifies identity/relative-point restoration within 0.5px through six
  layout transitions and detail/back. The original 640px editor-restoration gate also passes after correcting a 12px regression found during this round.
- The ordinary, non-instrumented app survives three actual background process kills. Each
  case confirms the old PID disappeared, a new PID resumed the same retained task, and the unsubmitted
  search draft and visible real-site magazine were retained. Cases cover unchanged geometry,
  2100x1260 while dead, and 840x1680 with 2x text while dead. The sidecar driver runs in its
  own process; every UI operation checks that the app PID is unchanged.
- These process cases use returned real home-list content. An earlier selected search hit
  network failure and kept the previous cards with retry; it was not counted as successful
  search or as an authentication challenge. Initial helper/cache/hidden-WebView/startup and
  overlapping-run failures were rejected; the final host driver holds an exclusive run lock.
  An interrupted emulator transport was recovered and its private checkpoint/display state
  restored before the successful run. No global ADB restart was used.
- Build and 16 unit tests pass; lint reports 0 errors / 17 warnings. A same-signature HONOR
  1.5.10 → 1.5.11 upgrade retains all fields of eight records, all eight PDF content hashes,
  and all app settings. The initial installed bytes match the archived first-candidate HONOR APK. Its sidecar was
  removed and system states restored. The phone disconnected before the final 12px correction
  could be reinstalled; the final fixed artifact is verified on the SDK device only, and
  current physical UI remains untested.
- Final selected-response regressions pass: strict 15-gate UX journey, real search/detail/page
  two with browser-document preservation, and 12/12 visible native covers. SDK app bytes match
  the final universal APK and all settings match the round-11 baseline.
- Process-death evidence applies to MainActivity discovery only. Reader, transfer and
  storage-process interruption, a real Cloudflare challenge and the current physical UI
  walkthrough remain open in [the completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.10 — local candidate

- Discover covers distinguish loading, ready, unavailable and retryable failure. Retrying
  one failed image preserves its card and requests that image once. Book-specific retry
  descriptions and a visible 48dp target pass native checks. Reduced-motion mode uses
  static loading text. Normal Chinese and narrow/short Russian 2× journeys pass; settings
  are restored exactly.
- Cover requests remain in the existing browser session and are limited to four active
  network/native jobs. Shared URLs are requested once; cached reflow avoids network;
  stale images cannot replace a rebound view; reset aborts previous browser controllers.
  An HTML response neither executes scripts nor opens authentication.
- Native Base64/bitmap decode runs on magazine-covers. Perfetto records 39 tagged decode
  slices there, while the baseline records 39 decodeBitmap slices on the main thread.
  This establishes thread placement; it does not prove a whole-app speed or frame-rate gain.
- A real Home Networking response has all 12 native covers visibly rendered (bitmap plus
  actual alpha checks, then screenshot inspection). The earlier placeholder capture was
  premature. An intermediate candidate's alpha defect was caught visually and corrected;
  counting decoded images alone is insufficient.
- The initial raw-path descriptor probe fails its known-open control because Android data
  directory aliases differ; those old zero counts are discarded. A normalized filename
  probe passes the control and records zero retained fallback descriptors across 12 current
  corrupt-PDF attempts, with reading page retained. No Reader change is claimed for this
  unconfirmed suspect. Strict 15-gate UX, file recovery,
  reader adaptive/recreation and real search/detail/page-two regressions pass.
- Build and 16 unit tests pass; lint stays 0 errors / 17 warnings, all five locales include
  cover states. Static scan grows from 66 to 70 files with unchanged triage signals.
- HONOR same-signature 1.5.9 → 1.5.10 upgrade passes. All eight records, eight PDF content
  hashes and app preferences are unchanged; installed bytes match the artifact. Metadata
  mode did not wake or launch an Activity. Current phone UI remains pending manual unlock.
  Test helper is removed, system states restored, exclusive lease released.
- SDK rows/PDF fixtures/preferences are preserved, owned new reports/helper removed and
  four pre-existing evidence folders retained. Actual process death, cross-column anchors,
  physical performance and handwriting-overlay behavior remain open.
- [Real native covers](ux-evidence/20261025-r11-discover.png) ·
  [individual retry](ux-evidence/20261025-r11-cover-retry.png) ·
  [profiling scope](ux-evidence/20261025-r11-profile.md) ·
  [machine record](ux-evidence/20261025-r11-verification.json) ·
  [completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.9 — local candidate

- Missing/unreadable PDFs offer a native scrollable recovery screen: select the document
  again, retry access, or open its original magazine page. No library import/settings entry
  or broad storage permission is added. Actual system-picker cancellation, invalid PDF
  rejection, parent recreation, persisted read access and reopening pass.
- Recovery preserves the book ID, personal title/collection and reading place. Shorter PDFs
  clamp to the last page. Read-only linked files still allow library-title changes. Exact
  read grants remain while referenced and are released after removal.
- Original-page recovery identifies both the book and selected PDF, including after Main
  Activity recreation. Owned HTTPS download success updates the original library item;
  HTTP failure preserves it. A newer URI selection rejects a stale recovery, with no orphan
  publication. Concurrent title/collection edits survive successful recovery.
- Normal Chinese, 320dp Russian 2× and short 800×365dp Russian 2× flows pass. Actions are
  checked for 48dp visible targets after scrolling. Very large confirmation text scrolls;
  the initial short-window capture does not show every action simultaneously.
- Strict 15-gate UX, retained-download storage recovery, reader adaptive/recreation and live
  search/detail/page-two regressions pass. Live search returns 12 cards with the PDF anchor
  title. No fresh live PDF transfer or real Cloudflare challenge is claimed.
- 16 unit tests pass; lint remains 0 errors / 17 warnings; all five locales include recovery
  text. Static scan goes from 64 to 66 files with unchanged triage signals (P0=0/P1=4/P2=15).
- HONOR same-signature 1.5.8 → 1.5.9 upgrade passes. All original fields of eight records,
  all eight PDF content hashes and application preferences are unchanged through schema
  4 → 5 migration; new recovery fields have their default values. Installed bytes match
  the HONOR artifact. The phone stayed locked; this proves upgrade/data preservation,
  not a current physical UI walkthrough. Its 13 system settings/window/locales are restored,
  test sidecar removed and exclusive lease released.
- SDK test rows/public PDF fixtures and new reports are removed; four pre-existing evidence
  folders remain. SDK preferences are unchanged. Current sources/artifacts/phone all use
  1.5.9. Reader fallback descriptor cleanup on repeated corrupt retries, actual process
  death, cross-column anchors and handwriting-overlay behavior remain follow-ups.
- [Recovery screenshot](ux-evidence/20261025-r10-recovery.png) ·
  [confirmation](ux-evidence/20261025-r10-confirmation.png) ·
  [machine record](ux-evidence/20261025-r10-verification.json) ·
  [completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.8 — local candidate

- Discovery restores open page/month/category/month-search/sort/filter-panel state, drafts,
  selection, inline error semantics, focus and actual keyboard state through Activity
  recreation. Same-window catalog offset remains 640px; unsubmitted search text is retained.
- A native page-two response restores independently of its browser document. The original
  share Intent is handled only for a fresh launch. Visible and background WAITING website
  documents survive recreation without forced authentication or native navigation.
- Normal Chinese and narrow/short Russian 2× journeys pass with real IME windows. Essential
  editor/action targets remain at least 48dp and inline errors are fully visible. Short
  forms remove redundant window inset/padding; large-text primary actions have labels.
- Strict 15-gate UX, text-keyboard Discover/filter accessibility, and current live search/
  detail/page-two journeys pass. Live search has 12 cards and the PDF retains its link title.
- Default handwriting mode exposes a floating toolbar that covers a matching category.
  Its failed screenshot/report are retained; text-keyboard checks temporarily disable
  handwriting and restore settings exactly. That mode remains unresolved.
- Build, 16 unit tests and five locales pass; lint is 0 errors / 17 warnings. APK signers
  match 1.5.7 and installed SDK bytes match the delivery artifact. Frame samples remain
  variable; the strict 35-frame workload reports p50 52.26ms/p95 134.15ms, with no speedup claim.
- HONOR same-signature 1.5.1 → 1.5.8 upgrade passes. All eight database records, eight
  PDF byte hashes and existing application preferences are unchanged; installed APK bytes
  match the HONOR artifact. No Activity was launched for inventory. The phone is still
  locked, so current physical UI/gesture screenshots remain pending. All thirteen system
  settings plus window/density/app-locale states are restored exactly. Activity recreation
  is covered; actual process-death, cross-column anchors and missing-PDF recovery remain.
  No new live PDF transfer or actual Cloudflare challenge is claimed.
- [Changes and screenshots](UX-OPTIMIZATION.md#round-9--keep-discovery-input-and-the-selected-page) ·
  [machine record](ux-evidence/20261025-r9-verification.json) · [completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.7 — local candidate

- Complete PDF/save failure now retains a distinct Awaiting save task. Real system folder
  selection, revoked effective URI permission, reauthorization and picker-parent recreation
  pass on the SDK device. Default save and legacy complete-file retry use retained bytes
  with zero additional source requests; published SHA-256 and three-page count match.
- Slow HTTPS pause/resume completes in the background with a correct Range offset and
  matching PDF bytes. Clearing history retains pending saves and local PDFs. Existing
  records and global destination preferences are preserved; owned fixtures are removed.
- Normal Chinese and narrow/short Russian 2× recovery journeys pass. Long dialog content
  scrolls and native actions remain reachable. The harness handles native uppercase labels.
- Current live Home Networking search returns 12 native cards, its detail retains the PDF
  link title, and page two works while list requests keep the browser document unchanged.
  Strict 15-gate selected-response/UI regression and form/download management checks pass.
- Release build, 16 unit tests and five locales pass; lint is 0 errors / 17 warnings.
  Emulator frame timings vary substantially (final strict journey p50 114.47ms / p95
  535.22ms for 29 frames); no performance improvement is claimed this round.
- Both delivery signers match 1.5.6. Installed SDK APK bytes match the universal artifact.
  HONOR is connected on 1.5.1 but locked: **no 1.5.7 physical installation/test**.
  No disk-full/other-provider/process-kill or actual Cloudflare challenge claim is made.
- [Changes and screenshots](UX-OPTIMIZATION.md#round-8--recover-saving-without-another-download) ·
  [machine record](ux-evidence/20261025-r8-verification.json) · [completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.6 — local candidate

- Reader remembers normalized PDF content position and zoom through Activity recreation,
  normal close/reopen, reading-mode changes and rotation within page/zoom bounds. An owned
  eight-page fixture at 2× retains its exact tested content coordinates. Early mode changes
  before PDF readiness keep loading feedback and still render.
- Normal Chinese, narrow Russian 2× and short landscape Russian 2× reader/IME journeys
  pass, including existing draft/error/mode restoration and real renderer retry.
- Actual installed TalkBack swipes/double-taps pass reader focus, book opening, page forward,
  page-editor cancel, mode selection and actual owned-PDF deletion. Framework focus is primed;
  audio, PDF text speech and TalkBack keyboard typing are not claimed.
- Strict 15-gate UX regression, release, 16 unit tests and five locale checks pass. Lint is
  0 errors / 17 warnings. Emulator frame timing is variable; no performance speedup is claimed.
- Settings are restored; owned PDFs/rows and the helper are removed. Final SDK inspection
  finds zero rows/orphan viewport preferences after reaping one fixture preference.
  APK signers match 1.5.5 and installed SDK bytes match the universal delivery artifact.
- HONOR remains absent from both ADB inventories: **no 1.5.6 physical installation/test**.
  No new live PDF transfer or actual Cloudflare-challenge verification was added this round.
- [Changes and screenshots](UX-OPTIMIZATION.md) · [machine record](ux-evidence/20261025-r7-verification.json) ·
  [completion audit](UX-COMPLETION-AUDIT.md).

## 1.5.5 — local candidate

- Native recycled library with worker queries and thumbnail decoding passed a 1,200-book
  owned stress journey. Six book views were initially bound; grouped list bound ten.
  Rapid queries and differently marked recycled covers remain correct; opening the last
  book and returning retain the reading page and library anchor. All fixtures were removed.
- In the separate 240-book emulator A/B, main open call was 129→6ms and visible wait
  273→147ms. Search regressed 219→340ms including debounce. Trace initial-open markers
  are missing; captured candidate native cover decodes are off main. These are scoped
  emulator measurements, not physical-device FPS or a uniform speedup claim.
- Normal Chinese, narrow 2× Russian and wide 1.3× English library/settings journeys pass.
  The strict 15 UX gates and current form/download rename/history checks pass.
- Real selected-response search returned 12 cards, one detail PDF link under its own title,
  and page two while search/paging retained the browser document. No automatic pagination,
  current live PDF-transfer claim or encountered real challenge is added.
- Release, 16 unit tests and five locales pass; lint reports 0 errors / 17 warnings.
  Signed artifacts retain previous certificates; the SDK installed APK matches the universal
  artifact. HONOR remains absent: **no 1.5.5 phone installation or verification**.
- [Changes and screenshots](UX-OPTIMIZATION.md) · [profile and limits](ux-evidence/20261025-r6-profile.md) ·
  [completion audit](UX-COMPLETION-AUDIT.md) · [machine record](ux-evidence/20261025-r6-verification.json).

## 1.5.4 — local candidate

- Reader journeys pass at 320 × 582dp Russian / 2× text, 800 × 365dp Russian / 2×,
  800 × 430dp English / 1.3× and 411 × 842dp Chinese / 1×. All five main controls retain
  visible 48dp targets. The narrow fixture's reading viewport grows from about 373 to 451dp.
- Real finger input opens the numeric IME. Input and native submit/cancel actions stay
  above it; invalid-range feedback is fully visible. The draft/error, open reading-mode
  picker, selected mode and page survive Activity recreation. Choosing the current mode
  closes the picker. These cases do not prove within-page zoom/scroll restoration.
- Current/total page descriptions, button role and a native accessibility forward action
  pass. A real finger swipe at the PDF end retains the last-page state. This round does
  not add actual TalkBack gestures, listened-to audio or PDF text speech coverage.
- An injected closed renderer displays the actual retry action; restoring the original
  renderer and activating Retry renders the same selected page. This is fault-injection
  evidence, not a claim about every malformed or password-protected file.
- Tests use one owned eight-page PDF per case and remove their rows/files. Font, locale,
  window size and the temporary handwriting setting are restored. An ADB observation/start
  interruption was recovered against the same live emulator without restarting ADB.
- Release assembly, 16 JVM tests and all five locale checks pass. Lint: 0 errors,
  17 warnings. Delivery variants retain their previous signers; the installed SDK APK
  hash matches the universal artifact. HONOR is absent: **no 1.5.4 phone installation**.
- [Changes and screenshots](UX-OPTIMIZATION.md) · [completion audit](UX-COMPLETION-AUDIT.md) ·
  [machine record](ux-evidence/20261025-r5-verification.json).

## 1.5.3 — local candidate

- Adaptive Discover passed on 320 × 582dp Russian at 2× text, 800 × 430dp English at
  1.3× and 411 × 842dp Chinese at 1×. Search, combined category/month filters, reset and
  explicit pagination work; a matching result retains a visible 48dp target above the IME.
- Native UI hides the backend WebView from the ordinary accessibility tree and restores it
  for the visible browser. Real installed TalkBack passed eight right-swipe focus changes,
  double-tap navigation and native-switch activation. Audio/PDF text speech are not covered.
- A real native-button download produced a validated 68-page, 2,852,453-byte PDF with the
  selected link title, while notifications were denied. VK waiting stayed a normal wait;
  the owned transfer and file were removed. Live search returned 12 cards and paging kept
  the browser document in place.
- Fixed a cached-detail refresh that left the visible loading label behind. The strict
  15-gate UX journey, 16 JVM tests and five locale-resource checks pass. Lint: 0 errors,
  17 warnings. Emulator timing is not presented as phone performance evidence.
- Screen-keyboard cases temporarily disable stylus handwriting and restore its original
  value. They use real finger tool type and screen-coordinate IME occlusion checks; failed
  or covered captures are not presented as completed UI. Font, locale and five recorded
  accessibility settings were restored.
- The SDK installed APK hash matches the delivered universal artifact. The HONOR artifact
  preserves its existing signing certificate, but the phone remains offline: **no 1.5.3
  phone installation or verification**. Reader adaptation, large-library performance,
  remaining recovery/background cases and the HONOR keyboard toolbar remain open.
- [Changes and screenshots](UX-OPTIMIZATION.md) · [completion audit](UX-COMPLETION-AUDIT.md) ·
  [machine record](ux-evidence/20261025-r4-verification.json).

## 1.5.2 — local candidate

- Real-site SDK session: 12 Home Networking search cards, one detail PDF link with its own
  anchor title, and page two. Search/paging fetched selected responses while retaining the
  browser document. The detail used a real document for the site's download handlers.
- Native URL and book editors retain invalid/failed input. A failed rename was retried
  successfully against an owned MediaStore PDF; file display name changed while the PDF
  SHA-256 and reading page stayed identical. No real user PDFs were used in this round.
- Download status text and recovery passed at 320dp/2× Russian, 800dp/1.3× English and
  411dp/1× Chinese. Progress kept row identity; clearing history kept PDFs and unfinished
  tasks. Owned records, PDF and temporary databases were removed; emulator settings restored.
- The response, cancellation, cached recovery, progress-row and reader regression returned
  all boolean gates true; owned fixtures were removed and the helper was uninstalled.
- SDK keyboard dismissal checked both IME insets and the real input-method window, with a
  stable hidden interval. This does not resolve the previously observed HONOR toolbar state.
- Release, 16 JVM tests and five locale resources pass. Lint reports zero errors and 16
  warnings; it is not a clean-lint claim. The phone artifact retains its existing certificate.
- HONOR is absent from both ADB inventories and mDNS. 1.5.2 has **not** been installed or
  verified on that phone. Real-device online transfer, actual Cloudflare and TalkBack remain
  unverified.
- [Changes and scope](UX-OPTIMIZATION.md) · [machine record](ux-evidence/20261025-r3-verification.json).

## 1.5.1 — local candidate

- Physical HONOR: local library search, actual PDF-reader return and Activity recreation
  retained the query, scroll and owned reading progress. Seven native switches applied
  without rebuilding or moving Settings. Eight original records were unchanged.
- Narrow/large-text Russian, wide English and normal Chinese UI journeys passed on the SDK
  emulator. Navigation labels adapt to available space; all destinations retain accessible
  names and 48dp targets. Emulator configuration was restored.
- Existing catalog/download-progress/reader regression, 14 JVM tests, lint and five locale
  resources pass. The signed phone package was installed and its hash matched the artifact.
- The visual end of the phone keyboard-dismiss transition remains under investigation:
  IME insets became hidden, but one capture still showed its toolbar. A later manual check
  was interrupted by the phone disconnecting. This round did not retest online PDF transfer.
- [Changes and scope](UX-OPTIMIZATION.md) · [machine record](ux-evidence/20261025-r2-verification.json).

## 1.5.0 — local candidate

- Same-session list response transport, native paging and cancellation pass on an emulator
  and physical HONOR. Only the selected route is requested; returned scripts are not run.
- Real-site emulator verification returned 12 search cards, a real detail with its selected
  PDF link title, and the next result page. Details still use a real WebView document.
- Phone UI/reader fixtures passed and all eight existing records were preserved. The real
  phone browser reported `net::ERR_INTERNET_DISCONNECTED`, so its online workflow remains
  unverified. This round did not perform a fresh live PDF transfer or actual Cloudflare test.
- 14 JVM tests, lint, all five locale resources and signed builds pass. The installed phone
  APK retains its original signing certificate for a data-preserving upgrade; the normal
  universal artifact retains the repository's community certificate.
- [UX evidence](UX-OPTIMIZATION.md) · [request architecture](CATALOG-TRANSPORT.md) ·
  [machine record](ux-evidence/20261025-response-verification.json).

## 1.4.2

- Privacy cleanup: the About screen, READMEs and security policy use only the GitHub account
  `@kongdayan`; no personal name or email remains. String counts are 298 English and 293 per
  locale after removing the email label. Unit tests, lint, translation validation and the
  signed release build pass in CI.

## 1.4.1

- Fixes the update checker JSON parsing bug found in 1.4.0; `/releases/latest` was confirmed to
  return `v1.4.0` and `VersionsTest` covers the comparison.
- `:app:testDebugUnitTest` (14 tests), `:app:lintDebug` (0 issues), the translation check and
  the signed release build pass in GitHub Actions.

## 1.4.0

Checked locally with JDK 17, Android SDK 36 and Build Tools 35.0.0:

- `:app:testDebugUnitTest` — URL routing, pagination, filename safety, series grouping,
  challenge detection and real download URL parsing.
- `:app:lintDebug` — zero errors and zero warnings with the project lint configuration.
- `:app:assembleRelease` — four signed APKs (universal, `arm64-v8a`, `armeabi-v7a`,
  `x86_64`); `apksigner verify` confirms the community certificate.
- `python3 scripts/check-translations.py` — 298 English strings and 293 translated strings per
  locale, with matching keys and placeholders for English, Simplified Chinese, Japanese,
  Korean and Russian.
- `aapt2 dump badging` — package `com.magazinelibrary.app`, version 1.4.0 (10400), minSdk 29,
  targetSdk 35, launcher and locale metadata present.

Additionally verified on an **Android 15 (API 35) arm64 emulator** with the signed universal
APK:

- Cold start shows the adaptive launcher icon, then Discover loads a real site response:
  searching "Home Networking" returned 12 cards with covers and issue dates.
- Opening a card shows the detail page with cover, categories, publication date, the PDF entry
  and related magazines.
- Settings renders every group; About shows the author card, version 1.4.0 (10400), commit and
  build time, GitHub, email, source, releases, issues, MIT and WristBeam links.
- The in-app language picker switched English → Русский → English at runtime; the whole UI,
  including the bottom navigation, followed immediately. The Russian tab labels were checked
  for overflow and the navigation was made single-line as a result.

Not verified in this release:

- **A full download and reader pass on 1.4.** The emulator session ended before a 68-page PDF
  could be downloaded; the same downloader, storage and reader code paths were verified on
  hardware in 1.3.0 and are unchanged apart from localized error strings.
- **Automatic CAPTCHA handling.** This is intentional; verification is completed manually in
  the WebView.
- **Every OEM and Android version.** The reference device is an HONOR BVL-AN20 on Android 15;
  the emulator is a Google APIs image.

## 1.3.0 and earlier

The 1.3.0 release was verified on a physical HONOR BVL-AN20, including native search, combined
category/month filters, pagination, detail pages, browser fallback, a real 68-page PDF download
over the VK redirect, PDF validation, library integrity and reading progress. Earlier releases
covered downloads, history clearing, grid/list layouts and the continuous reader.

The historical logs and screenshots are kept in [`docs/verification/`](verification/) (written
in Chinese) and the raw JSON reports were part of the local verification workspace.

| Release | Focus | Log |
| --- | --- | --- |
| 1.3.0 | Native Discover page, live PDF download | [1.3.md](verification/1.3.md) |
| 1.2.1 | Clearing download history safely | [1.2.1.md](verification/1.2.1.md) |
| 1.2.0 | Library layouts, downloads and reader | [1.2.md](verification/1.2.md) |
| 1.1.0 | Native download pipeline | [1.1.md](verification/1.1.md) |
| 1.0.0 | Initial client | [1.0.md](verification/1.0.md) |

## Reproduce a release check

```sh
python3 scripts/check-translations.py
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
build-tools/35.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-universal-release.apk
build-tools/35.0.0/aapt2 dump badging \
  app/build/outputs/apk/release/app-universal-release.apk
```

## Scope and risks

- The extractor follows the site markup; a redesign can break Discover until `catalog.js` is
  updated. The Website button remains available.
- Verification sessions may expire or change with IP and site rules.
- PDFs that are encrypted or damaged are reported as errors, never published.
- Series grouping is heuristic and can be corrected in the library.
- Download links are short-lived; retry from the magazine page when a link expires.
