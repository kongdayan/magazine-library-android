# UX optimization — 2026-10-25

Goal: a coherent personal magazine reader, with a predictable journey from discovery to
download and offline reading. Preserve the existing Java/Android Views architecture, four
destinations, localized resources, browser verification, saved PDFs and reading progress.

## Round 17 — recover the save without creating duplicate PDFs

| Priority | Observed friction | Change and evidence |
| --- | --- | --- |
| P1 | Process death during a SAF copy leaves a partial PDF, and retry creates another file | Reserve the new output privately before copying; rewrite that reservation on retry and clear it after library commit |
| P2 | A complete local PDF is labelled Paused after restart | Recover as Awaiting save and expose the existing save/folder actions |
| P1 | An inaccessible old output could block rescuing the PDF elsewhere | Defer its ownership record when the old grant is gone; save the complete bytes into the new destination and reclaim after reauthorization |

The baseline leaves a 323,584-byte partial beside the successful 1,787,111-byte PDF.
The final frozen artifact passes five ordinary process kills across four scenarios,
including a second kill, destination change, actual grant revocation and removal. It keeps
one output on retry and matches the source hash. These saves run in the ordinary app while
the independent storage provider remains alive; the PDF was preloaded to isolate saving.

Three storage layouts, real folder-picker recovery and background range resume, file/form
management, 17 strict integration gates and 16 JVM tests pass. Lint remains 0 errors /
18 warnings. App data, grants and captured system settings are restored; all owned fixtures
are removed. Ordinary network-process recovery and current physical UI remain separate work.
See [the scoped record](ux-evidence/20261026-r17-verification.json).

![A recovered complete PDF is awaiting save, using an owned test file](ux-evidence/20261026-r17-awaiting-save.png)

## Round 16 — resume reading and jump editing after process death

| Priority | Observed friction | Change and evidence |
| --- | --- | --- |
| P2 | A recovered jump draft loses the selected range, focus and visible numeric keyboard | Save full editor state, clamp the restored range and request the IME after window focus; preserve an intentionally hidden keyboard |
| P2 | A visible page-range error is absent from the input's accessibility node | Expose content-invalid/error semantics and clear them when input changes |

The baseline already retained reading position; this round verifies it with ordinary app
processes instead of substituting Activity recreation. Five real kills cover single and
continuous reading, a layout change while dead, visible/hidden-IME editor states and the
mode picker. Every old PID disappears and the same task resumes in a new PID. Single-page
pixels are identical; a corrected draft submits successfully without stale error state.

Normal and two 2x-text reader profiles, close/reopen, mode/rotation and 17 host-asserted
integration checks pass on the frozen 1.5.16 APK. Unit tests remain 16/16, lint 0 errors /
18 warnings. Original books/preferences/system settings and peer device use are preserved;
the owned fixtures and sidecar are removed. The disconnected phone, loading/replacement
and transfer/storage interruptions remain in the open audit.
See [the scoped record](ux-evidence/20261026-r16-verification.json).

![Recovered jump input and numeric keyboard, using an owned test PDF](ux-evidence/20261026-r16-reader-jump.png)

## Round 15 — visible filter choices and platform Back

| Priority | Observed friction | Change and evidence |
| --- | --- | --- |
| P1 | Short landscape with a docked keyboard gives the results list zero height | Move Close beside the input and remove the whole footer wrapper; restore normal layout when the IME hides |
| P1 | Platform dialog Back callback registration is ignored | Manifest opt-in and MainActivity bridge; stable dialog callback ownership; actual System Back checks pass |
| P2 | Floating handwriting toolbar and candidates obscure short labels | Conditional side/candidate spacing, including stale-frame detection using the dialog's actual position; handwriting stays available |

The baseline's composed screen matches 27/483 expected Art pixels (5.6%). The final frozen
1.5.15 passes nine aligned screen/native label comparisons at 100%, with actual category
label taps in three layouts. Six focused/full-editor journeys and compact Close pass.
Finger focus plus IME commit is covered; soft-key tapping and recognition of pen strokes
remain distinct unverified work. No persistent handwriting preference is changed.

The intermediate 1.5.14 is retained as rejected evidence. Final 1.5.15 also passes 17 strict
UX gates, real selected-response search/detail/page two, 12 covers and 16 unit tests. Lint
has 0 errors and 18 warnings, including the guarded old-API Back fallback. During testing,
the owned AVD exited; it was started without wiping data. Peer device use and shared ADB
were preserved, and all original records/PDFs/preferences and system settings are retained.
See [the scoped record](ux-evidence/20261026-r15-verification.json).

![Short landscape, 2x text, keyboard open](ux-evidence/20261026-r15-short-keyboard.png)

## Round 14 — date entry and keyboard-first Back

| Priority | Observed friction | Change and evidence |
| --- | --- | --- |
| P2 | A plain-text month field invited the default handwriting toolbar over its left edge | Advertise date input; digits/slash, invalid month selection/error and recreation pass with default preferences |
| P1 | Back sometimes dismissed the category dialog and query while floating handwriting was visible | A reproduced date-only candidate failure identifies the dialog as closed; the final callback hides the IME first and retains query/focus |
| P2 open | Floating handwriting still overlaps the category text field | Keep the screenshot and audit open; the Back fix does not claim to fix this separate visual state |

Two unchanged-default runs and narrow/short Russian 2x editor journeys pass. The hidden-IME
Back path also closes normally and stays closed after recreation. The scope is Java/Views
catalog forms; navigation, copy, the selected-response transport and user input-method
preferences are preserved. No full catalog enumeration was added.

The final SDK artifact repeats strict 15-gate UX, real search/detail/page-two and 12/12 native
covers. Unit tests are 16/16, lint 0 errors/17 warnings, and the static scan remains four P1
and fifteen P2 heuristic signals; these are not nineteen confirmed Android defects. Signed
APKs retain prior certificates. The phone remains disconnected. See the
[scoped evidence](ux-evidence/20261026-r14-verification.json).

![Current native search](ux-evidence/20261026-r14-native-search.png)

## Round 13 — restore covers after the browser session is ready

| Priority | Observed friction | Change and evidence |
| --- | --- | --- |
| P1 | Browser navigation treated cancelled cover work as failure; unchanged saved cards retained Retry indefinitely | Separate queued document waiting from real image failure; 1.5.11 has 0/8 restored covers, 1.5.12 loads 8/8 without replacing cards or moving the 400px position |
| P2 | Old browser callbacks could cancel whichever batch currently existed | Cancel only the previous generation; interrupted fetches resume once while genuine failure remains a user retry |
| P2 open | Default handwriting toolbar overlaps the month editor's left edge | Retain failure evidence; text-keyboard restoration passes, handwriting interaction still needs work |

The same waiting/recovery checks pass in normal Chinese, narrow Russian 2x and short
Russian with reduced motion. Three real ordinary-app process kills retain drafts and
magazine identity and automatically restore visible covers, including window/font changes.
The physical phone is currently disconnected, so the new artifact has SDK evidence only.
See [the scoped machine record](ux-evidence/20261025-r13-verification.json).

## Round 12 — retain the magazine across layout changes

The 1.5.10 baseline reproduced a lost issue: changing from two to four columns retained
6017px but placed the selected card's reference point 3255.5px above the viewport. Version
1.5.11 saves the card identity and relative reading point instead. The same owned 48-card
response now retains that point within 0.5px through two/four-column round trips, 320dp at
2x text, font-only changes and round trips, and detail/back navigation. This is controlled layout
evidence, separate from real website and process-death verification.

The four destinations and selected-request transport remain in place: one user-selected
response is rendered natively; no automatic traversal of catalog pages was added.
Round-specific evidence is under `verification/ux-20261025/round12`.

