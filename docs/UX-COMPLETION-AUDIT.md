# UX completion audit

The goal is the complete personal reading journey, not a passing build or an isolated
screenshot. Preserve Java/Android Views, four destinations, user-selected storage, manual
verification and existing PDFs. This audit remains open until the important gaps below have
current, relevant evidence.

## Journey and current evidence

| User requirement | Evidence already obtained | What remains |
| --- | --- | --- |
| Start and understand the app | Four labelled native destinations; normal/large-text navigation checks in rounds 1–3 | Phone initial 1.5.11 same-signature upgrade retains eight records/PDFs/settings. The final 1.5.21 changes await phone reconnection; current physical UI and final ordinary-user walkthrough remain |
| Browse using selected response data | Real search/detail/paging in 1.5.2, cancellation/cache/no-crawl gates in `UxJourney` | 1.5.15 live search/detail/page two, 12 covers and strict selected-response gates pass; selected list requests keep the browser document unchanged; retain the no-crawl and cancellation gates |
| Search, combine filters and change pages | `DiscoverAdaptiveJourney`: native input, category/month combination, explicit pagination and reset retaining the term | Round 9 editors and 640px same-window restoration pass. Round 12 preserves issue identity through layout changes/detail-back. Round 13 repeats three actual MainActivity process kills with visible-cover recovery, draft and magazine retention. Text-keyboard editor recovery retains exactly 640px. Round 14 fixes date input and keyboard-first Back in default/narrow/short profiles without disabling handwriting. Round 15 verifies visible labels and actual taps through stylus/keyboard transitions in three layouts, fixes zero-height landscape choices and enables platform Back. Round 16 verifies five ordinary reader process recoveries; OEM/soft-key input and loading/replacement/transfer interruptions remain |
| Manual Cloudflare/session continuity | Browser session fetch; actual challenge markers only; simulated manual-browser transition | A real challenge was not encountered; no automatic solving is intended |
| Download the selected PDF under its own title | Original live download and prior link-title checks; VK waiting distinct from authentication | A 68-page native-button transfer passed with notifications denied; Round 19 also verifies ordinary public-HTTPS process recovery, task-detail Continue and same-PDF Read; current phone and MagazineLib/VK redirect/session interruption remain |
| Choose and retain download storage | Existing SAF/MediaStore implementation and previous device storage journeys | Round 8 real picker, effective grant revocation, reauthorization and parent recreation pass with retained complete bytes; Round 17 adds five ordinary save-process kills, output reuse, destination-change and revoked-grant rescue; disk-full, other providers and MagazineLib/VK process interruption remain |
| Compact task status and one-click history clearing | Round 3 six states, stable row identities, filtered-empty recovery; clearing keeps books/unfinished work | Round 8 retains Awaiting save tasks and local PDFs on one-click clearing; complete PDF recovery and paused/background HTTPS resume pass; retain these checks |
| Find/group/manage downloaded issues | Round 2 library search, native settings and reader-return context; round 3 real owned PDF rename/group retry and unchanged content/page | Round 6 native reuse/worker covers passed with 1200 owned books; round 7 actual TalkBack opens/deletes an owned PDF. Round 21 verifies faster search, latest-query correctness, three keyboard/layout journeys and rename/group/retry with retained PDF bytes/page. Current physical performance and complete management coverage remain |
| Read single/continuous pages and jump/return | Round 5 native controls and wrapping mode choices, jump/IME recovery, current/total accessibility actions, last-page scroll boundary and recreated mode/progress | Round 7 2x content-point restoration, close/reopen, mode changes and rotation pass; actual reader TalkBack gestures pass. Round 16 confirms ordinary single/continuous process recovery, including a window change while dead; Round 20 adds ordinary selected-file validation recovery through foreground/background process death and cancellation; physical UI, normal fallback/loading and network-replacement interruptions remain |
| Recover without losing place or input | Cached catalog/retry, stale request rejection, URL/name validation and I/O retry | Reader jump draft/error and mode picker now survive recreation. Round 8 storage grant and picker-parent recovery pass. Round 9 catalog editors and selected-page restoration now pass. Round 10 system-picker/original-page recovery, invalid/cancel/failure/conflict retention and three layouts pass. Round 11 normalized corrupt retry audit passes a known-open control and shows zero retained fallback descriptors across 12 attempts; round 13 MainActivity process kills also restore visible covers; Round 16 verifies five ordinary reader process kills, jump editor state and mode picker; Round 17 verifies save-process recovery, Round 18 picker/deferred cleanup and Round 19 ordinary public-HTTPS recovery with direct detail actions; Round 20 also retains selected replacements through two ordinary kills and cleans cancellation state; normal reader fallback/loading, network-replacement/site-session process and creation/power-loss cases remain |
| Accessible interaction | Names/48dp targets, scalable navigation, wrapping form errors; native/backend tree isolation added in round 4 | Actual installed TalkBack native swipe focus, navigation and switch activation passed; Reader native node actions now pass; round 7 actual reader swipes/double-taps and owned-PDF deletion pass; listened-to audio, PDF text speech and keyboard typing remain unverified |
| Smooth reading and browsing | Phone progress workload improved in round 1; stable cards/settings/rows in subsequent journeys | Round 6 scoped emulator open improves and native decode moves off main; search wait regressed. Round 13 browser-ready waiting, in-flight cancellation/resume and genuine-failure retry pass in three layouts; real process-resumed visible covers load automatically. Round 15 closes the observed SDK handwriting and short-keyboard layout gaps; round 16 verifies three reader layouts and five process recoveries; Round 20 restores selected replacements and cleans pending state without losing personal metadata. Round 21 closes the local search delay: 1200 owned records, balanced 45-observation A/B, matching OnDraw median 182.96 → 32.09 ms, and superseded-query draw rejection. Current physical measurements, other IMEs and remaining interruption review remain |
| Reviewable APK and screenshots | Signed artifacts and scoped machine reports per round | Final 1.5.21 APK hash verified on SDK; initial 1.5.11 phone candidate retains eight records/PDFs/settings. Phone is absent from current ADB inventory, so 1.5.21 installation and current phone UI remain pending |
| Conflict-free device use | Dedicated emulator assignments, explicit serials, phone flock protocol and peer coordination | Continue the same protocol; no shared ADB restart |

## Next priorities

1. Round 4 adaptive Discover, TalkBack and live transfer passed. Continue the remaining rows.
2. Round 12 MainActivity process death and cross-column discovery anchors pass. Round 16 also verifies ordinary reader and jump/mode process recovery. Round 17 also verifies ordinary save-process recovery. Round 19 verifies ordinary public-HTTPS interruption. Round 20 verifies selected-document validation interruption. Continue normal reader fallback/loading, network replacement, MagazineLib/VK session interruption and remaining storage edges; retain the prior reader, TalkBack, storage recovery and cover-pipeline gates, and keep audio/PDF text speech scope explicit.
3. Round 21 closes the measured local search wait and obsolete-query draw gap with frozen-artifact A/B traces and native draw observations. Retain the 1200-record, cover, keyboard and return-anchor gates; current physical-library performance remains unverified.
4. When the known authorized phone reconnects and is unlocked, use the existing handoff/lock protocol to verify
   the complete current workflow and the previously observed OEM keyboard-toolbar state.
5. Round 15 fixes observed floating-handwriting/short-keyboard choices and enables actual platform Back. Continue current OEM/soft-key input and final interruption/storage/accessibility walkthrough.
6. Round 13 closes the cover-restoration gap: a frozen baseline fails 0/8, while the candidate
   restores 8/8 without rebuilding cards. Three ordinary process kills also recover visible
   covers with no manual retry. Round 16 adds ordinary reader recovery; loading/replacement/transfer/storage interruption remains.
7. Round 15 verifies the exact 1.5.15 APK with explicit stylus requests, nine visible-label
   comparisons, three full editor journeys and actual System Back routing. Actual soft-key
   tapping, recognition of handwriting, other IMEs and current physical OEM behavior remain.

8. Round 16 retains jump selection/focus/keyboard/error after ordinary process death and passes
   three reader layouts. Continue loading/replacement and transfer/storage process interruption,
   including site-session expiry, partial files and storage permissions; preserve existing books throughout.

9. Round 17 verifies output reservation/reuse through five real process kills, destination
   changes and revoked grants. Round 18 repeats those cases and adds visible deferred-output
   management after owning-task removal, wrong-folder rejection and ordinary process recovery
   behind the real picker. Three cleanup layouts protect fresh library references, same-name
   unrelated files and the record-only keep-file choice. Round 19 adds a final ordinary public-HTTPS process kill with partial reuse and direct detail
   Continue/Read, plus three detail layouts with safe stale actions and reachable Copy.
   Continue MagazineLib/VK process recovery, the provider-create reservation gap, power loss, external file identity and
   other providers/OEM behavior.

10. Round 20 closes the observed selected-file validation gap with durable choice, guarded
    relink, cache ownership and read-grant references. Two ordinary process kills, real Back
    cancellation, policy checks and three recovery/reader layouts pass. Continue normal
    fallback/loading interruption, ordinary network replacement, result-to-journal/power
    boundaries and the current physical/OEM walkthrough.

11. Round 21 dispatches local search immediately to the existing worker. Balanced 45-observation A/B improves native matching OnDraw median from 182.96 to 32.09 ms; a held previous query can draw the wrong issue on 1.5.20 but is rejected on 1.5.21. Three native keyboard/layout journeys, rename/group/retry, 17 strict UX gates and exact-artifact checks pass. Original SDK state is restored and 25 owned external paths, the owned empty query-probe database and sidecar/provider are removed. Physical performance and the remaining reader/network/storage/OEM rows remain open.

A successful round is progress. It is not completion of every row above. Older phone results
remain version-specific, and fixture journeys do not stand in for real online transfers or
human-listened speech.