## Evidence and priorities

| Priority | Flow | Current evidence | Impact | Direction |
| --- | --- | --- | --- | --- |
| P1 | Discover → detail → results | `NativeCatalog.render()` always scrolls to zero; `back()` reloads the list | Users lose the issue they were browsing | Restore cached response and per-route scroll position, revalidate without discarding context |
| P1 | Slow loading and recovery | `request()` removes content; `error()` removes it again; repeated DOM callbacks rebuild cards | Flicker, lost orientation, unclear recovery | Preserve the previous page during loading, reject stale responses, deduplicate render work and keep retry available |
| P1 | Downloads and other tabs | Every service broadcast calls `renderList()` outside Discover | Rebuilds the full page while scrolling or changing settings | Update existing download rows; rebuild only for structural changes |
| P2 | Page/month input | Positive dialog buttons dismiss even on invalid values | Error recovery requires reopening and retyping | Keep the dialog open, label inputs and validate inline |
| P2 | Visual hierarchy | Most navigation, secondary links and primary actions use the same filled surface | Important actions compete with incidental controls | Consistent tonal, text and primary actions; distinct selected navigation |
| P2 | Accessibility | 40–44dp fixed controls and muted small text; some detail covers lack labels | Difficult targets and weak contrast | 48dp action targets, semantic state and stronger secondary text |
| P2 | Reader | Page navigation clamps silently; toolbar action labels are visually equal | Weak orientation at page boundaries | Clear reading mode, page position and boundary states, uninterrupted gestures |

Static scan: 37 files; four P1 and eleven P2 signals. The Swift image warnings in JavaScript
and notification-import warnings are false positives; the concrete findings above were
confirmed in Android source. Runtime evidence and screenshots determine whether each issue
has actually been fixed.

## Device coordination

Magazine owns ADB 5037 / `emulator-5554` (`andi-test`). Piaoxue owns `emulator-5556`
on the shared ADB 5037 server. Physical HONOR requires a separate exclusive handoff. Shared assignment:
`/private/tmp/magazine-piaoxue-device-coordination.json`.
Every device command specifies its serial. No global ADB restart or other-app device changes.
Physical phone use requires handoff and the existing phone lock protocol.

## Verification scope

- A/B screenshots and journeys on the same emulator using owned magazine/PDF fixtures.
- Discover, paging, back, filter/input recovery, empty/error/loading states.
- Library, compact downloads, settings, single-page/continuous reader and saved progress.
- Normal and large text; short and wide windows; representative long translations.
- Frame and view-lifetime evidence during progress broadcasts and repeated page responses.
- Signed release build, matching instrumentation certificate, unit tests, lint and translation validation.

Record round-specific measurements under `verification/ux-20261025/` and curate screenshots
under `docs/ux-evidence/`. A round passing is progress, not proof that the full goal is complete.

## Round 1 results

On HONOR BVL-AN20, returning to results preserved the exact 1225px position, repeated DOM
responses retained card identity, and twenty download progress events rebuilt zero rows.
Settings retained its view; invalid page input remained open with an inline error. Reader
boundary actions and continuous-page navigation passed. Eight original database rows were
identical before and after; owned books, tasks and files were removed.

The earlier controlled progress A/B used the phone's original 1.3.0 install and the 1.5.0
candidate: median frame duration 21.90 → 6.72ms and p95 70.90 → 19.29ms. These are short,
visible-running-row progress workloads, with screenshots excluded, not an app-wide FPS claim.
Emulator timing was unstable and is not used as physical-device performance evidence.

The follow-up response transport passed on both the emulator and phone: one selected page
request, no automatic next-page traversal, no response script execution, cancelled/stale
response rejection, cached-result recovery, retry and Website opening the selected route.
A real emulator session returned twelve Home Networking cards, a detail PDF entry with its
own link title and page two while list requests kept the WebView document in place.

The physical phone's real WebView showed `net::ERR_INTERNET_DISCONNECTED`; it did not reach
an actual verification page. Its successful UI journeys used owned fixtures and must not be
presented as a successful real-site or PDF-transfer test. Phone helpers and owned captures
were removed after copying evidence locally. The same-signature upgrade retained user data.

Still open: large/short/wide configurations, library and settings flow refinement, real
TalkBack gestures, complete transfer states and fresh real-device online verification.
See [response transport](CATALOG-TRANSPORT.md) and the
[round record](ux-evidence/20261025-response-verification.json).

## Round 2 findings and flow changes

| Priority | Flow | Observed source evidence | Change under verification |
| --- | --- | --- | --- |
| P1 | Find an offline issue | `libraryQuery` filtered records but no production control set it | Persistent local search above the scrollable results, including a clear action and result count |
| P1 | Search recovery | An empty filtered list always showed “Your library is empty” | Distinct no-results recovery and a discovery action for a truly empty library |
| P2 | Change a boolean setting | Every boolean row opened a two-option dialog and rebuilt the page | Native, labelled Switch controls that apply in one tap without rebuilding or moving the page |
| P2 | Return to reading context | Library query was not saved; initial resume rebuilt the restored scroll view | Save query/scroll state, retain the search field while filtering and restore context across reader return and activity recreation |
| P2 | Large text / narrow library | Grid always had at least two columns using display pixel width | Derive columns from current window width and font scale, allowing one wider card |

Before: open Settings → tap a boolean row → choose On/Off → whole page rebuilt.
After: open Settings → toggle the native control; its checked state and preference update in place.

Before: scroll the local library manually; no-results and empty-library states were indistinguishable.
After: search downloaded titles or magazine groups → open an issue → return to the same query and
position. Clear an unsuccessful search, or go to Discover when no PDFs have been downloaded.

## Round 2 verification — local 1.5.1

- HONOR BVL-AN20, 366 × 760dp, original system font scale 1.15: local search typing retained
  its field, focus and cursor; opening an owned PDF, changing its page and returning retained
  query, scroll and progress. Actual Activity recreation retained query and scroll.
- All seven native switches applied with one tap and retained their view, parent scroll view
  and scroll position. Checked/focus/target semantics and complete switch text were checked.
  List layout hid the irrelevant grid-column setting.
- No-results and true-empty-library states had distinct, single recovery actions. Owned PDF
  fixtures and their records were removed; all eight pre-existing records retained every field.
- SDK cases: 320 × 582dp Russian at 2× text, 800 × 430dp English at 1.3×, and 411 × 842dp
  Chinese at 1×. All four destinations were selected and their visible labels checked for
  truncation; every destination retained a name and a target of at least 48dp. Large text uses
  one wider book column where needed. Emulator display size, font and locale were restored.
- The final large-text layout gives the active label remaining width after reserving 48dp
  for each inactive destination. It follows the selected-label pattern exposed by
  [Android NavigationBarView](https://developer.android.com/reference/com/google/android/material/navigation/NavigationBarView),
  while retaining the existing Java Views implementation.
- The previous response-capture, paging, cached recovery, row-identity and reader journey
  passed again. Fourteen unit tests, lint and all five locales passed. The phone package
  retained its signing certificate and its installed APK hash matched the local artifact.

Keyboard scope: the phone showed the soft keyboard and reported IME insets hidden after the
Search action. One library screenshot still contained its keyboard toolbar; this is not yet
proof of a visually settled dismissal. The extra manual probe could not finish: USB changed
to the same phone's wireless ADB identity, then both servers lost the phone. No ADB server or
phone network setting was restarted. The final Settings screenshot is stable; the obstructed
grid screenshot is not presented as finished UI evidence. Recheck this state when the device
is reachable, including any probe XML left by the failed dump.

Other open work: real-device online downloads, actual TalkBack speech/gesture flow, large
library performance, remaining input-dialog recovery and adaptive Discover/download states.
The overall goal remains active. See the [machine record](ux-evidence/20261025-r2-verification.json).

![HONOR settings](ux-evidence/20261025-r2-settings.png)
![HONOR no-results recovery with an owned search query](ux-evidence/20261025-r2-no-results.png)


## Round 3 — input recovery and download hierarchy

| Priority | Flow | Evidence | Implemented change |
| --- | --- | --- | --- |
| P1 | Open a URL from Settings | Invalid input dismissed the dialog; an external URL could load behind the native catalog | Keep invalid input and a visible error; route magazine lists into native presentation and other HTTPS URLs into the visible browser |
| P1 | Rename/regroup a saved issue | Blank input could become the fallback name “Magazine”; failed I/O dismissed the editor | Validate explicit edits, preserve the editor through failure, prevent duplicate saves, and retry against the current stored URI |
| P2 | Read validation feedback | The platform EditText error popup covered Save in a real screenshot | Put a persistent, wrapping error below the field, clear it on editing, and expose a polite accessibility live region |
| P2 | Download states at large text | Fixed-width status and a single toolbar row could truncate long translations | Move status below the title on narrow/large-text screens and place the directory on its own line |
| P2 | Unfinished download filter | An empty filtered result looked like there was no history | Name the filter states and provide a direct Show all recovery action |
| P2 | Save feedback after navigation | Success toasts queued and later covered the bottom bar, especially at 2× text | Show the changed library metadata immediately and announce success for accessibility without a queued overlay |

Before: enter an invalid URL or name → editor closes / fallback name is saved → reopen and retype.
After: correct the highlighted text in the same editor → save once → either see the update or
retain the text and retry after an I/O failure. Renaming changes the actual PDF display name;
PDF contents and reading position remain intact.

The catalog continues to request only the route selected by the user. No full-catalog crawl,
automatic next-page traversal or external session-ID copy was added. Search and filtering go
to the site's server; Java renders the returned current-page data. See
[the transport design](CATALOG-TRANSPORT.md).


## Round 3 verification — local 1.5.2

Normal Chinese, narrow Russian at 2× text and wide English at 1.3× passed the owned form
and download journeys. They exercised invalid URL/name recovery, a real MediaStore rename
failure and successful retry, grouping, unchanged PDF SHA-256/page, all six task states,
20 progress broadcasts without row replacement, history clearing without book deletion and
filtered-empty recovery. The emulator began with no user books; preservation checks apply
to owned test data, not a new verification of the phone's eight original books.

The first two wide runs failed before exercising forms: launch-time configuration relaunch
left the helper holding a destroyed Activity/WebView. Logs and screenshots were retained.
The helper now follows the resumed Activity and waits for a stable focused window; the wide
journey then passed. This is a harness correction, not a suppressed product assertion.

The real site returned 12 search cards, one selected detail PDF link and a second listing
page. Search/pagination retained the same underlying WebView document. No PDF transfer or
actual verification challenge was exercised this round. Initial search screenshots contain
cover placeholders while cover requests load; they are not evidence of completed images.

Both 1.5.1 baseline and 1.5.2 passed the stricter SDK keyboard check: actual software-keyboard
window and IME insets both became hidden and stayed hidden for at least 400ms. No persistent
SDK keyboard defect was reproduced. The phone toolbar observation remains unverified because
the HONOR is still absent on ADB 5037/5042 and mDNS; no ADB restart was attempted.

The final static scan examined 49 source files: P0=0, P1=4, P2=10. The four image-label signals
are the same JavaScript-data/WeakReference false positives reviewed previously; native covers
are labelled at creation. Notification signals still require contextual review. A polite live
region was added for form errors, but actual TalkBack speech and gesture navigation have not
been tested. Lint reports 0 errors and 16 warnings (including existing unused resources,
plural candidates and custom-touch accessibility); these are recorded, not treated as absent.

Release assembly, 16 unit tests, all five locale resources and whitespace checks pass.
Physical installation, online phone transfer, the HONOR keyboard-toolbar state, large-library
performance, real TalkBack and remaining adaptive Discover flows are open. The overall goal
remains active. See the [machine record](ux-evidence/20261025-r3-verification.json).

![SDK downloads with owned task states](ux-evidence/20261025-r3-downloads.png)
![Retryable rename error, using an owned PDF](ux-evidence/20261025-r3-rename-retry.png)
![Narrow window, Russian at two-times text](ux-evidence/20261025-r3-large-ru.png)

The prior response/paging/cached-recovery/row-identity/reader journey also returned all 14
boolean gates true, including no automatic page traversal and rejection of a superseded
response. Its command used `phase` instead of `uxPhase`; the JSON is therefore labelled
“baseline”. The booleans were checked separately and are current 1.5.2 results, not new A/B
performance evidence. The test helper and copied owned captures were removed. A final real
Discover screenshot shows loaded covers. The optional CLI layout server failed after an ADB
transport reconnect; a device screen capture succeeded and was inspected. No ADB restart was
used.

![Real website in native Discover, SDK device](ux-evidence/20261025-r3-discover.png)


## Round 4 — adaptive Discover and backend accessibility

| Priority | Evidence | User impact | Change |
| --- | --- | --- | --- |
| P1 | 320dp / 2× Russian baseline screenshot truncates all three filter labels and page text | Users cannot read the selected operation | Compact search/filter icons, a wrapping filter panel with active count, and named paging arrows with a numeric page action |
| P1 | The visible native screen's inspection tree includes the covered WebView | Read-screen focus can enter unrelated website controls | Hide the browser pane and WebView descendants from accessibility/focus while native UI is active; restore them for the visible website/verification browser |
| P1 | A fixed 360dp custom filter list and the IME compete for short-window space | Selection and Close can be covered | Use AlertDialog's native list, a labelled search header, keyboard Done and short-window sizing; retain at least 48dp of the matching result |
| P2 | Two fixed card columns at 2× text | Very narrow titles and issue metadata | Choose one to four columns from the window and font scale, preserving normal phone density |
| P2 | Filter recovery is unclear when text matches nothing | Users cannot distinguish an empty search from unavailable options | Explicit no-matches feedback; exclude unrelated pinned options while filtering; reset category/month/sort without clearing the magazine query |

Normal screens keep direct category/month/sort controls. Narrow, large-text and short-window
screens use one filter entry; its panel displays the complete values. This adds one deliberate
tap to reveal choices where the previous direct labels were unreadable. Sorting still applies
to the displayed page; no automatic page enumeration or local catalog crawl was introduced.

The list editor is in the native dialog heading. Android's
[AlertController source](https://android.googlesource.com/platform/frameworks/base/+/master/core/java/com/android/internal/app/AlertController.java)
checks its custom content for text editors when setting the IME-exclusion flag, so this
heading editor explicitly clears that flag after showing. The stronger journey initially
caught the missing keyboard and now requires an actual input-method window. Short-window
layout collapses the redundant visible heading while retaining the accessibility pane title,
reduces padding and restores the ordinary dialog layout when space returns.

Backend visibility uses the platform
[importantForAccessibility contract](https://developer.android.com/reference/android/view/View#attr_android:importantForAccessibility).
The tree inspector excludes unimportant nodes, matching ordinary screen-reader traversal;
its initial all-views inspection was not treated as a faithful TalkBack traversal. The root
container remains usable for keyboard dismissal without becoming a redundant focus stop.
API 29 uses a combined accessible name where the newer state-description API is unavailable.

The completion audit remains open in [UX-COMPLETION-AUDIT.md](UX-COMPLETION-AUDIT.md). Reader
large-text/short-window controls, reader page announcements, large-library binding cost,
remaining input/permission recovery and current physical-device verification still need
focused evidence. Actual TalkBack gestures are being checked separately from tree inspection;
no speech-audio or PDF-text-reading claim follows from the tree checks.


Real installed TalkBack now passes eight actual right-swipe focus changes, double-tap into
Settings, two native-switch toggles restoring the original value and double-tap back to
Discover. Its green focus frames were captured. UiAutomation's direct injected events did
not exercise TalkBack traversal; the successful harness uses the emulator's supported
console touch events, with coordinates verified against kernel input observations. No root
or security-policy change was used. All five recorded accessibility settings were restored
exactly, including an originally empty shortcut value. Speech audio and PDF text speech
were not recorded or listened to and remain outside this result.

A real transfer retry exposed a separate cached-detail bug: the loaded document and native
snapshot were ready, but deduplicated detail rendering did not clear the visible loading
label. This was fixed for identical detail responses and a dedicated observable-status gate
was added to the broader UX journey. The first transfer attempt also encountered the first
notification permission dialog. The emulator now explicitly denies notifications for the
transfer check; the app asks once and does not turn that wait into an authentication error.


## Round 4 verification — local 1.5.3

All three adaptive cases passed with ordinary Gboard: 320 × 582dp Russian / 2× text,
800 × 430dp English / 1.3×, and 411 × 842dp Chinese / 1×. The matching option's visible
height was 48dp and its screen-coordinate bottom stayed above the input-method window.
The keyboard could be dismissed with Done, filters retained the magazine query, reset
removed filter settings and paging followed only explicit user actions.

Final screenshot inspection caught a Gboard handwriting/onboarding overlay that window-size
checks alone had missed. These keyboard cases explicitly use finger input and temporarily
disable stylus handwriting; the original secure setting is restored. Handwriting is not
claimed as tested. Popup coordinates now use actual screen locations. Main-thread harness
assertions return structured failures so fixture cleanup can run, and each run deletes its
previous report/captures before starting; stale successful files cannot hide a process crash.

The strict UX journey passes all fifteen gates, including the new cached-detail loading-label
check, response cancellation/no automatic pagination, cached recovery, unchanged download
rows across twenty progress updates and normal-layout reader boundary/continuous-page
behavior. Emulator frame samples remain in raw evidence; they do not support an app-wide
smoothness or phone FPS claim.

A real source-site/native-button transfer validated a 68-page PDF of 2,852,453 bytes with its
selected link title. Notifications were denied; ordinary VK waiting was observed and was not
classified as authentication. Its owned record/file was removed. Current live search returns
twelve Home Networking cards, its real detail PDF link and page two with the same list browser
document. Sixteen unit tests, all five locales and release assembly pass. Lint records zero
errors and seventeen warnings; the additional count-label plural candidate is not suppressed.

The installed SDK APK hash matches the universal delivery file. The phone-compatible package
retains the original local signing identity. HONOR remains absent from ADB/mDNS, so this is
not a current phone install or test. The remaining audit stays open; next work is reader
large-text/short-window behavior, local-library performance and remaining interruption,
storage/permission and background-tab transfer cases.

![Two-times text, narrow Discover, owned fixtures](ux-evidence/20261025-r4-discover-large.png)
![Short-window filter with an ordinary screen keyboard](ux-evidence/20261025-r4-keyboard-wide.png)
![Actual TalkBack focus on real site results](ux-evidence/20261025-r4-talkback.png)

[Round 4 machine record](ux-evidence/20261025-r4-verification.json)

## Round 5 — reading space, page recovery and continuity

This is a personal magazine reader built with Java/Android Views. The reader should keep the
PDF prominent, show the current issue/page, and let the user change pages or reading mode
without losing their place. Existing navigation, local files and the browser session remain
part of the same journey.

| Priority | Evidence | User impact | Change |
| --- | --- | --- | --- |
| P1 | 320dp / 2× Russian baseline: the mode button consumes the issue title and the page action wraps over four lines | Orientation disappears and controls consume reading space | Named 48dp back/mode/page arrows, a two-line ellipsized issue title, and a numeric page action; short windows use a one-line title |
| P1 | Real IME at 800 × 365dp / 2× leaves only a small slice of the old jump editor visible | Users cannot enter a destination or read a range error | One labelled scrollable native form; compact submit action at large text; collapse the heading when necessary; dismiss the IME after invalid input only when available height is under 240dp |
| P1 | Continuous reading near the last page can fit part of its predecessor; layout/recreation recalculates the current page from that predecessor | Last-page state/progress moves backwards | Explicit navigation retains its destination; user scrolling at the bottom records the final page |
| P2 | The old page accessibility name never includes the current page | Screen readers cannot identify reading progress | Dynamic current/total description, a button role for page jump, and labelled forward/backward accessibility actions on both rendered views |
| P2 | Jump draft/errors and an open reading-mode picker disappear on recreation | Users repeat input after interruption | Save/restore draft, range error, open mode picker, mode and page; close tracked dialogs on destruction |
| P2 | Native choice-list measurement clips the second long reading-mode label at 2× text | The second choice requires avoidable scrolling | Wrapping platform RadioButtons in a ScrollView; selecting the already-current mode also closes the picker |
| P2 | A failed page render only says to try another page | Recovery loses the user's selected page | Separate loading/error overlay and an explicit retry action for the current page |

Before: opening a PDF exposes long mode/turn labels; jump errors use a transient editor bubble;
recreation loses pending input. After: the issue and numeric progress remain visible, the
mode picker wraps its two choices, and page input/errors survive recreation. The same ordinary
single-page/continuous gestures and persisted page numbers remain available.

The narrow 2× fixture's reading viewport grows from 372.95dp to 451.43dp (about 21%). This is
layout space measured with the same owned PDF/page/window, not a performance/FPS result. The
initial baseline capture completed but its file-URI fixture cleanup failed; the harness was
corrected to remove its app-cache PDF explicitly and recovered that exact owned residue.
No user PDF or existing library row was changed.

The new journey uses actual finger input, software-keyboard windows and screen-coordinate
occlusion checks. It also requires the error to be fully visible, rather than accepting an
`isShown()` view scrolled out of sight. Render retry uses an explicitly injected closed
renderer, restores the original renderer, then exercises the real retry action. This proves
UI recovery from the injected failure, not support for every damaged/encrypted PDF.

State handling follows Android's [activity lifecycle guidance](https://developer.android.com/guide/components/activities/activity-lifecycle).
Rendered views expose labelled [accessibility actions](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction).
The new checks inspect and activate native accessibility nodes; they do not substitute for a
new TalkBack gesture/audio or PDF-text-speech test. Within-page zoom/scroll restoration,
large-library performance, storage/permission/background recovery and current phone delivery
remain on the completion audit.


## Round 5 verification — local 1.5.4

All four reader cases passed: Russian 320 × 582dp / 2× text, Russian 800 × 365dp / 2×,
English 800 × 430dp / 1.3× and Chinese 411 × 842dp / 1×. Tests require visible 48dp
main controls and submit/cancel actions, real numeric keyboard appearance, input above the
IME, fully visible range errors, draft/picker restoration, native mode choice and current-mode
selection, current/total accessibility information, last-page finger-swipe stability and retry
recovery for the selected page. Font, window, locale and handwriting settings are restored.
One ADB transport interruption happened before the wide run started; the same emulator PID
remained live. Its interrupted configuration was restored and the wide run repeated successfully.
No shared server or emulator was restarted.

The strict fifteen-gate catalog/download/reader journey also passed, with no card/row/settings
identity regression and all owned fixtures removed. Its raw emulator timing samples do not
establish phone or app-wide performance. Sixteen JVM tests, release assembly, five locale
checks and whitespace validation pass; lint records zero errors and seventeen warnings.
The SDK-installed APK matches the universal artifact, and both delivery signers match 1.5.3.
The physical phone remains absent from ADB, so 1.5.4 has not been installed or verified there.
No fresh real-site transfer or actual Cloudflare challenge was exercised in this reader round.

![Normal Chinese reader, owned eight-page PDF](ux-evidence/20261025-r5-reader.png)
![Narrow Russian reader at two-times text, owned PDF](ux-evidence/20261025-r5-reader-large.png)
![Wrapping native reading-mode choices at two-times text](ux-evidence/20261025-r5-mode-large.png)
![Fully visible range error in a short Russian window](ux-evidence/20261025-r5-jump-error-wide.png)

[Round 5 machine record](ux-evidence/20261025-r5-verification.json)


## Round 6 — native library reuse and selected-response verification

| Priority | Flow | Confirmed evidence | Implemented change |
| --- | --- | --- | --- |
| P1 | Open a large offline library | 240 owned books bound 240 cards; open main-thread call 129ms, synchronous native cover decodes on main | Native `ListView` recycles rows/cards; cover decoding and query/group/sort planning run on bounded workers |
| P1 | Scroll while thumbnails load | Reused views can receive old asynchronous results without a binding guard | Cancel queued old work, guard each image binding and keep an 8MiB thumbnail cache; final stress checks differently marked covers after rapid reuse |
| P2 | Return from a PDF or recreate the Activity | A raw pixel offset does not identify the same book after regrouping or column changes | Retain a stable book/group anchor and its offset; preserve the pending anchor during the loading-only first frame |
| P2 | Ongoing download while browsing books | Global progress broadcasts could rescan the full READY collection | Send the changed task ID and refresh library membership only when necessary; visible download rows still update in place |

Before: create and decode every saved book when entering or refreshing the library.
After: query on a worker, apply only the latest result, bind visible native rows and decode
covers off main. Grid/list, grouping, menus, local search and reading context remain available.
Groups and book rows use separate recycling types; a changed cover invalidates its own
visible bindings rather than clearing unrelated thumbnails.

### Measurements and limits

The owned 240-book emulator A/B reports 240 → 6 initially bound book views, 129 → 6ms for
the direct main-thread open call and 273 → 147ms for the visible-result wait. In the captured
candidate trace, native decoding occurs on `library-cover` workers and none is captured on
main. The traces miss the explicit initial-open marker, so open timings come from the
independent benchmark rather than an invented exact Perfetto initial-frame pairing.

Search visible wait **increased from 219 to 340ms** in this pair, including a 160ms debounce.
No search speedup, uniform frame improvement, physical-device FPS or attributable heap-saving
percentage is claimed. The captured worker query bodies were under 0.885ms; the unmarked
full search interval cannot assign the additional delay to a particular cause. See the
[validated profile comparison](ux-evidence/20261025-r6-profile.md).

The final 1.5.5 binary also passed a separate 1,200-book stress journey: 6 initially bound
cards, 10 in grouped-list view, no detected UI-thread cover reads, rapid-query correctness,
correct differently marked thumbnails after reuse, last-book reachability, real PDF-reader
return and matching scroll anchor. Its direct/visible opening measurements were 2/93ms,
respectively, in that single emulator run; this is additional correctness/scaling evidence,
not a larger-workload A/B comparison. All owned rows, covers and the shared eight-page PDF
were removed, leaving the dedicated SDK library empty.

### Current workflow checks

- Normal Chinese, 320dp Russian at 2× text and 800dp English at 1.3× passed local search,
  actual reader return, Activity recreation, distinct no-results/empty states, all seven
  native settings switches and all four navigation destinations. Configuration was restored.
- The strict 15-gate UX journey passes: selected-route response transport, no automatic
  next-page request, no execution of response scripts, cancellation/stale-result rejection,
  cache/retry, stable download rows and existing reader actions.
- Current form/download checks pass real owned MediaStore rename failure/retry, unchanged
  PDF contents and page, grouping validation, readable task states and one-click history
  clearing while retaining books and unfinished tasks. Fixtures and helper were removed.
- The real site returned 12 Home Networking search cards, a detail with one PDF link titled
  `Home Networking For Beginners - Autumn 2026.pdf`, and page two. Search and paging kept
  the same browser document. Only selected responses were requested; no whole-site crawl.
  This round does not claim a fresh live PDF transfer or an encountered Cloudflare challenge.
- Release assembly, 16 JVM tests and five locale checks pass; lint has 0 errors / 17 warnings.
  The scan covers 60 files: P0=0, P1=4, P2=15. The four P1 signals are JavaScript/data-loader
  image matches; labelled native image bindings were inspected. Five P2 reader signals
  match Flutter rules against Java helpers that already set tooltip/content descriptions;
  the other ten are notification-related context signals, not new proven UX defects.
- Both delivery variants retain their previous signing certificate, contain no test runner
  and report 1.5.5/10505. Installed SDK bytes match the universal artifact. HONOR remains
  absent on ADB 5037 and 5042: **1.5.5 has not been installed or tested on the phone**.

![Real-site selected search response rendered natively](ux-evidence/20261025-r6-discover.png)
![Owned 1200-book stress fixture, removed after testing](ux-evidence/20261025-r6-library-1200.png)

The full completion audit remains open for physical-device, storage/interruption and remaining
reader/accessibility work. See the [round record](ux-evidence/20261025-r6-verification.json).


## Round 7 — resume the actual reading point

| Priority | Flow | Confirmed evidence | Implemented change |
| --- | --- | --- | --- |
| P1 | Recreate or reopen a zoomed PDF | The 1.5.5 owned-PDF baseline retains page 3 but resets 2× zoom to 1× and both content coordinates to the centre | Save page, zoom and the normalized PDF point at the viewport centre; restore it after rendering and on normal book reopening |
| P1 | Change reading mode or window dimensions | `setMode()` cleared both views and continuous `onSizeChanged()` called `go(page)`, returning to a page boundary | Transfer the content point between modes and recalculate it for the new viewport; clamp within page and supported zoom bounds |
| P2 | Choose a mode while the document is opening | Early initialized-state checks could skip the eventual first render; publishing page count before all aspect ratios exposed partial data | Publish ready page data together on main, initialize only when ready, and retain opening feedback through early mode choices |
| P2 | Remove a saved book | A new per-book viewport record would otherwise outlive its book | Remove that record after successful book removal; failed file deletion leaves the book and its position intact |

Before: enlarge and move the page → recreate/reopen/switch view → find the line again.
After: enlarge and move the page → return to the same PDF content point, within the new
viewport's bounds. When an axis of the entire page fits inside the viewport, that axis stays
centred. Explicit page navigation still selects the requested page; it does not restore an
unrelated book or an outdated saved page.

The state contains coordinates and zoom, not PDF data or browser/session information. Activity
saved state covers recreation; a per-book preference written on stop covers normal reopening.
No database migration is required. This round does not claim a separately tested force-kill,
reboot or cloud-sync workflow, or PDF text extraction/speech.

### Current position evidence

The final candidate uses actual finger double-taps and drags on one owned eight-page PDF.
On page 3, the single-page content point remains x=0.572690 / y=0.584276 at 2× after
recreation. Continuous reading remains x=0.571769 / y=0.581040 at 2×. Closing/reopening both
modes, changing mode, single-page portrait/landscape/portrait and continuous landscape
rotation pass. Geometry assertions allow only the normal edge clamp when an axis fits.
A lifecycle injection chooses modes before ready page data exists; the reader still renders
and keeps its opening feedback. These are scoped emulator tests, not physical-device claims.


### Round 7 verification and scope

- Final 1.5.6/10506 passes the position journey above, normal 411dp Chinese, narrow
  320dp Russian at 2× text and short 800×365dp Russian at 2×. Existing 48dp controls,
  visible IME input/actions, jump draft/error restoration, mode picker, last-page state and
  actual renderer-failure retry continue to pass. Font, size, locale and handwriting settings
  are restored exactly.
- Installed TalkBack passes five actual right-swipe focus transitions in the native reader,
  double-tap opening a saved book, next page/current-total feedback, opening and cancelling
  the page editor, selecting continuous mode and deleting an owned MediaStore PDF. The
  deleted book, its actual file and its reading-position preference are absent afterward.
  Focus is primed through framework accessibility actions; activation and swipe recognition
  use real emulator-console finger events. This does not prove listened-to speech, PDF text
  speech or TalkBack keyboard typing. All five recorded accessibility settings are restored.
- Early harness attempts and their reports remain in the local evidence folder. Persistent
  console input stabilized event timing. A later failure compared dialog-window coordinates
  with screen coordinates even though the screenshot showed the correct Cancel focus;
  using local visible bounds plus screen location corrected the check. Window/focus settle
  handling was also tightened. No product action was replaced with an accessibility click
  to make these TalkBack gates pass.
- The strict 15-gate catalog/queue/reader journey passes again. Its emulator progress-frame
  sample was p50 55.19ms / p95 151.68ms; timing varied between runs and is not used as a
  performance improvement claim. Current physical performance remains open.
- Build, 16 JVM tests and all five locales pass. Lint remains 0 errors / 17 warnings. The
  before/after static scan grows 60→61 files with unchanged P0=0/P1=4/P2=15 signals; their
  previously reviewed data-loader image, notification-context and Java-helper matches are
  unchanged, rather than four newly demonstrated accessibility defects.
- Fixtures, captures on device and the test helper are removed. Final inspection finds
  zero library rows and zero orphan viewport preferences on the dedicated SDK device; one
  orphan fixture preference was reaped. Test cleanup now waits for reader destruction before
  deleting its fixtures. This is SDK cleanup evidence, not a new check of the phone's books.
- Both delivery APKs retain their previous certificates and omit test classes. Installed
  SDK bytes match the universal artifact. HONOR remains absent on both ADB servers:
  **1.5.6 is not installed or verified on the phone**. Only emulator-5554 was operated;
  no ADB restart, phone lock or emulator-5556 action was used.

![Chinese reader using an owned PDF fixture](ux-evidence/20261025-r7-reader.png)
![Restored 2x reading point after Activity recreation, owned fixture](ux-evidence/20261025-r7-zoom-restored.png)
![Actual TalkBack focus on current/total page control](ux-evidence/20261025-r7-talkback-reader.png)

See the [machine record](ux-evidence/20261025-r7-verification.json). Storage/interruption,
remaining editor recovery, current physical verification and other audit rows remain open.


## Round 8 — recover saving without another download

| Priority | Flow | Before | Implemented behavior |
| --- | --- | --- | --- |
| P1 | Complete PDF → inaccessible destination → retry | The complete local PDF remained, but the task showed a generic failure. Retrying requested bytes after EOF and received HTTP 416 in the controlled fixture. | A distinct **Awaiting save** task retains validated local bytes. Choose a folder, retry saving or explicitly use default Downloads; a full valid local PDF is published without contacting its source. |
| P1 | Change a failed task's destination | Retry implicitly replaced the task destination with the current global setting. | Retry retains its task destination. Per-task folder selection or default-directory recovery is explicit and leaves the global setting unchanged. |
| P2 | Understand a 100% task | Download and final publication shared the same visible state. | The compact row distinguishes Saving and Awaiting save; recovery details lead with Choose folder and explain that the PDF is already retained. |

Owned HTTPS tests first reproduced the old complete-file retry failure against 1.5.6. In
1.5.7, saving the same 22,889-byte, three-page PDF to default Downloads leaves the request
count at **one**. Content SHA-256 and renderer page count match. An older generic-failure
record with complete bytes also saves with zero new HTTP requests. One-click history
clearing retains the unfinished save task and its local PDF. Opening that task from a native
PDF action does not require a current browser document or a fresh site session.

The full journey uses the real Android folder picker and an owned Documents subdirectory.
After an initial save, it removes the persisted grant and closes its granting Activity task,
then verifies that effective write permission is denied. The running transfer retains a
pending save. Selecting the directory again, including recreating its stopped parent while
the picker is open, restores the correct task without another transfer. The original saved
PDF remains readable with the same hash after reauthorization. These are explicit
[Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
permissions; no arbitrary filesystem access is introduced.

Pause/resume is tested with a slow owned HTTPS response: 5,888 retained bytes in the final artifact run are resumed
using Range, the foreground service completes with the Activity in the background, and
published bytes and page count match. A complete-file retry needs no range request; the
baseline 416 response was an unsatisfiable range as described by
[RFC 9110](https://www.rfc-editor.org/rfc/rfc9110.html#name-416-range-not-satisfiable).
The test harness also learned to wait for the picker result before checking state and to
verify effective URI permission rather than assuming release of persistence alone revokes
an Activity-owned transient grant.

### Selected responses, checked again on the live site

The user's native-interface direction remains the catalog architecture: only the selected
search/filter/page response is parsed, with no background traversal of other pages. Current
live search returns twelve Home Networking cards; search and page two leave the browser
document unchanged. The selected detail loads as a real document and exposes
`Home Networking For Beginners - Autumn 2026.pdf` under its own link title. The site returns
HTML for the full list; its search-preview endpoint is not assumed to be a full listing API.
See [catalog transport](CATALOG-TRANSPORT.md).

Physical HONOR reappeared over Wi-Fi ADB during this round, still on 1.5.1. Read-only checks
and a normal system wake/dismiss request leave the lock screen showing. No APK was
installed and no authentication was attempted. Piaoxue's existing unlock request and the
shared flock protocol remain in effect. Current physical online/download/UI verification
is still pending.

This round does not claim disk-full injection, arbitrary document-provider compatibility,
process-kill/reboot recovery, physical performance, or an actual Cloudflare challenge.
The wider UX goal remains open. Local evidence is in `verification/ux-20261025/round8/`;
[the curated machine record](ux-evidence/20261025-r8-verification.json) records delivery checks.


### Round 8 delivery checks

Normal Chinese and narrow 2×/short landscape 2× Russian recovery journeys pass; native
dialog content scrolls, the primary folder action stays visible, and lower save actions
remain reachable. The static scan changes from 61 to 62 files with unchanged signals:
P0=0/P1=4/P2=15/P3=0; its cross-framework image/tooltip and notification signals remain
triage hints, not confirmed new regressions. Release, 16 unit tests, five locale checks and
lint (0 errors/17 warnings) pass. Strict 15 UX gates and the form/download management
journey pass on the final installed artifact. Final SDK timing varies (29-frame progress
sample p50 114.47ms/p95 535.22ms); physical performance remains open. An empty-output
ADB command returned 255 between earlier journeys as the 5554 transport ID changed;
the existing emulator was reused without restarting shared ADB or either emulator.

| Checked screen | Capture |
| --- | --- |
| Retained-PDF recovery | ![Awaiting-save recovery](ux-evidence/20261025-r8-save-recovery.png) |
| Short landscape, Russian 2× | ![Scrollable recovery details](ux-evidence/20261025-r8-short-ru.png) |
| Live native magazine detail | ![Native detail with selected PDF title](ux-evidence/20261025-r8-native-detail.png) |

![Final installed native home with live covers](ux-evidence/20261025-r8-native-home.png)


## Round 9 — keep discovery input and the selected page

| Priority | Flow | Before | Change |
| --- | --- | --- | --- |
| P1 | Interrupt a page/month edit | Activity recreation closes the dialog and loses its draft and error. The controlled 1.5.7 baseline also returns from 640px to zero. | Save the open editor, draft, selection, validation, focus and actual keyboard visibility; restore bounded per-route offsets and unsubmitted search text. |
| P1 | Recreate a response-rendered page | The browser document may still represent page one while native results show page two. Restoring from that document can replace the selected route. | Revalidate the saved native route when it differs from the browser document; a restored Activity does not replay its original share Intent. |
| P1 | Large-text validation | Native error balloons cover the primary action. A short landscape alphabetic keyboard leaves only 32dp of the month input visible. | Inline error text with native accessibility error semantics; scrollable forms, a compact short-window frame and a labelled primary icon keep 48dp controls reachable. |
| P2 | Return to filters and sorting | Filter search, panel state and sorting picker are discarded. Current sort is not marked in the picker. | Restore category/month queries and list position, the compact panel and sorting picker. Native radio choices show the current sort; choosing it closes without resetting results. |

Transient fields use the Activity's saved-state Bundle; permanent magazine and download
records are unchanged. Search draft text is distinct from the submitted query, so a late
response cannot replace unfinished input merely because its field no longer has focus.
Scroll offsets remain bounded to sixteen routes. This follows Android's guidance for
[small saved UI state](https://developer.android.com/topic/libraries/architecture/views/saving-states-views).
Restoring a modal does not submit it. Cancelling it clears restoration state.

Input windows request their intended visibility when they receive focus and respect a
previously dismissed keyboard. When a constrained form reports invalid input, it hides the
keyboard so the full inline error and native actions are available; it does not force an
IME to remain visible. The window and focus treatment follows Android's
[input-method visibility guidance](https://developer.android.com/develop/ui/views/touch-and-input/keyboard-input/visibility).
The restored editor retains error semantics even though the floating error balloon is gone.

The corrected baseline waits for the real dialog's Show callback before validating, and
requires an actual error before recreation. An earlier probe had clicked the stock positive
button too early. The lifecycle fixture now attaches after Activity creation without
loading a browser URL of its own, so it cannot mask restoration of a different native route.
These harness corrections are recorded separately from app fixes.

A read-only HONOR check at 13:46 UTC still reports `isKeyguardShowing=true`; at that preflight the
1.5.1 install was unchanged; the later retained-data upgrade is recorded below. The existing user-unlock request and exclusive flock
protocol continue. The missing-PDF audit also confirms an outstanding recovery gap:
Reader's opening-failure dialog only returns to the library despite suggesting another
download. No book or file was removed while auditing it; its complete recovery path remains
work for the wider goal.


The re-entry checks cover an Activity originally launched by a real share Intent, returning
to selected page two, and a separate owned website document. Visible browser handoff and a
WAITING task's background website document remain in the browser through recreation; a
normal waiting page does not become authentication. These are controlled browser fixtures,
not a claim that an actual Cloudflare challenge or VK file transfer was exercised this round.
A one-shot window-focus listener schedules IME requests after the target window is ready.
Keyboard checks wait until the actual IME window and window insets agree and settle;
a fixed delay had sampled an unfinished hide animation under the emulator workload.


Lifecycle fixtures attach after Activity creation. A restored WebView can already hold
ordinary cached/public HTML before interception; editor/route restoration checks therefore
also run against those documents. The strict no-traversal and detached-script gates are
separately checked in the fully intercepted `UxJourney` workload.

The default emulator handwriting mode produced a floating input toolbar covering a category
option in `DiscoverAdaptiveJourney`. The screenshot and failed report are preserved. The
usual text-keyboard journey explicitly disables `stylus_handwriting_enabled` temporarily
and restores its exact original value. Passing that configuration does not close the
handwriting-overlay issue or the corresponding pending OEM phone investigation.


### Round 9 verified delivery

Normal Chinese, narrow Russian 2× and short landscape Russian 2× pass the complete editor/
re-entry/browser journey. Selection and inline validation restore without submitting; the
same-window scroll offset remains 640px. Text-keyboard Discover tests, strict fifteen UX
gates and current live Home Networking search/detail/page two pass. Release, sixteen unit
tests, five locales and lint (zero errors/seventeen warnings) pass. The static scan grows
from 62 to 64 files with unchanged P0=0/P1=4/P2=15/P3=0 triage signals. The 35-frame progress
sample is variable (p50 52.26ms/p95 134.15ms); no speed improvement is claimed.

| Verified screen | Capture |
| --- | --- |
| Restored month draft, selection and inline error | ![Restored month input](ux-evidence/20261025-r9-month-restored.png) |
| Full short-window input above the text keyboard | ![Short-window text input](ux-evidence/20261025-r9-short-input.png) |
| Readable short-window validation and actions | ![Short-window inline error](ux-evidence/20261025-r9-short-error.png) |

[Machine-readable round record](ux-evidence/20261025-r9-verification.json). The complete goal
remains open for missing-PDF recovery, actual process death, cross-column logical anchors,
handwriting mode and current physical-device/accessibility/performance work.


### Phone upgrade and retained data

The phone briefly became available during the peer handoff, then relocked. A no-Activity
inventory mode permits authorized ADB data checks without interacting with the secure
screen. The signed 1.5.1 → 1.5.8 upgrade is now installed and verified: all eight complete
SQLite records (including title, series, URI and reading page), all eight PDF byte hashes,
and every existing application preference are identical before/after. The installed APK
hash matches the HONOR delivery artifact. No manual authentication was automated. Actual
phone UI operations remain pending user screen unlock. The test sidecar and inventory
reports are removed; all thirteen system settings plus size/density/application-locale
states match their original values. The phone flock is released.

The independent missing-file probe also reproduces the next product gap: the opening
failure has only Back, while the native PDF entry still reports Already offline. The
controlled record retains page four and is removed afterwards. This is evidence for the
next recovery change, not a fixed behavior.

![Current native home on the SDK device](ux-evidence/20261025-r9-native-home.png)

The unresolved default handwriting overlay is retained as evidence:
![Floating input toolbar overlap](ux-evidence/20261025-r9-handwriting-open.png)


## Round 10 — missing-PDF recovery (1.5.9)

| Priority | Before | After and evidence |
| --- | --- | --- |
| P1 | Opening a missing PDF offers only Back; downloading the same link says it is already offline | Reader offers scoped file re-selection, retry and original-page recovery; real system-picker cancellation/invalid-file/parent-recreation/reopen checks pass |
| P1 | Recovering a manually named issue can lose its identity or duplicate the library | Persisted transfer merges a validated file into the original book, preserves current title/collection/page and rejects a changed target URI; owned HTTPS success/failure/conflict gates pass |
| P2 | Error action layout cannot accommodate multiple recoveries and large text | Full-width wrapping actions and scrollable screen/confirmation pass normal Chinese, narrow and short Russian 2× with 48dp action checks |

The original magazine page remains a real session-bearing browser document; catalog lists
continue to use only the selected response. A confirmation names the clicked PDF and the
original personal book. No general library PDF-import entry or storage permission is added.
Schema 4 → 5 adds only recovery identity/snapshot fields. The signed HONOR upgrade preserves
all old fields in eight actual records, eight PDF byte hashes and app preferences. Physical
UI is still pending user unlock. The [machine record](ux-evidence/20261025-r10-verification.json)
keeps the fixture/live/phone scopes separate. The overall goal remains open, including the
follow-up reader fallback descriptor audit and actual process-death/handwriting review.


## Round 11 — discovery cover states and bounded decode (1.5.10)

| Priority | Evidence | Result |
| --- | --- | --- |
| P2 | Early captures show one generic icon for waiting/missing/error; live baseline eventually loads all 12 | Separate native loading/unavailable/retry states, fixed image bounds, named 48dp retry and static reduced-motion feedback |
| P2 | Native decode executes inside the UI callback; route reset leaves browser image jobs alive | Four active browser/native jobs, explicit abort on reset, one decoder worker, deduplicated URL/cache and late-result checks; controlled journeys and actual thread trace pass |
| Audit | Repeated corrupt-open descriptor ownership was uncertain | Raw-path counts fail a known-open control and are discarded. The normalized current-reader probe passes that control and 12 retries with zero retained descriptors; no Reader code change or generic leak-fix claim |

All three cover layouts pass; live search shows all 12 covers, then existing catalog/recovery/
reader regressions pass. A visual alpha regression was caught before delivery, so native
visibility joins the bitmap check. [Trace evidence](ux-evidence/20261025-r11-profile.md)
proves thread placement without claiming an overall speedup. Same-signature HONOR upgrade
preserves eight books/PDFs/settings; physical UI remains pending unlock. The overall goal
remains open in the completion audit.


## Round 18 — unfinished-file cleanup after removing a task (1.5.18)

| Priority | Before | After and evidence |
| --- | --- | --- |
| P1 | The original task is gone, but a partial in its revoked old folder remains with no cleanup route | Settings shows a local count; a private cleanup page reauthorizes the exact folder and removes only the recorded output |
| P2 | A wrong-folder picker result or an old displayed model can make recovery confusing | Wrong folder is rejected without persisting access; a fresh library-reference check keeps the PDF and metadata |
| P2 | Keeping a physical file while removing its record needs a clear, recoverable choice | Named overflow action, explicit keep-file confirmation, cancellation and recreated-dialog checks pass |

The real system picker returns successfully after the ordinary main process is killed,
with the owning task already removed. Three cleanup profiles pass nine asserted gates each,
including same-name file protection and a library reference added after the card was loaded.
Five ordinary save-process kills, actual folder picker/regrant, background Range resume,
forms/file management and 17 strict native UX gates pass on the final SDK bytes. Discovery
continues to render only the selected response; no automatic catalog traversal is added.

Unit tests are 16/16; five locales and lint (0 errors / 18 warnings) pass. Production-only
static triage stays P0=0/P1=2/P2=15/P3=0 (49 → 50 files). Eighteen owned external paths,
two empty folders, private fixtures and the test sidecar/provider are removed; original
records/PDFs/preferences/grants/system settings are preserved. The known phone is absent,
so physical 1.5.18 installation/UI remain pending. Ordinary network-process interruption,
creation/power-loss and other provider/OEM boundaries remain in the open goal audit.

![Reauthorize the original folder to clean an unfinished file](ux-evidence/20261026-r18-cleanup.png)

[Machine evidence](ux-evidence/20261026-r18-verification.json),
[before/after review and harness corrections](ux-evidence/20261026-r18-review.md),
[security alignment and exact scoped diffs](ux-evidence/20261026-r18-security-alignment.md).


## Round 19 — continue or read from the task detail (1.5.19)

| Priority | Before | After and evidence |
| --- | --- | --- |
| P2 | A completed public PDF opens details with only Copy and Close; recovery/reading require leaving for overflow | Direct Continue, Retry, Open page, Verify and Read controls follow task status |
| P1 | Short Russian 2x clips the native neutral Copy footer | Copy wraps in the scrollable body; the single native Close footer stays reachable |
| P2 | An old dialog can outlive its task's state or removal | Fresh task lookup reopens changed state or closes an absent task without starting a transfer |

Three layouts pass ten asserted gates each, including actual Copy/Continue/Retry/Read taps,
waiting/auth browser routing, stale state and removed-task protection. Final ordinary public
HTTPS recovery retains 262,144 bytes after a process kill, continues from the detail, validates
the exact 32,453,129-byte source hash, opens the same 1,310-page PDF through Read and returns.
A CONNECT tunnel slows encrypted public traffic without changing APK TLS policy. The frozen
1.5.18 comparison already proves working transport and the missing detail action; downloader
and Store are unchanged. Intermediate visual/test failures remain in the review.

The final package passes actual folder picker/regrant, instrumented background Range resume,
forms/file management, 17 strict UX gates, 16 JVM tests, five locales and lint (0 errors /
18 warnings). Twenty-one owned external paths, one empty folder, private fixtures and the
sidecar/provider are removed. Original data/preferences/grants/system/proxy settings match.
Phone 1.5.19 UI awaits reconnection; site-session, reader loading/replacement and remaining
storage/OEM boundaries stay in the open audit.

![Direct continuation after actual process recovery](ux-evidence/20261026-r19-resume.png)

[Machine evidence](ux-evidence/20261026-r19-verification.json),
[review and visual corrections](ux-evidence/20261026-r19-review.md),
[exact UI diff](ux-evidence/20261026-r19-implementation.diff).


## Round 20 — selected PDF survives interrupted validation (1.5.20)

| Priority | Before | After and evidence |
| --- | --- | --- |
| P1 | Killing 1.5.19 while validating a chosen file loses the choice | A private atomic record resumes the selected PDF when the same book is reopened |
| P2 | One unreferenced read grant and a 192,512-byte validation partial remain | Pending choices retain required access; complete/cancel/delete clear unused grants and inactive validation copies |
| P2 | Validation uses generic opening feedback | Five locales display a specific Checking selected PDF status |

Two actual foreground/background process kills pass on the final SDK bytes, using the real
system picker and a separate owned streaming provider. A shorter PDF retains personal book
identity and clamps the page to its last valid page; its byte hash matches. Actual Back keeps
the old URI/page and clears pending/cache/grant state. Four grant/publication policy checks,
three file-recovery layouts, three reader layouts, position/reopen/rotation and 17 strict UX
gates pass. Unit tests are 16/16, five locales match and lint is 0 errors / 18 warnings.

Twenty owned external paths, private fixtures/validation state and the sidecar/provider are
removed. Original data/preferences/grants/captured system settings match. Current physical
UI, normal reader fallback/loading, ordinary network replacement and remaining provider/
power boundaries stay in the open audit.

![Specific selected-file validation feedback](ux-evidence/20261026-r20-checking.png)

[Machine evidence](ux-evidence/20261026-r20-verification.json),
[before/after review](ux-evidence/20261026-r20-review.md),
[permission lifecycle review](ux-evidence/20261026-r20-permissions.md).

## Round 21 — immediate local search (1.5.21)

| Priority | Before | After and evidence |
| --- | --- | --- |
| P2 | The fixed 160 ms input delay dominates local search | The existing worker runs immediately; matching native draw median improves 182.96 → 32.09 ms in a balanced 45-observation A/B with 1200 owned records |
| P1 | A slow previous query can briefly draw the wrong issue after the user changes the term | Input immediately invalidates old callbacks; the same delayed-worker probe rejects the superseded issue |

The comparison measures native OnDraw on the SDK emulator, not physical-phone speed.
Fresh database reads, worker cover decoding and recycled views remain. Three library
layouts verify keyboard/focus/cursor, query/scroll restoration, empty recovery, names and
targets; rename/group/retry, safe history clearing and 17 strict UX gates also pass.
The installed APK equals the frozen delivery artifact. Both signers match 1.5.20.
Twenty-five owned external paths, the owned empty probe database and sidecar/provider
are cleaned; original data/preferences/grants/captured system states match.

![Current SDK library search](ux-evidence/20261026-r21-library.png)

[Machine evidence](ux-evidence/20261026-r21-verification.json),
[performance and UX review](ux-evidence/20261026-r21-review.md),
[scoped source diff](ux-evidence/20261026-r21-implementation.diff).
